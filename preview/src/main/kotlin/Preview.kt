import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.Density
import com.otherwurld.g9.protocol.*
import com.otherwurld.g9.ui.*
import java.io.File

private val fonts = File("../app/src/main/res/font")
private val barlow = FontFamily(
    Font(File(fonts, "barlow_regular.ttf"), FontWeight.Normal),
    Font(File(fonts, "barlow_medium.ttf"), FontWeight.Medium),
    Font(File(fonts, "barlow_semibold.ttf"), FontWeight.SemiBold),
)

private object NoActions : PadActions {
    override fun open(p: Page) {}
    override fun pick(p: Setup) {}
    override fun use(p: Setup) {}
    override fun undo() {}
    override fun restore() {}
    override fun tune(edit: (G9Config) -> G9Config) {}
    override fun select(c: Ctl?) {}
    override fun show(l: Layer) {}
    override fun setFinish(f: Finish) {}
    override fun setBack(c: Ctl, a: BackAction) {}
    override fun setShortcut(c: Ctl, a: TabletAction?, app: AppEntry?) {}
    override fun setGesture(g: Gesture, a: TabletAction?, app: AppEntry?) {}
    override fun listApps() {}
    override fun guide(show: Boolean) {}
    override fun openAccessibility() {}
    override fun awake(show: Boolean) {}
    override fun setKeepAwake(on: Boolean) {}
    override fun setDark(dark: Boolean) {}
    override fun setNight(edit: (Night) -> Night) {}
    override fun nightPanel(show: Boolean) {}
    override fun updateLater() {}
    override fun openAppInfo() {}
    override fun connect() {}
    override fun update() {}
}

/** 2560x1600 is the Legion Y700's screen; [density] 2 or 2.5 covers its display-size settings. */
private fun shot(out: File, name: String, density: Float, s: UiState, live: LivePad = LivePad(), readme: Boolean = false) {
    val scene = ImageComposeScene(if (readme) 1920 else 2560, if (readme) 1200 else 1600, Density(density)) {
        CompositionLocalProvider(LocalFont provides barlow) {
            Box(Modifier.fillMaxSize().background(Ink.page)) { FixedWidth { ControllerPage(s, live, NoActions) } }
        }
    }
    var img = scene.render(0)
    for (i in 1..12) img = scene.render(i * 50_000_000L)
    if (readme) File(out, "$name.webp").writeBytes(img.encodeToData(org.jetbrains.skia.EncodedImageFormat.WEBP, 88)!!.bytes)
    else File(out, "$name.png").writeBytes(img.encodeToData()!!.bytes)
    scene.close()
}

/** Shows [c] in use, so the sticks and triggers page has something to draw. */
private fun LivePad.demo(c: Ctl?) {
    lx = if (c == Ctl.LS) 0.5f else 0f; ly = if (c == Ctl.LS) -0.4f else 0f
    rx = if (c == Ctl.RS) -0.3f else 0f; ry = if (c == Ctl.RS) 0.35f else 0f
    lt = if (c == Ctl.LT) 0.6f else 0f; rt = if (c == Ctl.RT) 0.35f else 0f; dx = if (c == Ctl.DPAD) 1f else 0f
}

/** Every state of the controller page, for the clickable web preview. Slow, so it can be split in parts. */
private fun tour(out: File, before: G9Config, part: Int, parts: Int, setupsOnly: Boolean) {
    var n = 0
    // As it is for someone who has just opened the app and turned shortcuts on.
    val cfg = Setup.DEFAULT.on(before.copy(back = before.back - BackButton.L5 - BackButton.R5))
    var s by mutableStateOf(UiState(link = Link.READY, config = cfg, original = before, shortcutsOn = true, shortcutsHear = true))
    val live = LivePad()
    val scene = ImageComposeScene(1920, 1200, Density(1.5f)) {
        CompositionLocalProvider(LocalFont provides barlow) {
            Box(Modifier.fillMaxSize().background(Ink.page)) { FixedWidth { ControllerPage(s, live, NoActions) } }
        }
    }
    var t = 0L
    fun save(name: String) {
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        var img = scene.render(t)
        repeat(4) { t += 150_000_000L; img = scene.render(t) }
        File(out, "$name.webp".lowercase()).writeBytes(img.encodeToData(org.jetbrains.skia.EncodedImageFormat.WEBP, 82)!!.bytes)
    }
    val views = Layer.entries.flatMap { l -> (listOf<Ctl?>(null) + Ctl.entries.filter(l::shows)).map { Triple(l.name, l, it) } } + tunable.map { Triple("TUNE", Layer.FRONT, it) }
    for (f in Finish.entries) for (p in Setup.entries) {
        if (n++ % parts != part) continue
        live.demo(null)
        s = s.copy(finish = f, layer = Layer.FRONT, selected = null, page = Page.SETUPS, setup = p)
        save("${f.name.substringBefore("_")}-SETUPS-${p.name}")
    }
    if (part == 0) {
        s = s.copy(finish = Finish.DARK_SILVER, page = Page.SETUPS, setup = Setup.DEFAULT, guide = true, shortcutsOn = false)
        save("DARK-GUIDE-1")
        s = s.copy(guide = false, shortcutsOn = true)
    }
    if (!setupsOnly) for (f in Finish.entries) for ((name, l, c) in views) {
        if (n++ % parts != part) continue
        val tune = name == "TUNE"
        live.demo(c.takeIf { tune })
        s = s.copy(finish = f, layer = l, selected = c, page = if (tune) Page.TUNE else Page.BUTTONS)
        save("${f.name.substringBefore("_")}-$name-${c?.name ?: "none"}")
    }
    scene.close()
}

fun main(args: Array<String>) {
    val out = File(args.firstOrNull() ?: "out").also { it.mkdirs() }
    val lights = Ring(Hsb(127, 100, 50), RingEffect.RAINBOW, 128, 255)
    val cfg = G9Config(
        leftRing = lights, rightRing = lights,
        back = mapOf(BackButton.L4 to BackAction.Press(PadKey.L3), BackButton.R4 to BackAction.Press(PadKey.R3), BackButton.R5 to BackAction.Press(PadKey.A)),
    )
    val s = UiState(link = Link.READY, config = cfg, page = Page.BUTTONS)
    if (args.getOrNull(1) == "tour") return tour(out, cfg, args.getOrNull(2)?.toInt() ?: 0, args.getOrNull(3)?.toInt() ?: 1, args.getOrNull(4) == "setups")
    if (args.getOrNull(1) == "default") {
        val on = s.copy(page = Page.SETUPS, config = Setup.DEFAULT.on(cfg), original = cfg, before = cfg)
        shot(out, "default-first", 1.5f, on); shot(out, "default-on", 1.5f, on.copy(shortcutsOn = true, before = null, lastShortcut = TabletAction.RECENTS to true))
        shot(out, "shooter", 1.5f, on.copy(setup = Setup.SHOOTER))
        shot(out, "view-off", 1.5f, s.copy(layer = Layer.VIEW))
        shot(out, "tablet-off", 1.5f, s.copy(layer = Layer.BACK, selected = Ctl.L4, config = Setup.DEFAULT.on(cfg)))
        return
    }
    if (args.getOrNull(1) == "guide") {
        val g = s.copy(page = Page.SETUPS, original = cfg, guide = true)
        val on = g.copy(shortcutsOn = true, shortcutsAllowed = true)
        shot(out, "guide-1", 1.5f, g); shot(out, "guide-2", 1.5f, g.copy(triedSwitch = true)); shot(out, "guide-stopped", 1.5f, g.copy(shortcutsAllowed = true))
        shot(out, "guide-3", 1.5f, on); shot(out, "guide-4", 1.5f, on.copy(lastShortcut = TabletAction.RECENTS to true))
        return
    }
    if (args.getOrNull(1) == "view") {
        val v = s.copy(layer = Layer.VIEW, shortcutsOn = true)
        val a = v.copy(shortcuts = defaultShortcuts + (Ctl.RS to TabletAction.OPEN_APP) + (Ctl.LS to TabletAction.BRIGHTER), apps = mapOf("RS" to AppEntry("x", "Artemis")))
        shot(out, "view-all", 1.5f, a); shot(out, "view-pick", 1.5f, a.copy(selected = Ctl.RS))
        return
    }
    if (args.getOrNull(1) == "awake") {
        val a = s.copy(page = Page.SETUPS, original = cfg, shortcutsOn = true, config = Setup.DEFAULT.on(cfg))
        shot(out, "awake-page", 1.5f, a); shot(out, "awake-on", 1.5f, a.copy(awakePanel = true))
        val d = a.copy(link = Link.NONE, dropped = true, lastDrop = dropNote("8:12 PM", 10, true))
        shot(out, "awake-gone", 1.5f, d); shot(out, "awake-dropped", 1.5f, d.copy(awakePanel = true, shortcutsOn = false))
        return
    }
    if (args.getOrNull(1) == "night") {
        val a = s.copy(page = Page.SETUPS, original = cfg, shortcutsOn = true, config = Setup.DEFAULT.on(cfg))
        val n = a.copy(night = Night(on = true), dark = true, nextNight = "7:00 AM")
        shot(out, "night-off", 1.5f, a.copy(nightPanel = true)); shot(out, "night-on", 1.5f, n.copy(nightPanel = true))
        shot(out, "night-page", 1.5f, n); shot(out, "night-tune", 1.5f, n.copy(page = Page.TUNE, selected = Ctl.LS)); shot(out, "night-buttons", 1.5f, a.copy(page = Page.BUTTONS))
        return
    }
    if (args.getOrNull(1) == "update") {
        val u = s.copy(page = Page.SETUPS, original = cfg, shortcutsOn = true, config = Setup.DEFAULT.on(cfg), update = Update.Ready("0.1.20", "New: night mode turns the controller's lights off on a schedule you choose."))
        shot(out, "update-ask", 1.5f, u); shot(out, "update-later", 1.5f, u.copy(updateLater = true))
        shot(out, "update-busy", 1.5f, u.copy(update = Update.Busy("0.1.20", 42))); shot(out, "update-failed", 1.5f, u.copy(update = Update.Failed("0.1.20")))
        return
    }
    if (args.getOrNull(1) == "base") { // empty controllers to draw mock-ups on
        val off = cfg.copy(leftRing = lights.copy(effect = RingEffect.OFF), rightRing = lights.copy(effect = RingEffect.OFF))
        shot(out, "base-front", 1.5f, s.copy(page = Page.TUNE, config = off)); shot(out, "base-back", 1.5f, s.copy(page = Page.TUNE, layer = Layer.BACK, selected = Ctl.L5))
        return
    }
    if (args.getOrNull(1) == "tablet") {
        val t = s.copy(layer = Layer.BACK, selected = Ctl.L5, config = cfg.copy(back = cfg.back + (BackButton.L5 to tabletKey)))
        shot(out, "tablet-off", 1.5f, t); shot(out, "tablet-on", 1.5f, t.copy(shortcutsOn = true)); shot(out, "tablet-pick", 1.5f, s.copy(layer = Layer.BACK, selected = Ctl.L5))
        return
    }
    if (args.getOrNull(1) == "readme") { // the pictures in README.md: gradle -p preview run --args="../docs/screenshots readme"
        val on = Setup.DEFAULT.on(cfg.copy(back = emptyMap()))
        val r = s.copy(config = on, original = cfg, shortcutsOn = true, shortcutsHear = true)
        fun pic(name: String, u: UiState, live: LivePad = LivePad()) = shot(out, name, 1.5f, u, live, readme = true)
        pic("setups", r.copy(page = Page.SETUPS))
        pic("setup-shooter", r.copy(page = Page.SETUPS, setup = Setup.SHOOTER))
        pic("buttons", r, LivePad().apply { down[Ctl.A] = true; lx = 0.7f; ly = -0.6f; rt = 0.8f })
        pic("back-buttons", r.copy(layer = Layer.BACK, selected = Ctl.L4))
        pic("shortcuts", r.copy(layer = Layer.VIEW))
        pic("shortcut-actions", r.copy(layer = Layer.VIEW, selected = Ctl.LB))
        pic("stick", r.copy(page = Page.TUNE, selected = Ctl.LS), LivePad().apply { demo(Ctl.LS) })
        pic("trigger", r.copy(page = Page.TUNE, selected = Ctl.RT), LivePad().apply { demo(Ctl.RT) })
        pic("night-mode", r.copy(page = Page.SETUPS, nightPanel = true, night = Night(on = true), dark = true, nextNight = "7:00 AM"))
        pic("shortcut-guide", r.copy(page = Page.SETUPS, guide = true, shortcutsOn = false, shortcutsHear = false))
        return
    }
    val pressing = LivePad().apply { down[Ctl.A] = true; lx = 0.7f; ly = -0.6f; rt = 0.8f }
    shot(out, "1-front", 2f, s, pressing)
    shot(out, "2-back", 2f, s.copy(layer = Layer.BACK, selected = Ctl.L4, finish = Finish.BLACK))
    shot(out, "3-view-button", 2f, s.copy(layer = Layer.VIEW, shortcutsOn = true, selected = Ctl.LB, finish = Finish.BLACK))
    for (c in tunable) shot(out, "tune-${c.name.lowercase()}", 2f, s.copy(page = Page.TUNE, selected = c), LivePad().apply { demo(c) })
    for (p in Setup.entries) shot(out, "setup-${p.name.lowercase()}", 2f, s.copy(page = Page.SETUPS, setup = p, original = cfg))
    shot(out, "setup-on", 2f, s.copy(page = Page.SETUPS, config = Setup.SHOOTER.on(cfg), before = cfg, original = cfg))
    shot(out, "4-back-silver", 2.5f, s.copy(layer = Layer.BACK))
}
