package com.otherwurld.g9.protocol

/** Builds and checks the controller's configuration frames. Pure functions, no I/O. */
object Frames {
    fun sum8(b: ByteArray, end: Int = b.size): Int {
        var s = 0
        for (i in 0 until end) s += b[i].toInt() and 0xFF
        return s and 0xFF
    }

    /** The bytes given, followed by their checksum. */
    fun of(vararg v: Int): ByteArray {
        val b = ByteArray(v.size + 1)
        v.forEachIndexed { i, x -> b[i] = x.toByte() }
        b[v.size] = sum8(b, v.size).toByte()
        return b
    }

    val info = byteArrayOf(0x01, 0x01)

    fun zoneRead(id: Int) = of(0x07, id, 6, 0, 0)
    fun zoneWrite(id: Int, v: Int) = of(0x07, id, 6, 1, v)

    val quickRead = of(0x21, 0, 1, 1)
    fun quickWrite(l: Boolean, r: Boolean) = of(0x21, 1, if (l) 1 else 2, if (r) 1 else 2)

    fun dpadRead(fn: Int) = of(0x23, fn, 6, 0, 0)
    fun dpadWrite(fn: Int, on: Boolean) = of(0x23, fn, 6, 1, if (on) 1 else 0)

    val vibrationRead = of(0x25, 1, 0x0D, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    /** [stored] is the reply to a read: the trigger bytes in it are kept as they are. */
    fun vibrationWrite(stored: ByteArray, l: Int, r: Int): ByteArray {
        val v = IntArray(12) { stored[it].toInt() and 0xFF }
        v[3] = 1; v[4] = l; v[8] = r
        return of(*v)
    }

    fun ringRead(strip: Int) = of(0x05, 0x0C, 6, 0, strip)
    fun ringWrite(strip: Int, r: Ring) =
        of(0x05, 0x0C, 0x0C, 1, strip, r.color.h, r.color.s, r.color.b, r.effect.code, r.speed, r.level)

    val homeRead = of(0x05, 0x08, 6, 0, 0xC2)
    fun homeWrite(c: Hsb) = of(0x05, 0x08, 0x0A, 1, 0xC2, c.h, c.s, c.b.coerceAtLeast(1), 1)

    val layoutRead = byteArrayOf(0x1E, 0, 0x1E)
    fun layoutWrite(swapped: Boolean) = of(0x1E, if (swapped) 0x04 else 0x10)

    fun remapRead(b: BackButton) = of(0x1F, 0, b.index, 0, 0)
    fun remapWrite(b: BackButton, k: PadKey) = of(0x1F, 1, b.index, k.code, 0)
    fun remapClear(b: BackButton) = of(0x1F, 2, b.index, 0, 0)

    fun macroStepsRead(b: BackButton) = of(0x53, 0xFE, 6, b.index, 0)
    fun macroSettingsRead(b: BackButton) = of(0x53, 0xFD, 6, b.index, 0)
    fun macroSettingsWrite(b: BackButton, m: Macro) = of(
        0x53, 0xFD, 0x0B, b.index, 1, if (m.whileHeld) 1 else 0, if (m.loop) 1 else 0,
        m.loopPause shr 8, m.loopPause and 0xFF, 0,
    )
    fun macroStepsWrite(b: BackButton, m: Macro): ByteArray {
        require(m.steps.size in 1..Macro.MAX_STEPS) { "A macro needs 1 to ${Macro.MAX_STEPS} steps" }
        val v = ArrayList<Int>()
        v += listOf(0x53, 0, 5 + m.steps.size * 5, b.index)
        m.steps.forEachIndexed { i, s ->
            val pause = if (i == 0) 0 else s.pauseMs.coerceIn(0, Macro.MAX_MS)
            val hold = s.holdMs.coerceIn(0, Macro.MAX_MS)
            v += listOf(pause shr 8, pause and 0xFF, s.key.code, hold shr 8, hold and 0xFF)
        }
        return of(*v.toIntArray())
    }
    fun macroDelete(b: BackButton) = of(0x53, 0xFC, 5, b.index)

    val submodeRead = of(0x08, 0x02, 5, 0)
    /** Puts back the normal sub-mode. Lenovo's own app leaves one that loses short Home presses. */
    val submodeNormal = of(0x08, 0x02, 7, 1, 1, 1)
    val toXbox = of(0x08, 0x02, 7, 1, 8, 1)

    /** Sent on the gamepad interface, in DS5 mode only. */
    fun ds5ToAndroid(): ByteArray = ByteArray(48).also {
        it[0] = 2; it[2] = 4
        for (i in 45..47) it[i] = 0xFF.toByte()
    }
}
