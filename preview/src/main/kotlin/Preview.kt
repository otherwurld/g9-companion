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
    override fun select(c: Ctl?) {}
    override fun show(l: Layer) {}
    override fun setFinish(f: Finish) {}
    override fun setBack(c: Ctl, a: BackAction) {}
    override fun setShortcut(c: Ctl, a: TabletAction?) {}
    override fun turnOnShortcuts() {}
    override fun connect() {}
}

/** 2560x1600 is the Legion Y700's screen; [density] 2 or 2.5 covers its display-size settings. */
private fun shot(out: File, name: String, density: Float, s: UiState, live: LivePad = LivePad()) {
    val scene = ImageComposeScene(2560, 1600, Density(density)) {
        CompositionLocalProvider(LocalFont provides barlow) {
            Box(Modifier.fillMaxSize().background(Ink.page)) { FixedWidth { ControllerPage(s, live, NoActions) } }
        }
    }
    var img = scene.render(0)
    for (i in 1..12) img = scene.render(i * 50_000_000L)
    File(out, "$name.png").writeBytes(img.encodeToData()!!.bytes)
    scene.close()
}

/** Every state of the controller page, for the clickable web preview. Slow, so it can be split in parts. */
private fun tour(out: File, cfg: G9Config, part: Int, parts: Int) {
    var n = 0
    var s by mutableStateOf(UiState(link = Link.READY, config = cfg))
    val live = LivePad()
    val scene = ImageComposeScene(1920, 1200, Density(1.5f)) {
        CompositionLocalProvider(LocalFont provides barlow) {
            Box(Modifier.fillMaxSize().background(Ink.page)) { FixedWidth { ControllerPage(s, live, NoActions) } }
        }
    }
    var t = 0L
    for (f in Finish.entries) for (l in Layer.entries) for (c in listOf<Ctl?>(null) + Ctl.entries.filter(l::shows)) {
        if (n++ % parts != part) continue
        s = s.copy(finish = f, layer = l, selected = c)
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        var img = scene.render(t)
        repeat(4) { t += 150_000_000L; img = scene.render(t) }
        File(out, "${f.name}-${l.name}-${c?.name ?: "none"}.webp".lowercase())
            .writeBytes(img.encodeToData(org.jetbrains.skia.EncodedImageFormat.WEBP, 82)!!.bytes)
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
    val s = UiState(link = Link.READY, config = cfg)
    if (args.getOrNull(1) == "tour") return tour(out, cfg, args.getOrNull(2)?.toInt() ?: 0, args.getOrNull(3)?.toInt() ?: 1)
    val pressing = LivePad().apply { down[Ctl.A] = true; lx = 0.7f; ly = -0.6f; rt = 0.8f }
    shot(out, "1-front", 2f, s, pressing)
    shot(out, "2-back", 2f, s.copy(layer = Layer.BACK, selected = Ctl.L4, finish = Finish.BLACK))
    shot(out, "3-view-button", 2f, s.copy(layer = Layer.VIEW, shortcutsOn = true, selected = Ctl.LB, finish = Finish.BLACK))
    shot(out, "4-back-silver", 2.5f, s.copy(layer = Layer.BACK))
}
