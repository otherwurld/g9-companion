import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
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
    override fun showViewHeld(on: Boolean) {}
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

fun main(args: Array<String>) {
    val out = File(args.firstOrNull() ?: "out").also { it.mkdirs() }
    val cfg = G9Config(
        back = mapOf(BackButton.L4 to BackAction.Press(PadKey.L3), BackButton.R4 to BackAction.Press(PadKey.R3), BackButton.R5 to BackAction.Press(PadKey.A)),
    )
    val s = UiState(link = Link.READY, config = cfg)
    val pressing = LivePad().apply { down[Ctl.A] = true; lx = 0.7f; ly = -0.6f; rt = 0.8f }
    shot(out, "1-buttons", 2f, s, pressing)
    shot(out, "2-back-button", 2f, s.copy(selected = Ctl.R5))
    shot(out, "3-view-held", 2f, s.copy(viewHeld = true, shortcutsOn = false))
    shot(out, "4-shortcut", 2f, s.copy(viewHeld = true, shortcutsOn = true, selected = Ctl.LB))
    shot(out, "5-small-dp", 2.5f, s.copy(selected = Ctl.L4))
}
