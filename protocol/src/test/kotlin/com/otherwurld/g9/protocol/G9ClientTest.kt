package com.otherwurld.g9.protocol

import kotlin.test.*

private fun hex(s: String) = s.split(" ").map { it.toInt(16).toByte() }.toByteArray()

/** A stand-in that behaves the way the controller's firmware is documented to, quirks included. */
class FakeG9 : Transport {
    val zones = intArrayOf(0, 10, 10, 100, 100, 5, 5, 95, 95)
    var quick = intArrayOf(2, 2)
    val dpad = mutableMapOf(1 to 0, 4 to 0)
    var vib = intArrayOf(75, 0, 0, 0, 75, 0, 0, 0)
    val rings = mutableMapOf(1 to intArrayOf(127, 100, 50, 1, 128, 128), 2 to intArrayOf(127, 100, 50, 1, 128, 128))
    var home = intArrayOf(0, 0, 100)
    var layout = 0x10
    val remap = IntArray(5)
    val settings = Array(5) { intArrayOf(0, 0, 0, 0) }
    val steps = Array(5) { ByteArray(0) }
    var longMacro = 0
    var submode = 1
    val sent = mutableListOf<ByteArray>()
    val out = ArrayDeque<ByteArray>()
    var stuck = false
    var dropReplies = 0
    var ignoreWrites = false

    override fun receive(timeoutMs: Int): ByteArray? = out.removeFirstOrNull()
    private fun reply(vararg v: Int) { if (dropReplies > 0) dropReplies-- else out += Frames.of(*v).copyOf(64) }

    override fun send(frame: ByteArray): Boolean {
        sent += frame
        val f = IntArray(frame.size) { frame[it].toInt() and 0xFF }
        when (f[0]) {
            0x01 -> out += hex("C9 00 00 00 00 00 00 01 00 00 00 0A 00 14 17 0B 15 08 02 00")
            0x07 -> { if (f[3] == 1 && !ignoreWrites) zones[f[1]] = f[4]; reply(7, f[1], 6, f[3], zones[f[1]]) }
            0x21 -> { if (f[1] == 1) quick = intArrayOf(f[2], f[3]); reply(0x21, f[1], quick[0], quick[1]) }
            0x23 -> { if (f[3] == 1) dpad[f[1]] = f[4]; reply(0x23, f[1], 6, f[3], dpad.getValue(f[1])) }
            0x25 -> { if (f[3] == 1) vib = f.copyOfRange(4, 12); reply(0x25, 1, 0x0D, f[3], *vib) }
            0x1E -> { if (f[1] != 0) layout = f[1]; reply(0x1E, layout) }
            0x08 -> { if (f[3] == 1) submode = f[5]; reply(8, 2, 7, f[3], 1, submode) }
            0x05 -> if (f[1] == 0x0C) {
                if (f[3] == 1) {
                    val old = rings.getValue(f[4])
                    val dim = { v: Int -> if (v == 0 || v == 100) v else v - 1 }
                    rings[f[4]] = intArrayOf(dim(f[5]), dim(f[6]), dim(f[7]), f[8], f[9], if (f[8] == 4) f[10] else old[5])
                    reply(5, 0x0C, 7, 1, f[4], 1)
                } else reply(5, 0x0C, 0x0C, 0, f[4], *rings.getValue(f[4]))
            } else {
                if (f[3] == 1) home = f.copyOfRange(5, 8)
                reply(5, 8, 0x0A, f[3], 0xC2, *home, 1)
            }
            0x1F -> {
                val b = f[2]
                when (f[1]) {
                    0 -> if (remap[b] == 0xFF) {
                        val r = Frames.of(0x1F, 0, b, 0xFF, 0xFF); r[5]++; out += r
                    } else reply(0x1F, 0, b, remap[b], 0)
                    1 -> { remap[b] = f[3]; reply(*f.dropLast(1).toIntArray()) }
                    2 -> { remap[b] = 0; reply(*f.dropLast(1).toIntArray()) }
                }
            }
            0x53 -> {
                val b = f[3]
                when (f[1]) {
                    0xFE -> if (!stuck) {
                        if (longMacro == b) { stuck = true; reply(0x53, 1, 10, b, 0, 0, 0xB4, 0, 50) }
                        else reply(0x53, 0, 5 + steps[b].size, b, *steps[b].map { it.toInt() and 0xFF }.toIntArray())
                    }
                    0xFD -> if (f[4] == 0) reply(0x53, 0xFD, 0x0B, b, 0, *settings[b], 0)
                    else { settings[b] = f.copyOfRange(5, 9); steps[b] = ByteArray(0); reply(0x53, 0xFD, 7, b, 1, 0) }
                    0xFC -> { steps[b] = ByteArray(0); settings[b] = IntArray(4); if (remap[b] == 0xFF) remap[b] = 0; longMacro = 0; reply(0x53, 0xFC, 6, b, 0) }
                    0 -> { steps[b] = frame.copyOfRange(4, frame.size - 1); remap[b] = 0xFF; reply(0x53, 0, 6, b, 0) }
                }
            }
        }
        return true
    }
}

class G9ClientTest {
    private val pad = FakeG9()
    private val client = G9Client(pad)

    @Test fun framesMatchTheDocumentedBytes() {
        fun same(s: String, b: ByteArray) = assertContentEquals(hex(s), b)
        same("07 01 06 00 00 0E", Frames.zoneRead(1))
        same("07 01 06 01 0F 1E", Frames.zoneWrite(1, 15))
        same("21 00 01 01 23", Frames.quickRead)
        same("23 01 06 01 01 2C", Frames.dpadWrite(1, true))
        same("25 01 0D 00 00 00 00 00 00 00 00 00 33", Frames.vibrationRead)
        same("05 08 06 00 C2 D5", Frames.homeRead)
        same("05 08 0A 01 C2 00 00 01 01 DC", Frames.homeWrite(Hsb(0, 0, 0))) // never below 1
        same("05 0C 0C 01 02 C0 64 64 01 80 80 A9", Frames.ringWrite(2, Ring(Hsb(192, 100, 100), RingEffect.SOLID, 128, 128)))
        same("1E 10 2E", Frames.layoutWrite(false)); same("1E 04 22", Frames.layoutWrite(true))
        same("1F 01 01 C0 00 E1", Frames.remapWrite(BackButton.L4, PadKey.L3))
        same("1F 01 04 F1 00 15", Frames.remapWrite(BackButton.R5, PadKey.LS_UP))
        same("1F 01 04 C2 00 E6", Frames.remapWrite(BackButton.R5, PadKey.HOME))
        same("08 02 05 00 0F", Frames.submodeRead); same("08 02 07 01 01 01 14", Frames.submodeNormal)
        same("08 02 07 01 08 01 1B", Frames.toXbox)
        val m = Macro(listOf(MacroStep(0, PadKey.X, 100), MacroStep(300, PadKey.Y, 100)), loop = true, loopPause = 0x07D0)
        same("53 FD 0B 03 01 00 01 07 D0 00 37", Frames.macroSettingsWrite(BackButton.L5, m))
        same("53 00 0F 03 00 00 B7 00 64 01 2C B8 00 64 C9", Frames.macroStepsWrite(BackButton.L5, m))
    }

    @Test fun readsEverything() {
        val r = client.readAll()
        assertEquals(G9Config(), r.config)
        assertEquals(ControllerInfo("0.10", "2.8", "2023-11-21"), r.info)
    }

    @Test fun writesEverythingAndReadsItBack() {
        val want = G9Config(
            Zone(0, 90), Zone(20, 99), Zone(1, 50), Zone(60, 100), true, false, true, true, 25, 100,
            Ring(Hsb(200, 80, 40), RingEffect.BREATHING, 10, 128), Ring(Hsb(127, 100, 50), RingEffect.RAINBOW, 255, 33),
            Hsb(10, 100, 30), true,
            mapOf(
                BackButton.L4 to BackAction.Press(PadKey.L3), BackButton.R4 to BackAction.None,
                BackButton.L5 to BackAction.Run(Macro(listOf(MacroStep(0, PadKey.X, 100), MacroStep(300, PadKey.LS_UP, 4095)), true, true, 2000)),
                BackButton.R5 to BackAction.Press(PadKey.HOME),
            ),
        )
        val got = client.apply(client.readAll().config, want)
        assertEquals(got, client.readAll().config)
        assertEquals(want.copy(rightRing = got.rightRing), got)
        assertEquals(33, got.rightRing.level)
        // and all the way back
        assertEquals(G9Config().back, client.apply(got, G9Config()).back)
    }

    @Test fun onlySendsWhatChanged() {
        val now = client.readAll().config
        pad.sent.clear()
        client.apply(now, now)
        assertEquals(0, pad.sent.size)
        client.apply(now, now.copy(leftStick = Zone(15, 100)))
        assertEquals(2, pad.sent.size) // one write, one read-back
    }

    @Test fun correctsTheFirmwaresColourRounding() {
        val now = client.readAll().config
        val want = now.leftRing.copy(color = Hsb(179, 100, 25))
        assertEquals(Hsb(179, 100, 25), client.apply(now, now.copy(leftRing = want)).leftRing.color)
    }

    @Test fun stopsReadingMacrosAfterALongOne() {
        pad.remap[1] = 0xFF; pad.longMacro = 1
        pad.remap[3] = 0xFF; pad.steps[3] = hex("00 00 B4 00 64")
        val c = client.readAll().config
        assertTrue(c.backAction(BackButton.L4) is BackAction.Unknown)
        assertTrue(c.backAction(BackButton.L5) is BackAction.Unknown)
        assertEquals(1, pad.sent.count { it[0] == 0x53.toByte() && it[1] == 0xFE.toByte() })
        // a macro it couldn't read is never overwritten by a profile, but can be replaced on purpose
        pad.sent.clear()
        client.apply(G9Config(), c)
        assertEquals(0, pad.sent.size)
        val fixed = client.apply(c, c.copy(back = c.back + (BackButton.L4 to BackAction.Press(PadKey.A))))
        assertEquals(BackAction.Press(PadKey.A), fixed.backAction(BackButton.L4))
        assertEquals(0xB4, pad.remap[1])
    }

    @Test fun ignoresNoticesRetriesAndReportsFailures() {
        pad.out += hex("53 FB 06 03 00 57"); pad.dropReplies = 2
        client.readAll()
        val now = client.readAll().config
        pad.ignoreWrites = true
        assertFailsWith<G9Exception> { client.apply(now, now.copy(leftStick = Zone(15, 100))) }
        val dead = G9Client(object : Transport { override fun send(frame: ByteArray) = false; override fun receive(timeoutMs: Int) = null })
        assertFailsWith<G9Exception> { dead.readAll() }
    }

    @Test fun pingChangesNothingAndNeverThrows() {
        assertTrue(G9Client(FakeG9()).ping())
        assertFalse(G9Client(object : Transport { override fun send(frame: ByteArray) = false; override fun receive(timeoutMs: Int) = null }).ping())
    }

    @Test fun aFloodOfNoticesDoesNotHangIt() {
        assertFalse(G9Client(object : Transport { override fun send(frame: ByteArray) = true; override fun receive(timeoutMs: Int) = ByteArray(64) }).ping())
    }

    @Test fun leavesLenovosSubmode() {
        pad.submode = 3; client.readAll(); assertEquals(1, pad.submode)
    }

    @Test fun zonesNeverCross() {
        val now = client.readAll().config
        pad.sent.clear()
        val a = client.apply(now, now.copy(leftTrigger = Zone(2, 4)))
        assertEquals(listOf(5, 7), pad.sent.filter { it[3].toInt() == 1 }.map { it[1].toInt() })
        pad.sent.clear()
        client.apply(a, a.copy(leftTrigger = Zone(50, 95)))
        assertEquals(listOf(7, 5), pad.sent.filter { it[3].toInt() == 1 }.map { it[1].toInt() })
    }

    @Test fun profilesRoundTrip() {
        val c = G9Config(
            leftStick = Zone(3, 97), swapFaceButtons = true,
            back = mapOf(
                BackButton.L4 to BackAction.Press(PadKey.L3), BackButton.R4 to BackAction.None, BackButton.L5 to BackAction.Press(PadKey.A),
                BackButton.R5 to BackAction.Run(Macro(listOf(MacroStep(0, PadKey.X, 100), MacroStep(300, PadKey.RS_DOWN, 50)), true, false, 500)),
            ),
        )
        assertEquals(c, ProfileText.read(ProfileText.write(c), G9Config()))
        val partial = "# G9 Companion profile 1\r\nleftStick=5,50\r\n"
        assertEquals(c.copy(leftStick = Zone(5, 50)), ProfileText.read(partial, c))
        for (bad in listOf("hello", "# G9 Companion profile 1\nleftStick=50,5", "# G9 Companion profile 1\nL4=press,TURBO",
            "# G9 Companion profile 1\nhomeLight=1,2", "# G9 Companion profile 1\nL4=macro,held"))
            assertFailsWith<IllegalArgumentException>(bad) { ProfileText.read(bad, c) }
    }

    @Test fun lightsGoOffAndComeBackExactly() {
        pad.rings[1] = intArrayOf(10, 90, 73, 1, 128, 128); pad.rings[2] = intArrayOf(0, 100, 50, 4, 60, 200); pad.home = intArrayOf(40, 50, 60)
        val day = client.readLights()
        for (night in 1..5) { // repeated nights must not slowly darken the colours
            client.setLights(client.readLights(), day.off(true))
            val dark = client.readLights()
            assertEquals(listOf(RingEffect.OFF, RingEffect.OFF), listOf(dark.left.effect, dark.right.effect)); assertEquals(1, dark.home.b)
            assertEquals(day, dark.daytime(day))
            client.setLights(dark, dark.daytime(day))
            assertEquals(day, client.readLights())
        }
    }

    @Test fun nothingIsWrittenWhenTheLightsAreAlreadyRight() {
        val dark = client.setLights(client.readLights(), client.readLights().off(true))
        pad.sent.clear()
        client.setLights(dark, dark.off(true))
        assertEquals(0, pad.sent.size)
    }

    @Test fun theHomeLightCanStayAndALightSetAtNightIsKept() {
        val day = client.readLights()
        assertEquals(day.home, day.off(false).home)
        val mine = day.left.copy(color = Hsb(5, 100, 100))
        assertEquals(day.copy(left = mine), day.off(true).copy(left = mine).daytime(day))
        assertEquals(day, day.daytime(null))
    }
}
