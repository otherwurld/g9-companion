package com.otherwurld.g9.ui

/**
 * Decides what each key press does while shortcuts are on. View itself always reaches the game,
 * because Android gives no way to hold a press back and send it later.
 */
class ShortcutLogic(private val actionFor: (Ctl) -> TabletAction?) {
    private var viewDown = false
    private val swallowed = mutableSetOf<Ctl>()

    data class Result(val swallow: Boolean, val run: TabletAction? = null)

    fun key(c: Ctl, down: Boolean): Result {
        if (c == Ctl.VIEW) { viewDown = down; return Result(false) }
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
