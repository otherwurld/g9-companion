package com.otherwurld.g9.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.otherwurld.g9.protocol.BackAction
import com.otherwurld.g9.protocol.PadKey
import kotlinx.coroutines.flow.collectLatest

interface PadActions {
    fun select(c: Ctl?)
    fun showViewHeld(on: Boolean)
    fun setBack(c: Ctl, a: BackAction)
    fun setShortcut(c: Ctl, a: TabletAction?)
    fun turnOnShortcuts()
    fun connect()
}

@Composable
fun T(s: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = style.color, align: TextAlign = TextAlign.Start, lines: Int = Int.MAX_VALUE) =
    BasicText(s, modifier, style.copy(color = color, textAlign = align, fontFamily = LocalFont.current), maxLines = lines, overflow = TextOverflow.Ellipsis)

/** What the label beside a control says. Null means it gets no label. */
fun describe(c: Ctl, s: UiState): String? {
    if (s.viewHeld) return if (c == Ctl.VIEW) "Hold" else s.shortcuts[c]?.label
    val b = c.back
    if (b != null) return when (val a = s.config.backAction(b)) {
        BackAction.None -> "Not set"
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

    BoxWithConstraints(modifier.fillMaxSize()) {
        val d = LocalDensity.current
        val wide = maxWidth; val tall = maxHeight
        val gripW = minOf(wide * 0.205f, tall * 0.36f)
        val gripH = minOf(gripW * 2.25f, tall * 0.80f)
        val edge = wide * 0.016f
        // trigger and bumper stand 15% above the body, so centre the whole silhouette
        val top = (tall - gripH * 1.15f) / 2 + gripH * 0.15f
        val labelW = minOf(wide * 0.145f, 186.dp)
        val gutter = wide * 0.024f
        val row = 44.dp
        val grips = remember(wide, tall, d) {
            with(d) {
                val y = top.toPx(); val gw = gripW.toPx(); val gh = gripH.toPx(); val e = edge.toPx(); val full = wide.toPx()
                GripShape(true, Rect(e, y, e + gw, y + gh)) to GripShape(false, Rect(full - e - gw, y, full - e, y + gh))
            }
        }

        // Only controls with something to say get a label, as close to level with the control as fits.
        val shown = Ctl.entries.filter { describe(it, s) != null || it == s.selected }
        val placed = remember(grips, shown) {
            with(d) { spread(grips.first, shown, row.toPx(), tall.toPx()) + spread(grips.second, shown, row.toPx(), tall.toPx()) }
        }

        Box(
            Modifier.fillMaxSize()
                .pointerInput(grips) {
                    detectTapGestures { p -> (grips.first.hit(p) ?: grips.second.hit(p)).let { c -> act.select(if (c == selected) null else c) } }
                }
                .drawWithCache {
                    // Lines from each control to its label: level out of the grip, then one gentle bend.
                    val lines = placed.mapValues { (c, y) ->
                        val g = if (c.left) grips.first else grips.second
                        val dir = if (g.left) 1f else -1f
                        val inner = if (g.left) g.body.right else g.body.left
                        val end = inner + dir * (gutter.toPx() - 6.dp.toPx())
                        Path().apply {
                            val pts = g.lead(c)
                            moveTo(pts[0].x, pts[0].y)
                            pts.drop(1).forEach { lineTo(it.x, it.y) }
                            lineTo(inner + dir * 2.dp.toPx(), pts.last().y)
                            lineTo(end - dir * 6.dp.toPx(), y)
                            lineTo(end, y)
                        }
                    }
                    val st = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val hotSt = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    onDrawBehind {
                        drawGrip(grips.first, s.config, live, measurer, capFont) { glow.getValue(it).value }
                        drawGrip(grips.second, s.config, live, measurer, capFont) { glow.getValue(it).value }
                        lines.forEach { (c, p) ->
                            val k = glow.getValue(c).value
                            drawPath(p, lerp(Ink.faint.copy(alpha = 0.55f), Ink.hot, k), style = if (k > 0.5f) hotSt else st)
                        }
                    }
                },
        )

        placed.forEach { (c, y) ->
            key(c) {
                val x = if (c.left) edge + gripW + gutter else wide - edge - gripW - gutter - labelW
                Label(c, s, { glow.getValue(c).value }, act, Modifier.offset(x, with(d) { y.toDp() } - row / 2).width(labelW).height(row))
            }
        }

        val side = edge + gripW + gutter + labelW + 8.dp
        Column(
            Modifier.fillMaxHeight().padding(horizontal = side).fillMaxWidth().padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StatusLine(s, act)
            Spacer(Modifier.height(12.dp))
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                AnimatedContent(
                    s.selected to s.viewHeld,
                    transitionSpec = { fadeIn(tween(160, 40)) togetherWith fadeOut(tween(90)) },
                    contentAlignment = Alignment.Center,
                ) { (c, held) ->
                    when {
                        c == null -> Overview(s, act)
                        held -> ShortcutPanel(c, s, act)
                        c.back != null -> BackPanel(c, s, act)
                        else -> FixedPanel(c, s, act)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            LayerSwitch(s.viewHeld, act::showViewHeld)
        }
    }
}

/** Label centres for one side: each starts level with its control, then neighbours push apart to [row]. */
private fun spread(g: GripShape, shown: List<Ctl>, row: Float, tall: Float): Map<Ctl, Float> {
    val list = shown.filter { it.left == g.left }.sortedBy { g.lead(it).last().y }
    val want = list.map { g.lead(it).last().y }
    val y = want.toFloatArray()
    repeat(60) {
        for (i in 1 until y.size) {
            val short = row - (y[i] - y[i - 1])
            if (short > 0f) { y[i - 1] -= short / 2; y[i] += short / 2 }
        }
    }
    return list.indices.associate { list[it] to y[it].coerceIn(row / 2, tall - row / 2) }
}

@Composable
private fun Label(c: Ctl, s: UiState, glow: () -> Float, act: PadActions, modifier: Modifier) {
    val on = s.selected == c
    val strong = c.back != null || s.viewHeld
    val text = describe(c, s) ?: "Not set"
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
private fun LayerSwitch(held: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.clip(CircleShape).background(Ink.panel).padding(4.dp)) {
        listOf(false to "Buttons", true to "View + button").forEach { (v, label) ->
            Box(
                Modifier.height(44.dp).clip(CircleShape).background(if (v == held) Ink.text else Color.Transparent)
                    .clickable(role = Role.Tab) { set(v) }.padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) { T(label, Type.label, color = if (v == held) Ink.page else Ink.soft, lines = 1) }
        }
    }
}

@Composable
private fun StatusLine(s: UiState, act: PadActions) {
    val ok = s.link == Link.READY
    Row(
        Modifier.heightIn(min = 44.dp).clip(CircleShape)
            .then(if (ok) Modifier else Modifier.clickable(role = Role.Button) { act.connect() }).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (ok) Color(0xFF59D499) else Ink.faint))
        T(s.message ?: if (s.busy) "Saving to the controller" else if (ok) "${s.name} connected" else s.link.label, Type.body, lines = 2)
    }
}

@Composable
private fun Overview(s: UiState, act: PadActions) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (s.viewHeld) {
            T("Tablet shortcuts", Type.title, align = TextAlign.Center)
            T("Hold View and press a button to reach the parts of Android that are hard to swipe to.", Type.body, Modifier.widthIn(max = 360.dp), align = TextAlign.Center)
            if (!s.shortcutsOn) {
                Spacer(Modifier.height(4.dp))
                Big("Turn on shortcuts", true) { act.turnOnShortcuts() }
                T("Android asks once, in Accessibility. If it says the setting is restricted, open App info, tap the three dots and allow restricted settings.", Type.body, color = Ink.faint, align = TextAlign.Center)
            }
        } else {
            T("Press any button", Type.title, align = TextAlign.Center)
            T("It lights up here with what it does. Tap one to change it.", Type.body, Modifier.widthIn(max = 320.dp), align = TextAlign.Center)
        }
    }
}

@Composable
private fun Big(label: String, hot: Boolean, go: () -> Unit) = Box(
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
            Key("Home", now == BackAction.Press(PadKey.HOME), can) { act.setBack(c, BackAction.Press(PadKey.HOME)) }
            Key("Nothing", now == BackAction.None, can) { act.setBack(c, BackAction.None) }
        }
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
        PanelTitle(c, "Choose what View + ${c.cap} opens")
        Spacer(Modifier.height(4.dp))
        (TabletAction.entries.map { it to it.label } + (null to "Nothing")).chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (a, label) -> Key(label, s.shortcuts[c] == a, true) { act.setShortcut(c, a) } }
            }
        }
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
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ink.panel).clickable(role = Role.Button) { act.showViewHeld(true) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                T("View + ${c.cap}", Type.label, Modifier.weight(1f)); T(s.shortcuts[c]?.label ?: "Not set", Type.label, color = Ink.hot)
            }
        }
    }
}
