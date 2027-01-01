package com.otherwurld.g9.protocol

/** The four back buttons, with the index the controller uses for them. */
enum class BackButton(val index: Int) { L4(1), R4(2), L5(3), R5(4) }

/** Everything a back button (or a macro step) can press. Codes are the controller's own. */
enum class PadKey(val code: Int, val label: String) {
    UP(0xB0, "D-pad up"), DOWN(0xB1, "D-pad down"), LEFT(0xB2, "D-pad left"), RIGHT(0xB3, "D-pad right"),
    A(0xB4, "A"), B(0xB5, "B"), X(0xB7, "X"), Y(0xB8, "Y"),
    LB(0xBA, "LB"), RB(0xBB, "RB"), VIEW(0xBC, "View"), MENU(0xBD, "Menu"),
    LT(0xBE, "LT"), RT(0xBF, "RT"), L3(0xC0, "L3"), R3(0xC1, "R3"), HOME(0xC2, "Home"),
    LS_LEFT(0xEF, "Left stick left"), LS_UP(0xF1, "Left stick up"),
    LS_RIGHT(0xF3, "Left stick right"), LS_DOWN(0xF5, "Left stick down"),
    RS_LEFT(0xF7, "Right stick left"), RS_UP(0xF9, "Right stick up"),
    RS_RIGHT(0xFB, "Right stick right"), RS_DOWN(0xFD, "Right stick down");

    companion object {
        private val byCode = entries.associateBy { it.code }
        fun of(code: Int): PadKey? = byCode[code]
    }
}

data class MacroStep(val pauseMs: Int, val key: PadKey, val holdMs: Int)

data class Macro(
    val steps: List<MacroStep>,
    /** false: one press runs it all. true: it only advances while the button is held. */
    val whileHeld: Boolean = false,
    val loop: Boolean = false,
    val loopPause: Int = 0,
) {
    companion object {
        /** More than 11 steps needs a second packet, which hangs the controller's firmware. */
        const val MAX_STEPS = 11
        const val MAX_MS = 4095
    }
}

sealed interface BackAction {
    data object None : BackAction
    data class Press(val key: PadKey) : BackAction
    data class Run(val macro: Macro) : BackAction
    /** Something is stored that this app can't represent. It is shown, and never rewritten. */
    data class Unknown(val why: String) : BackAction
}
