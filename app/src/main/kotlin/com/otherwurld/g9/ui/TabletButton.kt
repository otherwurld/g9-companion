package com.otherwurld.g9.ui

import com.otherwurld.g9.protocol.BackAction
import com.otherwurld.g9.protocol.G9Config
import com.otherwurld.g9.protocol.PadKey

/** What one back button can do on the tablet, by how it is pressed. */
enum class Gesture(val label: String) { TAP("Tap"), DOUBLE("Double tap"), HOLD("Hold") }

val defaultGestures = mapOf(
    Gesture.TAP to TabletAction.RECENTS, Gesture.DOUBLE to TabletAction.NOTIFICATIONS, Gesture.HOLD to TabletAction.QUICK_SETTINGS,
)

/**
 * The controller has no key of its own for this, so a back button sends Home instead, which Android
 * games don't use. The shortcut service catches it before anything else sees it.
 */
val tabletKey = BackAction.Press(PadKey.HOME)
fun G9Config.tabletButtons(): List<Ctl> = Ctl.entries.filter { c -> c.back?.let { backAction(it) == tabletKey } == true }

/**
 * Tells a tap from a double tap and a hold. [later] runs something after a delay in milliseconds
 * and returns a way to call it off. With nothing set for a double tap, a tap acts at once.
 */
class GestureLogic(
    private val actionFor: (Gesture) -> TabletAction?,
    private val later: (Long, () -> Unit) -> (() -> Unit),
    private val run: (Gesture, TabletAction) -> Unit,
) {
    private var down = false
    private var used = false
    private var cancel: (() -> Unit)? = null
    private var tapWaiting = false

    private fun fire(g: Gesture) { actionFor(g)?.let { run(g, it) } }
    private fun stop() { cancel?.invoke(); cancel = null }

    fun key(pressed: Boolean) {
        if (pressed == down) return // key repeat
        down = pressed
        if (pressed) {
            stop()
            used = tapWaiting
            if (tapWaiting) { tapWaiting = false; fire(Gesture.DOUBLE) }
            else cancel = later(HOLD_MS) { used = true; fire(Gesture.HOLD) }
        } else if (!used) {
            stop()
            if (actionFor(Gesture.DOUBLE) == null) fire(Gesture.TAP)
            else { tapWaiting = true; cancel = later(DOUBLE_MS) { tapWaiting = false; fire(Gesture.TAP) } }
        }
    }

    fun reset() { stop(); down = false; used = false; tapWaiting = false }

    companion object { const val HOLD_MS = 400L; const val DOUBLE_MS = 250L }
}

/** Saved as `TAP=RECENTS;HOLD=HOME`. Anything unreadable is skipped. */
object GestureText {
    fun write(m: Map<Gesture, TabletAction>) = m.entries.joinToString(";") { "${it.key.name}=${it.value.name}" }
    fun read(s: String): Map<Gesture, TabletAction> = s.split(';').mapNotNull { part ->
        val g = Gesture.entries.firstOrNull { it.name == part.substringBefore('=') }
        val a = TabletAction.entries.firstOrNull { it.name == part.substringAfter('=') }
        if (g != null && a != null) g to a else null
    }.toMap()
}
