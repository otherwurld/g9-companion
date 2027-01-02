package com.otherwurld.g9.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.otherwurld.g9.protocol.BackAction
import com.otherwurld.g9.protocol.G9Config
import com.otherwurld.g9.protocol.PadKey
import com.otherwurld.g9.protocol.lights
import com.otherwurld.g9.protocol.withLights
import kotlinx.coroutines.flow.collectLatest

interface PadActions {
    fun open(p: Page)
    fun pick(p: Setup)
    fun use(p: Setup)
    fun undo()
    fun restore()
    /** Changes settings on the controller. */
    fun tune(edit: (G9Config) -> G9Config)
    fun select(c: Ctl?)
    fun show(l: Layer)
    fun setFinish(f: Finish)
    fun setBack(c: Ctl, a: BackAction)
    /** [app] is what [TabletAction.OPEN_APP] opens. */
    fun setShortcut(c: Ctl, a: TabletAction?, app: AppEntry? = null)
    fun setGesture(g: Gesture, a: TabletAction?, app: AppEntry? = null)
    fun listApps()
    /** Shows or hides the steps for turning shortcuts on. */
    fun guide(show: Boolean)
    fun openAccessibility()
    /** Shows or hides the panel about the controller falling asleep. */
    fun awake(show: Boolean)
    fun setKeepAwake(on: Boolean)
    /** Turns the controller's lights off or back on, until the schedule next changes them. */
    fun setDark(dark: Boolean)
    fun setNight(edit: (Night) -> Night)
    /** Shows or hides the panel with the night schedule. */
    fun nightPanel(show: Boolean)
    /** Where Android hides the switch that lets an app from outside the Play Store use Accessibility. */
    fun openAppInfo()
    fun connect()
    /** Downloads and installs the newer version of the app. */
    fun update()
    /** Closes the question about a newer version until the app is opened again. */
    fun updateLater()
}

@Composable
fun T(s: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = style.color, align: TextAlign = TextAlign.Start, lines: Int = Int.MAX_VALUE) =
    BasicText(s, modifier, style.copy(color = color, textAlign = align, fontFamily = LocalFont.current), maxLines = lines, overflow = TextOverflow.Ellipsis)

/** What the label beside a control says. Null means it gets no label. */
fun describe(c: Ctl, s: UiState): String? {
    if (s.layer == Layer.VIEW) return if (c == Ctl.VIEW) "Hold" else s.does(c)
    val b = c.back
    if (b != null) return when (val a = s.config.backAction(b)) {
        BackAction.None -> "Not set"
        tabletKey -> "Tablet button"
        is BackAction.Press -> a.key.label
        is BackAction.Run -> "Macro, ${a.macro.steps.size} steps"
        is BackAction.Unknown -> "Macro"
    }
    val swap = s.config.swapFaceButtons
    return when (c) {
        Ctl.LT -> if (s.config.quickLeft) "Quick trigger" else "Trigger"
        Ctl.RT -> if (s.config.quickRight) "Quick trigger" else "Trigger"
        Ctl.LB, Ctl.RB -> "Bumper"
        Ctl.VIEW -> "Select"
        Ctl.MENU -> "Start"
        Ctl.LS -> if (s.config.swapStickDpad) "Acts as D-pad" else "Click for L3"
        Ctl.DPAD -> if (s.config.swapStickDpad) "Acts as left stick" else if (s.config.diagonalLock) "4 directions" else "8 directions"
        Ctl.RS -> "Click for R3"
        Ctl.M -> "Built-in shortcuts"
        Ctl.HOME -> "Hold to press"
        Ctl.A -> if (swap) "Sends B" else null
        Ctl.B -> if (swap) "Sends A" else null
        Ctl.X -> if (swap) "Sends Y" else null
        Ctl.Y -> if (swap) "Sends X" else null
        else -> null
    }
}

/**
 * Lays [content] out as if the screen were 1280 dp wide, whatever display size Android is set to.
 * The page is a picture of a real object, so its parts have to keep their proportions.
 */
@Composable
fun FixedWidth(content: @Composable () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val d = LocalDensity.current
    val k = (maxWidth / 1280.dp).coerceIn(0.6f, 1.6f)
    CompositionLocalProvider(LocalDensity provides Density(d.density * k, d.fontScale.coerceAtMost(1.15f)), content = content)
}

@OptIn(ExperimentalTextApi::class)
@Composable
fun ControllerPage(s: UiState, live: LivePad, act: PadActions, modifier: Modifier = Modifier) {
    // One animated value per control, driven by presses and selection and read only while drawing.
    val glow = remember { Ctl.entries.associateWith { Animatable(0f) } }
    val selected by rememberUpdatedState(s.selected)
    Ctl.entries.forEach { c ->
        LaunchedEffect(c) {
            snapshotFlow { live.down[c] == true || selected == c }.collectLatest { on ->
                if (on) glow.getValue(c).animateTo(1f, spring(stiffness = Spring.StiffnessHigh)) else glow.getValue(c).animateTo(0f, tween(180))
            }
        }
    }
    val measurer = rememberTextMeasurer(64)
    val capFont = Type.cap.copy(fontFamily = LocalFont.current)

    Box(modifier.fillMaxSize()) {
        Crossfade(s.layer == Layer.BACK, animationSpec = tween(220)) { back -> Side(back, s, live, act, glow, measurer, capFont) }
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp)) {
            StatusLine(s, act, Modifier.align(Alignment.CenterStart).widthIn(max = 380.dp))
            PageTabs(s.page, act::open, Modifier.align(Alignment.Center))
            UpdatePill(s.update, Modifier.align(Alignment.CenterEnd), act::update)
        }
        Box(Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = 20.dp)) {
            Crossfade(s.page, Modifier.align(Alignment.Center), tween(180)) { page ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (page == Page.SETUPS) {
                        val can = s.link == Link.READY && !s.busy && s.original != null && s.original != s.config
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.height(52.dp).clip(CircleShape).background(Ink.panel).clickable(can, role = Role.Button) { act.restore() }.padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                                T("Put back my original settings", Type.label, color = if (can) Ink.text else Ink.faint, lines = 1)
                            }
                            Box(Modifier.height(52.dp).clip(CircleShape).background(Ink.panel).clickable(role = Role.Button) { act.awake(true) }.padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                                T(if (s.keepAwake) "Keep awake: on" else "Keep awake: off", Type.label, lines = 1)
                            }
                            Box(Modifier.height(52.dp).clip(CircleShape).background(Ink.panel).clickable(role = Role.Button) { act.nightPanel(true) }.padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                                T(if (s.night.on) "Night mode: on" else "Night mode: off", Type.label, lines = 1)
                            }
                        }
                    } else if (page == Page.TUNE) Switch(tunable, s.selected, { if (it == Ctl.DPAD) it.cap else it.full }, act::select)
                    else Switch(Layer.entries, s.layer, { it.label }, act::show)
                }
            }
            LightsButton(s, act, Modifier.align(Alignment.CenterStart))
            FinishSwitch(s.finish, act::setFinish, Modifier.align(Alignment.CenterEnd))
        }
        if (s.asksUpdate) UpdatePanel(s, act) else if (s.guide) ShortcutGuide(s, act) else if (s.awakePanel) AwakePanel(s, act) else if (s.nightPanel) NightPanel(s, act)
    }
}

/** One side of the controller with its labels, and the panel for the selected control in the middle. */
@OptIn(ExperimentalTextApi::class)
@Composable
private fun Side(
    back: Boolean, s: UiState, live: LivePad, act: PadActions,
    glow: Map<Ctl, Animatable<Float, AnimationVector1D>>, measurer: TextMeasurer, capFont: TextStyle,
) {
    val selected by rememberUpdatedState(s.selected)
    val page by rememberUpdatedState(s.page)
    // While this side fades out it keeps its own labels.
    val layer = if (back) Layer.BACK else if (s.layer == Layer.BACK) Layer.FRONT else s.layer
    // Looking at a setup already shows its lights.
    val cfg = (if (s.page == Page.SETUPS) s.setup.on(s.config) else s.config).let { if (s.dark) it.withLights(it.lights.off(s.night.home)) else it }
    val skin = remember(s.finish) { skinOf(s.finish) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val d = LocalDensity.current
        val wide = maxWidth; val tall = maxHeight
        val gripW = minOf(wide * 0.222f, tall * 0.70f / GRIP_RATIO)
        val gripH = gripW * GRIP_RATIO
        val edge = wide * 0.008f
        // the shoulder buttons stand above the body, so centre the whole silhouette
        val top = (tall - gripH * (1f + SHOULDER)) / 2 + gripH * SHOULDER
        val labelW = minOf(wide * 0.138f, 180.dp)
        val gutter = 28.dp
        val row = 40.dp
        val grips = remember(wide, tall, d, back) {
            with(d) {
                val y = top.toPx(); val gw = gripW.toPx(); val gh = gripH.toPx(); val e = edge.toPx(); val full = wide.toPx()
                GripShape(true, Rect(e, y, e + gw, y + gh), back) to GripShape(false, Rect(full - e - gw, y, full - e, y + gh), back)
            }
        }
        val screen = Rect(grips.first.inner, grips.first.at(0f, 0.045f).y, grips.second.inner, grips.first.at(0f, 0.905f).y)

        // Only controls with something to say get a label, as close to level with the control as fits.
        val shown = Ctl.entries.filter { layer.shows(it) && (describe(it, s) != null || it == s.selected) }
        val placed = remember(grips, shown) {
            with(d) { spread(grips.first, shown, row.toPx(), screen) + spread(grips.second, shown, row.toPx(), screen) }
        }

        Box(
            Modifier.fillMaxSize()
                .pointerInput(grips) {
                    detectTapGestures { p -> (grips.first.hit(p) ?: grips.second.hit(p)).let { c -> act.select(if (c == selected && page == Page.BUTTONS) null else c) } }
                }
                .drawWithCache {
                    // Lines from each control to its label: level out of the grip, then one gentle bend.
                    // Two parts, because one crosses silver and the other the dark screen.
                    val lines = placed.map { (c, y) ->
                        val g = if (c.left) grips.first else grips.second
                        val pts = g.lead(c)
                        val edgeX = if (back) g.seam else g.inner // where the grip ends and the dark begins
                        val end = g.inner + g.dir * (gutter.toPx() - 6.dp.toPx())
                        val onGrip = Path().apply {
                            moveTo(pts[0].x, pts[0].y)
                            pts.drop(1).forEach { lineTo(it.x, it.y) }
                            lineTo(edgeX, pts.last().y)
                        }
                        val onScreen = Path().apply {
                            moveTo(edgeX, pts.last().y)
                            lineTo(g.inner, pts.last().y)
                            lineTo(end - g.dir * 6.dp.toPx(), y)
                            lineTo(end, y)
                        }
                        Triple(c, onGrip, onScreen)
                    }
                    val st = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val hotSt = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    onDrawBehind {
                        val lit = { c: Ctl -> glow.getValue(c).value }
                        if (back) drawBack(grips.first, grips.second, live, skin, measurer, capFont, lit) else {
                            drawShoulders(grips.first, live, measurer, capFont, lit)
                            drawShoulders(grips.second, live, measurer, capFont, lit)
                            drawFrame(grips.first, grips.second, screen, skin)
                        }
                        if (s.page == Page.BUTTONS) lines.forEach { (c, a, b) ->
                            val k = lit(c); val style = if (k > 0.5f) hotSt else st
                            val onDark = (c in shoulders && !back) || s.finish == Finish.BLACK
                            val hot = if (onDark || s.finish == Finish.DARK_SILVER) Ink.hot else Color(0xFFD9480F)
                            drawPath(a, lerp(if (onDark) Ink.soft.copy(alpha = 0.6f) else skin.line.copy(alpha = 0.65f), hot, k), style = style)
                            drawPath(b, lerp(Ink.faint.copy(alpha = 0.7f), Ink.hot, k), style = style)
                        }
                        if (!back) {
                            drawControls(grips.first, skin, cfg, live, measurer, capFont, lit)
                            drawControls(grips.second, skin, cfg, live, measurer, capFont, lit)
                        }
                    }
                },
        )

        Crossfade(s.page, animationSpec = tween(180)) { on ->
        val inside = Modifier.offset(y = with(d) { screen.top.toDp() }).padding(horizontal = edge + gripW + 32.dp).fillMaxWidth().height(with(d) { screen.height.toDp() })
        if (on == Page.TUNE) TunePanel(s, live, act, measurer, capFont, inside)
        else if (on == Page.SETUPS) SetupPanel(s, act, inside)
        else Box(Modifier.fillMaxSize()) {
        placed.forEach { (c, y) ->
            key(c) {
                val x = if (c.left) edge + gripW + gutter else wide - edge - gripW - gutter - labelW
                Label(c, s, { glow.getValue(c).value }, act, Modifier.offset(x, with(d) { y.toDp() } - row / 2).width(labelW).height(row))
            }
        }

        val side = edge + gripW + gutter + labelW + 8.dp
        Box(
            Modifier.padding(horizontal = side).offset(y = with(d) { screen.top.toDp() }).fillMaxWidth()
                .height(with(d) { screen.height.toDp() }).padding(vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                s.selected?.takeIf { layer.shows(it) } to layer,
                transitionSpec = { (fadeIn(tween(160, 40)) togetherWith fadeOut(tween(90))) using SizeTransform(clip = false) },
                contentAlignment = Alignment.Center,
            ) { (c, on) ->
                when {
                    c == null -> Overview(on, s, act)
                    on == Layer.VIEW -> ShortcutPanel(c, s, act)
                    c.back != null -> if (s.config.backAction(c.back) == tabletKey) TabletPanel(c, s, act) else BackPanel(c, s, act)
                    else -> FixedPanel(c, s, act)
                }
            }
        }
        }
        }
    }
}

/**
 * Label centres for one side: each starts level with its control, then neighbours push apart to
 * [row]. Shoulder labels stay above the frame and all others inside the tablet's [screen].
 */
private fun spread(g: GripShape, shown: List<Ctl>, row: Float, screen: Rect): Map<Ctl, Float> {
    val (up, rest) = shown.filter { it.left == g.left }.sortedBy { g.lead(it).last().y }.partition { it in shoulders }
    fun place(list: List<Ctl>, from: Float, to: Float): Map<Ctl, Float> {
        val y = list.map { g.lead(it).last().y }.toFloatArray()
        repeat(80) {
            for (i in 1 until y.size) {
                val short = row - (y[i] - y[i - 1])
                if (short > 0f) { y[i - 1] -= short / 2; y[i] += short / 2 }
            }
            for (i in y.indices) y[i] = y[i].coerceIn(from + row * (i + 0.5f), to - row * (y.size - i - 0.5f))
        }
        return list.indices.associate { list[it] to y[it] }
    }
    return if (g.back) place(up + rest, screen.top - row * 0.4f, screen.bottom) else place(up, 0f, g.body.top) + place(rest, screen.top, screen.bottom)
}

@Composable
private fun Label(c: Ctl, s: UiState, glow: () -> Float, act: PadActions, modifier: Modifier) {
    val on = s.selected == c
    val strong = c.back != null || s.layer == Layer.VIEW
    val text = describe(c, s) ?: if (s.layer == Layer.VIEW) "Not set" else "Sends ${c.cap}"
    val cap = @Composable {
        Box(
            Modifier.height(28.dp).widthIn(min = 36.dp).clip(RoundedCornerShape(8.dp))
                .drawBehind { drawRect(lerp(Ink.raised, Ink.hot, glow())) }.padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) { T(c.cap, Type.cap, color = if (on) Ink.onHot else Ink.text, lines = 1) }
    }
    val words = @Composable { m: Modifier ->
        T(text, Type.label, m, if (on) Ink.hot else if (strong && text != "Not set") Ink.text else Ink.soft, if (c.left) TextAlign.Start else TextAlign.End, 1)
    }
    Row(
        modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { act.select(if (on) null else c) },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (c.left) { cap(); words(Modifier.weight(1f)) } else { words(Modifier.weight(1f)); cap() }
    }
}

@Composable
private fun PageTabs(now: Page, set: (Page) -> Unit, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Page.entries.forEach { p ->
            Column(
                Modifier.height(48.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Tab) { set(p) }.padding(horizontal = 16.dp).width(IntrinsicSize.Max),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                T(p.label, Type.head, color = if (p == now) Ink.text else Ink.faint, lines = 1)
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(if (p == now) Ink.hot else Color.Transparent))
            }
        }
    }
}

@Composable
private fun <V> Switch(all: List<V>, now: V?, name: (V) -> String, set: (V) -> Unit) {
    Row(Modifier.clip(CircleShape).background(Ink.panel).padding(4.dp)) {
        all.forEach { v ->
            Box(
                Modifier.height(44.dp).clip(CircleShape).background(if (v == now) Ink.text else Color.Transparent)
                    .clickable(role = Role.Tab) { set(v) }.padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) { T(name(v), Type.label, color = if (v == now) Ink.page else Ink.soft, lines = 1) }
        }
    }
}

/** Matches the drawing to the controller in your hands. */
@Composable
private fun FinishSwitch(now: Finish, set: (Finish) -> Unit, modifier: Modifier) {
    Row(modifier) {
        Finish.entries.forEach { f ->
            Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = f.label, role = Role.RadioButton) { set(f) }, contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(26.dp).border(2.dp, if (f == now) Ink.hot else Ink.line, CircleShape).padding(5.dp)
                        .clip(CircleShape).background(when (f) { Finish.DARK_SILVER -> Color(0xFF858992); Finish.SILVER -> Color(0xFFD0D2D7); Finish.BLACK -> Color(0xFF3A3E45) }),
                )
            }
        }
    }
}

@Composable
private fun StatusLine(s: UiState, act: PadActions, modifier: Modifier) {
    val ok = s.link == Link.READY
    Row(
        modifier.heightIn(min = 44.dp).clip(CircleShape)
            .then(if (ok) Modifier else Modifier.clickable(role = Role.Button) { act.connect() }).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (ok) Color(0xFF59D499) else Ink.faint))
        T(s.message ?: if (s.busy) "Saving to the controller" else if (ok) "${s.name} connected" else s.link.label, Type.body, lines = 2)
    }
}

@Composable
private fun Overview(layer: Layer, s: UiState, act: PadActions) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (layer == Layer.BACK) {
            T("Back buttons", Type.title, align = TextAlign.Center)
            T("Tap one to choose what it presses. This is the back seen through the controller, so left is still your left hand.", Type.body, Modifier.widthIn(max = 320.dp), align = TextAlign.Center)
        } else if (layer == Layer.VIEW) {
            T("Tablet shortcuts", Type.title, align = TextAlign.Center)
            T("Hold View and press a button to reach the parts of Android that are hard to swipe to.", Type.body, Modifier.widthIn(max = 360.dp), align = TextAlign.Center)
            if (!s.shortcutsOn) {
                Spacer(Modifier.height(4.dp))
                TurnOn(act)
            }
            T(shortcutStatus(s), Type.body, Modifier.widthIn(max = 400.dp), color = Ink.faint, align = TextAlign.Center)
        } else {
            T("Press any button", Type.title, align = TextAlign.Center)
            T("It lights up here with what it does. Tap one to change it.", Type.body, Modifier.widthIn(max = 320.dp), align = TextAlign.Center)
        }
    }
}

@Composable
private fun TurnOn(act: PadActions) = Big("Turn on shortcuts", true) { act.guide(true) }

@Composable
internal fun Big(label: String, hot: Boolean, go: () -> Unit) = Box(
    Modifier.heightIn(min = 52.dp).clip(RoundedCornerShape(16.dp)).background(if (hot) Ink.hot else Ink.raised)
        .clickable(role = Role.Button, onClick = go).padding(horizontal = 24.dp),
    contentAlignment = Alignment.Center,
) { T(label, Type.label, color = if (hot) Ink.onHot else Ink.text) }

@Composable
private fun PanelTitle(c: Ctl, sub: String) {
    T(if (c.back != null) c.cap else c.full, Type.title, align = TextAlign.Center)
    T(sub, Type.body, align = TextAlign.Center)
}

@Composable
private fun RowScope.Key(label: String, on: Boolean, enabled: Boolean, go: () -> Unit) = Box(
    Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp)).background(if (on) Ink.hot else Ink.raised)
        .clickable(enabled, role = Role.Button, onClick = go),
    contentAlignment = Alignment.Center,
) { T(label, Type.label, color = if (on) Ink.onHot else if (enabled) Ink.text else Ink.faint, align = TextAlign.Center, lines = 1) }

private val keyRows = listOf(
    listOf(PadKey.A to "A", PadKey.B to "B", PadKey.X to "X", PadKey.Y to "Y"),
    listOf(PadKey.LB to "LB", PadKey.RB to "RB", PadKey.LT to "LT", PadKey.RT to "RT"),
    listOf(PadKey.L3 to "L3", PadKey.R3 to "R3", PadKey.VIEW to "View", PadKey.MENU to "Menu"),
    listOf(PadKey.LEFT to "Left", PadKey.UP to "Up", PadKey.DOWN to "Down", PadKey.RIGHT to "Right"),
)

@Composable
private fun BackPanel(c: Ctl, s: UiState, act: PadActions) {
    val now = s.config.backAction(c.back!!)
    val can = s.link == Link.READY && !s.busy
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PanelTitle(c, "${c.full}. Choose what it presses.")
        Spacer(Modifier.height(4.dp))
        keyRows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (k, label) -> Key(label, now == BackAction.Press(k), can) { act.setBack(c, BackAction.Press(k)) } }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Key("Tablet button", false, can) { act.setBack(c, tabletKey) }
            Key("Nothing", now == BackAction.None, can) { act.setBack(c, BackAction.None) }
        }
    }
}

/** A back button that works the tablet instead of the game. */
@Composable
private fun TabletPanel(c: Ctl, s: UiState, act: PadActions) {
    var editing by remember(c) { mutableStateOf<Gesture?>(null) }
    val can = s.link == Link.READY && !s.busy
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val g = editing
        if (g != null) {
            T("${g.label} ${c.cap}", Type.title, align = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            ActionPicker(s.gestures[g], s.apps[g.name], s, act) { a, app -> act.setGesture(g, a, app); editing = null }
            return@Column
        }
        PanelTitle(c, if (s.shortcutsOn) "Your tablet button. Games never see it." else "Turn on shortcuts in Accessibility to use it as your tablet button.")
        Spacer(Modifier.height(4.dp))
        Gesture.entries.forEach { e ->
            Row(
                Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(14.dp)).background(Ink.raised).clickable(role = Role.Button) { editing = e }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) { T(e.label, Type.label, Modifier.weight(1f)); T(s.does(e) ?: "Nothing", Type.label, color = Ink.hot, lines = 1) }
        }
        Spacer(Modifier.height(4.dp))
        if (!s.shortcutsOn) {
            TurnOn(act)
        } else T(shortcutStatus(s), Type.body, color = Ink.soft, align = TextAlign.Center)
        Row(Modifier.fillMaxWidth()) { Key("Use as a normal button", false, can) { act.setBack(c, BackAction.None) } }
    }
}

@Composable
private fun ShortcutPanel(c: Ctl, s: UiState, act: PadActions) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!c.canBeShortcut) {
            PanelTitle(c, if (c == Ctl.VIEW) "Hold View, then press another button." else "This one can't be used with View. Pick a bumper, a stick click, or A, B, X or Y.")
            return@Column
        }
        PanelTitle(c, "Choose what View + ${c.cap} does")
        Spacer(Modifier.height(4.dp))
        key(c) { ActionPicker(s.shortcuts[c], s.apps[c.name], s, act) { a, app -> act.setShortcut(c, a, app) } }
    }
}

@Composable
private fun FixedPanel(c: Ctl, s: UiState, act: PadActions) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (c == Ctl.M) {
            PanelTitle(c, "Hold M with another control")
            Spacer(Modifier.height(4.dp))
            listOf(
                "L4, L5, R4 or R5" to "Assign that back button", "LT or RT, 2 seconds" to "Quick trigger on or off",
                "A, B, X or Y, 2 seconds" to "Swap A/B and X/Y", "Left stick ←→" to "Light effect", "Left stick ↑↓" to "Light brightness",
                "View or Menu" to "Vibration down or up", "Any button" to "Turbo",
            ).forEach { (k, v) ->
                Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    T(k, Type.label, Modifier.weight(1f)); T(v, Type.body, Modifier.weight(1f), align = TextAlign.End)
                }
            }
            return@Column
        }
        PanelTitle(c, if (c == Ctl.HOME) "Hold it for about two seconds to press it" else "Games get this button as it is")
        if (c.canBeShortcut) {
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ink.panel).clickable(role = Role.Button) { act.show(Layer.VIEW) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                T("View + ${c.cap}", Type.label, Modifier.weight(1f)); T(s.shortcuts[c]?.label ?: "Not set", Type.label, color = Ink.hot)
            }
        }
    }
}

/** Everything a shortcut can do. "Open an app" then shows the apps on the tablet. */
@Composable
private fun ActionPicker(now: TabletAction?, app: AppEntry?, s: UiState, act: PadActions, pick: (TabletAction?, AppEntry?) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    if (!choosing) {
        (TabletAction.entries.map { it to if (it == TabletAction.OPEN_APP && now == it && app != null) app.label else it.label } + (null to "Nothing")).chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (a, label) -> Key(label, now == a, true) { if (a == TabletAction.OPEN_APP) { act.listApps(); choosing = true } else pick(a, null) } }
            }
        }
        return
    }
    if (s.installed.isEmpty()) T("Finding your apps", Type.body)
    s.installed.forEach { a ->
        val on = now == TabletAction.OPEN_APP && app?.id == a.id
        Row(
            Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(14.dp)).background(if (on) Ink.hot else Ink.raised)
                .clickable(role = Role.Button) { choosing = false; pick(TabletAction.OPEN_APP, a) }.padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            if (a.icon != null) Image(a.icon, null, Modifier.size(36.dp))
            T(a.label, Type.label, Modifier.weight(1f), color = if (on) Ink.onHot else Ink.text, lines = 1)
        }
    }
    Row(Modifier.fillMaxWidth()) { Key("Back", false, true) { choosing = false } }
}
