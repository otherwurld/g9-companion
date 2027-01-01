package com.otherwurld.g9.ui

/**
 * Decides what each key press does while shortcuts are on. View itself always reaches the game,
 * because Android gives no way to hold a press back and send it later. On the home screen there is
 * no game, and Android would turn View into its Menu key and open a menu, so there it is hidden.
 */
class ShortcutLogic(private val onHomeScreen: () -> Boolean = { false }, private val actionFor: (Ctl) -> TabletAction?) {
    private var viewDown = false
    private val swallowed = mutableSetOf<Ctl>()

    data class Result(val swallow: Boolean, val run: TabletAction? = null)

    fun key(c: Ctl, down: Boolean): Result {
        if (c == Ctl.VIEW) {
            val first = down && !viewDown
            viewDown = down
            if (first && onHomeScreen()) swallowed += c
            // Whoever got the press also gets the release, even if the screen changed in between.
            return Result(if (down) c in swallowed else swallowed.remove(c))
        }
        // A button whose press was used keeps its release too, even if View was let go first.
        if (!down) return Result(swallowed.remove(c))
        if (c in swallowed) return Result(true)
        val action = if (viewDown) actionFor(c) else null
        if (action == null) return Result(false)
        swallowed += c
        return Result(true, action)
    }

    fun reset() { viewDown = false; swallowed.clear() }
}

/** Saved as `LB=RECENTS;Y=NOTIFICATIONS`. Anything unreadable is skipped. */
object ShortcutText {
    fun write(m: Map<Ctl, TabletAction>) = m.entries.joinToString(";") { "${it.key.name}=${it.value.name}" }
    fun read(s: String): Map<Ctl, TabletAction> = s.split(';').mapNotNull { part ->
        val c = Ctl.entries.firstOrNull { it.name == part.substringBefore('=') && it.canBeShortcut }
        val a = TabletAction.entries.firstOrNull { it.name == part.substringAfter('=') }
        if (c != null && a != null) c to a else null
    }.toMap()
}

/** Says plainly whether shortcuts work, and what to do next if they don't yet. */
fun shortcutStatus(s: UiState): String {
    val last = s.lastShortcut
    return when {
        !s.shortcutsOn && s.shortcutsAllowed -> "Android stopped the shortcuts."
        !s.shortcutsOn -> "Shortcuts are off."
        last != null && !last.second -> "Android wouldn't open ${last.first.label}. Try it again from another app."
        last != null -> "Shortcuts work. Last used: ${last.first.label}."
        s.shortcutsHear -> "Shortcuts are on and the controller is heard."
        else -> "Shortcuts are on. Press any button on the controller to check them."
    }
}
