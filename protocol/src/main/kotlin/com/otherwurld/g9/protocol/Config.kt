package com.otherwurld.g9.protocol

/** Hue is 0-255 (the controller's scale); saturation and brightness are 0-100. */
data class Hsb(val h: Int, val s: Int, val b: Int)

enum class RingEffect(val code: Int, val label: String) {
    SOLID(0x01, "Solid"), BREATHING(0x02, "Breathing"), FLOW(0x03, "Multicolor"),
    RAINBOW(0x04, "Rainbow"), OFF(0xFF, "Off");

    /** These effects ignore the colour, and take their brightness from a separate level. */
    val usesLevel get() = this == RAINBOW || this == FLOW
    val animated get() = this == BREATHING || usesLevel

    companion object { fun of(code: Int) = entries.firstOrNull { it.code == code } }
}

data class Ring(val color: Hsb, val effect: RingEffect, val speed: Int, val level: Int)

/** Every light on the controller. The Home light has no off, so 1 is as dark as it gets. */
data class Lights(val left: Ring, val right: Ring, val home: Hsb) {
    /** Keeps the colours and only stops the rings, so little has to be written to bring them back. */
    fun off(homeToo: Boolean) = Lights(
        left.copy(effect = RingEffect.OFF), right.copy(effect = RingEffect.OFF), if (!homeToo || home.b <= 1) home else Hsb(0, 0, 1),
    )

    /**
     * What to go back to in the morning, when the controller now has these lights and [saved] was
     * kept from before they were turned off. A light that isn't dark was set since then, so it stays.
     */
    fun daytime(saved: Lights?) = if (saved == null) this else Lights(
        if (left.effect == RingEffect.OFF) saved.left else left, if (right.effect == RingEffect.OFF) saved.right else right,
        if (home.b <= 1) saved.home else home,
    )
}

val G9Config.lights get() = Lights(leftRing, rightRing, homeLight)
fun G9Config.withLights(l: Lights) = copy(leftRing = l.left, rightRing = l.right, homeLight = l.home)

data class Zone(val inner: Int, val outer: Int)

/** Everything the controller stores that this app can change. */
data class G9Config(
    val leftStick: Zone = Zone(10, 100),
    val rightStick: Zone = Zone(10, 100),
    val leftTrigger: Zone = Zone(5, 95),
    val rightTrigger: Zone = Zone(5, 95),
    val quickLeft: Boolean = false,
    val quickRight: Boolean = false,
    val diagonalLock: Boolean = false,
    val swapStickDpad: Boolean = false,
    val vibrationLeft: Int = 75,
    val vibrationRight: Int = 75,
    val leftRing: Ring = Ring(Hsb(127, 100, 50), RingEffect.SOLID, 128, 128),
    val rightRing: Ring = Ring(Hsb(127, 100, 50), RingEffect.SOLID, 128, 128),
    val homeLight: Hsb = Hsb(0, 0, 100),
    val swapFaceButtons: Boolean = false,
    val back: Map<BackButton, BackAction> = BackButton.entries.associateWith { BackAction.None },
) {
    fun backAction(b: BackButton): BackAction = back[b] ?: BackAction.None
}

data class ControllerInfo(val firmware: String, val protocol: String, val made: String)

/** Profiles as plain `name=value` lines, so they can be read, edited and shared. */
object ProfileText {
    // Files saved before the app was called PadAway start with this, so it stays.
    private const val HEADER = "# G9 Companion profile 1"

    fun write(c: G9Config): String = buildString {
        appendLine(HEADER)
        fun put(k: String, v: Any) = appendLine("$k=$v")
        fun zone(k: String, z: Zone) = put(k, "${z.inner},${z.outer}")
        fun ring(k: String, r: Ring) =
            put(k, "${r.effect.name},${r.color.h},${r.color.s},${r.color.b},${r.speed},${r.level}")
        zone("leftStick", c.leftStick); zone("rightStick", c.rightStick)
        zone("leftTrigger", c.leftTrigger); zone("rightTrigger", c.rightTrigger)
        put("quickLeft", c.quickLeft); put("quickRight", c.quickRight)
        put("diagonalLock", c.diagonalLock); put("swapStickDpad", c.swapStickDpad)
        put("vibrationLeft", c.vibrationLeft); put("vibrationRight", c.vibrationRight)
        ring("leftRing", c.leftRing); ring("rightRing", c.rightRing)
        put("homeLight", "${c.homeLight.h},${c.homeLight.s},${c.homeLight.b}")
        put("swapFaceButtons", c.swapFaceButtons)
        BackButton.entries.forEach { b -> action(c.backAction(b))?.let { put(b.name, it) } }
    }

    private fun action(a: BackAction): String? = when (a) {
        BackAction.None -> "none"
        is BackAction.Press -> "press,${a.key.name}"
        is BackAction.Run -> with(a.macro) {
            "macro,${if (whileHeld) "held" else "press"},${if (loop) "loop" else "once"},$loopPause," +
                steps.joinToString(";") { "${it.pauseMs}:${it.key.name}:${it.holdMs}" }
        }
        is BackAction.Unknown -> null // left out: applying the profile then leaves that button alone
    }

    /** Missing lines keep the value from [base]. Throws IllegalArgumentException on bad input. */
    fun read(text: String, base: G9Config): G9Config {
        val lines = text.trimStart('\uFEFF').lines().map { it.trim() }
        require(lines.firstOrNull() == HEADER) { "This file isn't a PadAway profile" }
        val m = lines.drop(1).filter { it.isNotEmpty() && !it.startsWith("#") }.associate {
            require('=' in it) { "Can't read the line \"$it\"" }
            it.substringBefore('=') to it.substringAfter('=')
        }
        fun ints(k: String, n: Int): List<Int>? = m[k]?.let { v ->
            val p = v.split(',').map { it.toIntOrNull() }
            require(p.size == n && p.all { it != null }) { "Bad value for $k" }
            p.filterNotNull()
        }
        fun range(k: String, v: Int, r: IntRange): Int { require(v in r) { "Value out of range for $k" }; return v }
        fun zone(k: String, d: Zone) = ints(k, 2)?.let { (i, o) ->
            require(i in 0..99 && o in 1..100 && i < o) { "Value out of range for $k" }
            Zone(i, o)
        } ?: d
        fun bool(k: String, d: Boolean) = m[k]?.let { requireNotNull(it.toBooleanStrictOrNull()) { "Bad value for $k" } } ?: d
        fun vib(k: String, d: Int) = ints(k, 1)?.let { range(k, it[0], 0..100) } ?: d
        fun hsb(k: String, p: List<Int>) = Hsb(range(k, p[0], 0..255), range(k, p[1], 0..100), range(k, p[2], 0..100))
        fun ring(k: String, d: Ring): Ring {
            val v = m[k] ?: return d
            val effect = requireNotNull(RingEffect.entries.firstOrNull { it.name == v.substringBefore(',') }) { "Bad value for $k" }
            val p = v.split(',').drop(1).map { requireNotNull(it.toIntOrNull()) { "Bad value for $k" } }
            require(p.size == 5) { "Bad value for $k" }
            return Ring(hsb(k, p), effect, range(k, p[3], 0..255), range(k, p[4], 0..255))
        }
        fun key(k: String, s: String) = requireNotNull(PadKey.entries.firstOrNull { it.name == s }) { "Unknown button in $k" }
        fun back(b: BackButton): BackAction {
            val v = m[b.name] ?: return base.backAction(b)
            val p = v.split(',')
            return when {
                v == "none" -> BackAction.None
                p[0] == "press" && p.size == 2 -> BackAction.Press(key(b.name, p[1]))
                p[0] == "macro" && p.size == 5 -> {
                    val steps = p[4].split(';').map { s ->
                        val q = s.split(':')
                        require(q.size == 3) { "Bad macro in ${b.name}" }
                        fun ms(t: String) = range(b.name, requireNotNull(t.toIntOrNull()) { "Bad macro in ${b.name}" }, 0..Macro.MAX_MS)
                        MacroStep(ms(q[0]), key(b.name, q[1]), ms(q[2]))
                    }
                    require(steps.size <= Macro.MAX_STEPS) { "The macro on ${b.name} is too long" }
                    val pause = requireNotNull(p[3].toIntOrNull()) { "Bad macro in ${b.name}" }
                    BackAction.Run(Macro(steps, p[1] == "held", p[2] == "loop", range(b.name, pause, 0..0xFFFF)))
                }
                else -> throw IllegalArgumentException("Bad value for ${b.name}")
            }
        }
        return G9Config(
            zone("leftStick", base.leftStick), zone("rightStick", base.rightStick),
            zone("leftTrigger", base.leftTrigger), zone("rightTrigger", base.rightTrigger),
            bool("quickLeft", base.quickLeft), bool("quickRight", base.quickRight),
            bool("diagonalLock", base.diagonalLock), bool("swapStickDpad", base.swapStickDpad),
            vib("vibrationLeft", base.vibrationLeft), vib("vibrationRight", base.vibrationRight),
            ring("leftRing", base.leftRing), ring("rightRing", base.rightRing),
            ints("homeLight", 3)?.let { hsb("homeLight", it) } ?: base.homeLight,
            bool("swapFaceButtons", base.swapFaceButtons),
            BackButton.entries.associateWith { back(it) },
        )
    }
}
