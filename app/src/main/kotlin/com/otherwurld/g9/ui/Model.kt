package com.otherwurld.g9.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.otherwurld.g9.protocol.BackButton
import com.otherwurld.g9.protocol.G9Config

/** Every control on the G9, in the order its label appears beside the grip (top to bottom). */
enum class Ctl(val cap: String, val full: String, val left: Boolean, val back: BackButton? = null) {
    LT("LT", "Left trigger", true), LB("LB", "Left bumper", true), VIEW("View", "View", true),
    LS("LS", "Left stick", true), DPAD("D-pad", "D-pad", true), M("M", "M", true),
    L4("L4", "Upper left back button", true, BackButton.L4), L5("L5", "Lower left back button", true, BackButton.L5),
    RT("RT", "Right trigger", false), RB("RB", "Right bumper", false), MENU("Menu", "Menu", false),
    Y("Y", "Y", false), X("X", "X", false), B("B", "B", false), A("A", "A", false),
    RS("RS", "Right stick", false), HOME("Home", "Home", false),
    R4("R4", "Upper right back button", false, BackButton.R4), R5("R5", "Lower right back button", false, BackButton.R5);

    /** Android can't see D-pad presses (they arrive as an axis) or M; View and Menu together change mode. */
    val canBeShortcut get() = this in setOf(LB, RB, LS, RS, A, B, X, Y)
}

/** What a shortcut can do on the tablet. */
enum class TabletAction(val label: String) {
    RECENTS("Recent apps"), NOTIFICATIONS("Notifications"), QUICK_SETTINGS("Quick settings"),
    HOME("Home screen"), BACK("Back"), CLOSE_APP("Close app"), LAST_APP("Last app"), OPEN_APP("Open an app"),
    SCREENSHOT("Screenshot"), PLAY_PAUSE("Play or pause"), MUTE("Mute"),
    VOLUME_UP("Volume up"), VOLUME_DOWN("Volume down"),
    BRIGHTER("Brighter"), DIMMER("Dimmer"), LOCK("Lock screen"), POWER("Power menu"), LIGHTS("Controller lights"),
}

/** An app a shortcut can open. */
data class AppEntry(val id: String, val label: String, val icon: ImageBitmap? = null)

val defaultShortcuts = mapOf(
    Ctl.LB to TabletAction.RECENTS, Ctl.RB to TabletAction.QUICK_SETTINGS,
    Ctl.Y to TabletAction.NOTIFICATIONS, Ctl.A to TabletAction.HOME, Ctl.B to TabletAction.BACK,
    Ctl.X to TabletAction.CLOSE_APP,
)

/** What is being pressed right now. Read only while drawing, so stick movement never recomposes. */
@Stable
class LivePad {
    val down = mutableStateMapOf<Ctl, Boolean>()
    var lx by mutableFloatStateOf(0f); var ly by mutableFloatStateOf(0f)
    var rx by mutableFloatStateOf(0f); var ry by mutableFloatStateOf(0f)
    var lt by mutableFloatStateOf(0f); var rt by mutableFloatStateOf(0f)
    var dx by mutableFloatStateOf(0f); var dy by mutableFloatStateOf(0f)
}

/** What can be seen and tapped on a side. Each back button only exists on the back. */
fun Layer.shows(c: Ctl) = if (this == Layer.BACK) c.back != null || c in shoulders else c.back == null

enum class Link(val label: String) {
    NONE("Not connected. If it's asleep, press Home on it."), NEEDS_PERMISSION("Allow USB access"), READING("Reading the controller"),
    READY("Connected"), XBOX("Xbox mode"), DS5("PS5 mode"), ERROR("Couldn't read the controller"),
}

/** Which side of the controller is drawn, and which set of labels it carries. */
enum class Layer(val label: String) { FRONT("Front"), BACK("Back"), VIEW("View + button") }

enum class Finish(val label: String) { DARK_SILVER("Dark silver"), SILVER("Silver"), BLACK("Black") }

enum class Page(val label: String) { SETUPS("Setups"), BUTTONS("Buttons"), TUNE("Sticks and triggers") }

/** What the sticks and triggers page can adjust, in the order of its switch. */
val tunable = listOf(Ctl.LT, Ctl.LS, Ctl.DPAD, Ctl.RS, Ctl.RT)

data class UiState(
    val link: Link = Link.NONE,
    val name: String = "Legion G9",
    val config: G9Config = G9Config(),
    val page: Page = Page.SETUPS,
    val selected: Ctl? = null,
    val layer: Layer = Layer.FRONT,
    val finish: Finish = Finish.DARK_SILVER,
    val shortcuts: Map<Ctl, TabletAction> = defaultShortcuts,
    /** What the tablet button does, if a back button is one. */
    val gestures: Map<Gesture, TabletAction> = defaultGestures,
    /** Which app each "Open an app" opens, by the name of its button or gesture. */
    val apps: Map<String, AppEntry> = emptyMap(),
    /** The apps on the tablet, once the list has been asked for. */
    val installed: List<AppEntry> = emptyList(),
    val shortcutsOn: Boolean = false,
    /** The switch is on in Android's settings. Android can still have stopped the service. */
    val shortcutsAllowed: Boolean = false,
    /** The shortcut service has seen a press from the controller, so shortcuts can work. */
    val shortcutsHear: Boolean = false,
    /** The steps for turning shortcuts on are showing. */
    val guide: Boolean = false,
    /** Android's Accessibility settings were opened from the guide, so the switch has been tried. */
    val triedSwitch: Boolean = false,
    /** The last thing a shortcut opened, and whether Android did it. */
    val lastShortcut: Pair<TabletAction, Boolean>? = null,
    /** Talk to the controller now and then, so it doesn't fall asleep. */
    val keepAwake: Boolean = true,
    val awakePanel: Boolean = false,
    /** When the controller's lights go off. */
    val night: Night = Night(),
    val nightPanel: Boolean = false,
    /** The lights are off now, or will be as soon as the controller can be reached. [config] keeps the daytime ones. */
    val dark: Boolean = false,
    /** When the schedule next changes the lights, in words. */
    val nextNight: String? = null,
    val clock24: Boolean = false,
    /** It left USB by itself: asleep, unplugged or a loose connection. They look the same from here. */
    val dropped: Boolean = false,
    /** When that last happened, in words. */
    val lastDrop: String? = null,
    /** The setup being looked at, which isn't on the controller until it is used. */
    val setup: Setup = Setup.DEFAULT,
    /** What a setup replaced, for Undo. */
    val before: G9Config? = null,
    /** What the controller held before this app first changed it. */
    val original: G9Config? = null,
    val update: Update = Update.None,
    /** The person put the update off. Asked again the next time the app is opened. */
    val updateLater: Boolean = false,
    val message: String? = null,
    val busy: Boolean = false,
)

private fun UiState.says(a: TabletAction?, key: String) = if (a == TabletAction.OPEN_APP) apps[key]?.label ?: a.label else a?.label
/** What a shortcut does, in words. Null means nothing. */
fun UiState.does(c: Ctl): String? = says(shortcuts[c], c.name)
fun UiState.does(g: Gesture): String? = says(gestures[g], g.name)

/** One step of brightness, 1 to 255. Eyes notice small changes more when it is dark, so dark steps are smaller. */
fun stepBrightness(now: Int, up: Boolean): Int {
    val at = if (now <= 1) 0 else Math.round(Math.sqrt(now.coerceAtMost(255) / 255.0) * 10).toInt() // 1 is the darkest there is
    val step = at + if (up) 1 else -1
    val f = step.coerceIn(0, 10) / 10.0
    return Math.round(f * f * 255).toInt().coerceAtLeast(1)
}
