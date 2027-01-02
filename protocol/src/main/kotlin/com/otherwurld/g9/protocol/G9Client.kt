package com.otherwurld.g9.protocol

/** Moves raw packets. Implemented over USB in the app and by a fake controller in the tests. */
interface Transport {
    fun send(frame: ByteArray): Boolean
    /** The next packet, or null if none arrived in [timeoutMs]. */
    fun receive(timeoutMs: Int): ByteArray?
}

class G9Exception(message: String) : Exception(message)

data class ReadResult(val config: G9Config, val info: ControllerInfo?)

/**
 * Talks to one connected controller. Blocking, and not thread-safe: call it from one thread.
 *
 * Every write is read back. [apply] only sends what differs, because each ring write is rounded
 * down by the firmware and repeated writes would slowly darken the colour.
 */
class G9Client(private val io: Transport) {
    /**
     * Reading a macro longer than 11 steps breaks the next such read, and the controller restarts
     * about 16 seconds later. After seeing one, no more macro steps are read on this connection.
     */
    private var macroReadsUnsafe = false

    private fun ByteArray.u(i: Int) = this[i].toInt() and 0xFF

    private fun ask(frame: ByteArray, what: String, tries: Int = 3, parse: (ByteArray) -> ByteArray?): ByteArray {
        // Drop notices that arrived on their own, but not forever: one sub-mode never stops sending them.
        for (i in 1..200) if (io.receive(1) == null) break
        repeat(tries) {
            if (!io.send(frame)) throw G9Exception("The controller was disconnected")
            val end = System.nanoTime() + TIMEOUT_MS * 1_000_000L
            while (true) {
                val left = ((end - System.nanoTime()) / 1_000_000L).toInt()
                if (left <= 0) break
                val reply = io.receive(left) ?: break
                parse(reply)?.let { return it }
            }
        }
        throw G9Exception("No answer from the controller ($what)")
    }

    /** Accepts a reply of [len] bytes (USB padding is cut off) starting with [head] and with a valid checksum. */
    private fun framed(len: Int, vararg head: Int): (ByteArray) -> ByteArray? = { r ->
        if (r.size >= len && head.indices.all { r.u(it) == head[it] } && Frames.sum8(r, len - 1) == r.u(len - 1))
            r.copyOf(len) else null
    }

    private fun zone(id: Int) = ask(Frames.zoneRead(id), "dead zone", parse = framed(6, 7, id)).u(4)

    private fun ring(strip: Int): Ring {
        val r = ask(Frames.ringRead(strip), "stick light", parse = framed(12, 5, 0x0C, 0x0C, 0, strip))
        val effect = RingEffect.of(r.u(8)) ?: throw G9Exception("The stick light has an effect this app doesn't know")
        return Ring(Hsb(r.u(5), r.u(6), r.u(7)), effect, r.u(9), r.u(10))
    }

    private fun home(): Hsb {
        val r = ask(Frames.homeRead, "Home light", parse = framed(10, 5, 8, 0x0A, 0, 0xC2))
        return Hsb(r.u(5), r.u(6), r.u(7))
    }

    private fun vibrationRaw() = ask(Frames.vibrationRead, "vibration", parse = framed(13, 0x25, 1))
    private fun dpad(fn: Int) = ask(Frames.dpadRead(fn), "D-pad", parse = framed(6, 0x23, fn)).u(4) == 1
    private fun quick() = ask(Frames.quickRead, "quick trigger", parse = framed(5, 0x21, 0)).let { (it.u(2) == 1) to (it.u(3) == 1) }
    private fun swapped() = ask(Frames.layoutRead, "button layout", parse = framed(3, 0x1E)).u(1) == 0x04

    private fun remap(b: BackButton): Int = ask(Frames.remapRead(b), b.name) { r ->
        // For a button that runs a macro the firmware's checksum is one too high.
        val macro = r.size >= 6 && r.u(4) == 0xFF && r.u(5) == (Frames.sum8(r, 5) + 1 and 0xFF)
        if (r.size >= 6 && r.u(0) == 0x1F && r.u(1) == 0 && r.u(2) == b.index &&
            (macro || Frames.sum8(r, 5) == r.u(5))) r else null
    }.let { if (it.u(4) == 0xFF) 0xFF else it.u(3) }

    fun readBack(b: BackButton): BackAction = when (val target = remap(b)) {
        0 -> BackAction.None
        0xFF -> readMacro(b)
        else -> PadKey.of(target)?.let { BackAction.Press(it) }
            ?: BackAction.Unknown("an input this app doesn't know")
    }

    private fun readMacro(b: BackButton): BackAction {
        if (macroReadsUnsafe) return BackAction.Unknown("a macro that can't be read until you reconnect the controller")
        val s = ask(Frames.macroSettingsRead(b), "${b.name} macro", parse = framed(11, 0x53, 0xFD, 0x0B, b.index))
        // Asked once only: a second try while the firmware is stuck can't succeed.
        val e = ask(Frames.macroStepsRead(b), "${b.name} macro", tries = 1) { r ->
            val len = if (r.size > 3) r.u(2) else 0
            if (r.size >= len && len >= 5 && r.u(0) == 0x53 && r.u(1) !in 0xFB..0xFE && r.u(3) == b.index &&
                Frames.sum8(r, len - 1) == r.u(len - 1)) r.copyOf(len) else null
        }
        if (e.u(1) != 0) {
            macroReadsUnsafe = true
            return BackAction.Unknown("a macro with more than ${Macro.MAX_STEPS} steps")
        }
        val steps = (4 until e.size - 1 step 5).map { i ->
            if (i + 4 >= e.size - 1) return BackAction.Unknown("a macro this app can't read")
            val key = PadKey.of(e.u(i + 2)) ?: return BackAction.Unknown("a macro with an input this app doesn't know")
            MacroStep(e.u(i) * 256 + e.u(i + 1), key, e.u(i + 3) * 256 + e.u(i + 4))
        }
        return BackAction.Run(Macro(steps, s.u(5) == 1, s.u(6) == 1, s.u(7) * 256 + s.u(8)))
    }

    private fun info(): ControllerInfo? = try {
        val r = ask(Frames.info, "version", tries = 2) { if (it.size >= 20 && it.u(0) == 0xC9) it else null }
        ControllerInfo(
            firmware = "${r.u(12)}.${r.u(11)}", protocol = "${r.u(18)}.${r.u(17)}",
            made = "%02d%02d-%02d-%02d".format(r.u(13), r.u(14), r.u(15), r.u(16)),
        )
    } catch (_: G9Exception) { null }

    /** Asks something that changes nothing, to see that the controller is there and give it something to do. */
    fun ping(): Boolean = try { ask(Frames.submodeRead, "mode", tries = 1, parse = framed(7, 8, 2, 7)); true } catch (_: G9Exception) { false }

    fun readAll(): ReadResult {
        val info = info()
        // Lenovo's app leaves a sub-mode that floods this channel and drops short Home presses.
        // It isn't stored, so putting the normal one back changes nothing permanent.
        val sub = ask(Frames.submodeRead, "mode", parse = framed(7, 8, 2, 7))
        if (sub.u(5) == 3) ask(Frames.submodeNormal, "mode", parse = framed(7, 8, 2, 7, 1))
        val (ql, qr) = quick()
        val v = vibrationRaw()
        return ReadResult(
            G9Config(
                leftStick = Zone(zone(1), zone(3)), rightStick = Zone(zone(2), zone(4)),
                leftTrigger = Zone(zone(5), zone(7)), rightTrigger = Zone(zone(6), zone(8)),
                quickLeft = ql, quickRight = qr, diagonalLock = dpad(1), swapStickDpad = dpad(4),
                vibrationLeft = v.u(4), vibrationRight = v.u(8),
                leftRing = ring(1), rightRing = ring(2), homeLight = home(), swapFaceButtons = swapped(),
                back = BackButton.entries.associateWith { readBack(it) },
            ), info,
        )
    }

    /**
     * Writes what differs between [now] and [want] and returns what the controller then holds.
     * Throws [G9Exception] if a value didn't stick.
     */
    fun apply(now: G9Config, want: G9Config): G9Config {
        var c = now
        fun check(ok: Boolean, what: String) { if (!ok) throw G9Exception("The controller didn't keep the new $what") }

        fun zones(inId: Int, outId: Int, old: Zone, new: Zone): Zone {
            require(new.inner in 0..99 && new.outer in 1..100 && new.inner < new.outer) { "Dead zone out of range" }
            // Keep inner below outer at every moment: widen first, then narrow.
            val order = if (new.outer >= old.outer) listOf(outId to new.outer, inId to new.inner)
            else listOf(inId to new.inner, outId to new.outer)
            order.forEach { (id, v) ->
                if (v != (if (id == inId) old.inner else old.outer)) {
                    ask(Frames.zoneWrite(id, v), "dead zone", parse = framed(6, 7, id))
                    check(zone(id) == v, "dead zone")
                }
            }
            return new
        }
        c = c.copy(leftStick = zones(1, 3, c.leftStick, want.leftStick))
        c = c.copy(rightStick = zones(2, 4, c.rightStick, want.rightStick))
        c = c.copy(leftTrigger = zones(5, 7, c.leftTrigger, want.leftTrigger))
        c = c.copy(rightTrigger = zones(6, 8, c.rightTrigger, want.rightTrigger))

        if (c.quickLeft != want.quickLeft || c.quickRight != want.quickRight) {
            ask(Frames.quickWrite(want.quickLeft, want.quickRight), "quick trigger", parse = framed(5, 0x21))
            check(quick() == (want.quickLeft to want.quickRight), "quick trigger setting")
            c = c.copy(quickLeft = want.quickLeft, quickRight = want.quickRight)
        }
        fun dpadSet(fn: Int, on: Boolean) {
            ask(Frames.dpadWrite(fn, on), "D-pad", parse = framed(6, 0x23, fn))
            check(dpad(fn) == on, "D-pad setting")
        }
        if (c.diagonalLock != want.diagonalLock) { dpadSet(1, want.diagonalLock); c = c.copy(diagonalLock = want.diagonalLock) }
        if (c.swapStickDpad != want.swapStickDpad) { dpadSet(4, want.swapStickDpad); c = c.copy(swapStickDpad = want.swapStickDpad) }

        if (c.vibrationLeft != want.vibrationLeft || c.vibrationRight != want.vibrationRight) {
            require(want.vibrationLeft in 0..100 && want.vibrationRight in 0..100) { "Vibration out of range" }
            ask(Frames.vibrationWrite(vibrationRaw(), want.vibrationLeft, want.vibrationRight), "vibration", parse = framed(13, 0x25, 1))
            val v = vibrationRaw()
            check(v.u(4) == want.vibrationLeft && v.u(8) == want.vibrationRight, "vibration level")
            c = c.copy(vibrationLeft = want.vibrationLeft, vibrationRight = want.vibrationRight)
        }
        c = c.withLights(setLights(c.lights, want.lights))

        if (c.swapFaceButtons != want.swapFaceButtons) {
            ask(Frames.layoutWrite(want.swapFaceButtons), "button layout", parse = framed(3, 0x1E))
            check(swapped() == want.swapFaceButtons, "button layout")
            c = c.copy(swapFaceButtons = want.swapFaceButtons)
        }
        for (b in BackButton.entries) {
            val new = want.backAction(b)
            if (new == c.backAction(b) || new is BackAction.Unknown) continue
            c = c.copy(back = c.back + (b to setBack(b, c.backAction(b), new)))
        }
        return c
    }

    fun readLights() = Lights(ring(1), ring(2), home())

    /** Writes the lights that differ between [now] and [want], and returns what the controller then holds. */
    fun setLights(now: Lights, want: Lights) = Lights(
        if (now.left != want.left) setRing(1, want.left) else now.left,
        if (now.right != want.right) setRing(2, want.right) else now.right,
        if (now.home != want.home) setHome(want.home) else now.home,
    )

    private fun near(a: Hsb, b: Hsb) =
        kotlin.math.abs(a.h - b.h) <= 2 && kotlin.math.abs(a.s - b.s) <= 2 && kotlin.math.abs(a.b - b.b) <= 2

    private fun Hsb.plusMissing(got: Hsb) =
        Hsb((h + h - got.h).coerceIn(0, 255), (s + s - got.s).coerceIn(0, 100), (b + b - got.b).coerceIn(0, 100))

    private fun setRing(strip: Int, want: Ring): Ring {
        fun write(r: Ring) { ask(Frames.ringWrite(strip, r), "stick light", parse = framed(7, 5, 0x0C, 7, 1, strip)) }
        write(want)
        var got = ring(strip)
        // The firmware rounds colours down; one corrected write lands on the exact value.
        if (got.color != want.color && near(got.color, want.color)) {
            write(want.copy(color = want.color.plusMissing(got.color)))
            got = ring(strip)
        }
        val ok = got.effect == want.effect && (!want.effect.animated || got.speed == want.speed) &&
            if (want.effect.usesLevel) got.level == want.level else want.effect == RingEffect.OFF || near(got.color, want.color)
        if (!ok) throw G9Exception("The controller didn't keep the new stick light")
        return got
    }

    private fun setHome(want: Hsb): Hsb {
        val target = want.copy(b = want.b.coerceAtLeast(1))
        ask(Frames.homeWrite(target), "Home light", parse = framed(10, 5, 8, 0x0A, 1, 0xC2))
        var got = home()
        if (got != target && near(got, target)) {
            ask(Frames.homeWrite(target.plusMissing(got)), "Home light", parse = framed(10, 5, 8, 0x0A, 1, 0xC2))
            got = home()
        }
        // The hue of a grey and the saturation of black aren't stored, so only compare what shows.
        val ok = kotlin.math.abs(got.b - target.b) <= 2 && (target.s <= 2 || target.b <= 2 || near(got, target))
        if (!ok) throw G9Exception("The controller didn't keep the new Home light")
        return got
    }

    private fun setBack(b: BackButton, old: BackAction, new: BackAction): BackAction {
        if (old is BackAction.Run || old is BackAction.Unknown)
            ask(Frames.macroDelete(b), b.name, parse = framed(6, 0x53, 0xFC, 6, b.index, 0))
        when (new) {
            BackAction.None -> ask(Frames.remapClear(b), b.name, parse = framed(6, 0x1F, 2, b.index))
            is BackAction.Press -> ask(Frames.remapWrite(b, new.key), b.name, parse = framed(6, 0x1F, 1, b.index))
            is BackAction.Run -> {
                // Settings first: writing them erases the stored steps.
                ask(Frames.macroSettingsWrite(b, new.macro), b.name, parse = framed(7, 0x53, 0xFD, 7, b.index, 1, 0))
                ask(Frames.macroStepsWrite(b, new.macro), b.name, parse = framed(6, 0x53, 0, 6, b.index, 0))
            }
            is BackAction.Unknown -> return old
        }
        val want = if (new is BackAction.Run && new.macro.steps[0].pauseMs != 0)
            BackAction.Run(new.macro.copy(steps = listOf(new.macro.steps[0].copy(pauseMs = 0)) + new.macro.steps.drop(1))) else new
        val got = readBack(b)
        // If macros can't be read on this connection, knowing that one is assigned has to do.
        if (got != want && !(new is BackAction.Run && macroReadsUnsafe && got is BackAction.Unknown))
            throw G9Exception("The controller didn't keep the new action for ${b.name}")
        return want
    }

    /** The controller drops off USB right after this and comes back as an Xbox pad. */
    fun switchToXbox() { if (!io.send(Frames.toXbox)) throw G9Exception("The controller was disconnected") }

    private companion object { const val TIMEOUT_MS = 400 }
}
