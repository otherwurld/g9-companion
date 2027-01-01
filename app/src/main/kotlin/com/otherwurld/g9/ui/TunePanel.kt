package com.otherwurld.g9.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import com.otherwurld.g9.protocol.G9Config
import com.otherwurld.g9.protocol.Zone
import kotlin.math.hypot
import kotlin.math.roundToInt

private fun G9Config.zone(c: Ctl) = when (c) { Ctl.LS -> leftStick; Ctl.RS -> rightStick; Ctl.LT -> leftTrigger; else -> rightTrigger }
private fun G9Config.with(c: Ctl, z: Zone) = when (c) {
    Ctl.LS -> copy(leftStick = z); Ctl.RS -> copy(rightStick = z); Ctl.LT -> copy(leftTrigger = z); else -> copy(rightTrigger = z)
}
private fun other(c: Ctl) = when (c) { Ctl.LS -> Ctl.RS; Ctl.RS -> Ctl.LS; Ctl.LT -> Ctl.RT; else -> Ctl.LT }

/** The controller stretches what lies between the two zones over the full range; this undoes it. */
private fun travel(out: Float, z: Zone) = if (out < 0.01f) 0f else (z.inner + out.coerceAtMost(1f) * (z.outer - z.inner)) / 100f

@Composable
fun TunePanel(s: UiState, live: LivePad, act: PadActions, text: TextMeasurer, font: TextStyle, modifier: Modifier) =
    Crossfade(s.selected?.takeIf { it in tunable } ?: Ctl.LS, modifier, tween(160)) { c ->
        val can = s.link == Link.READY && !s.busy
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(40.dp), verticalAlignment = Alignment.CenterVertically) {
            when (c) {
                Ctl.DPAD -> {
                    Canvas(Modifier.size(250.dp)) { dpad(live, s.config.diagonalLock) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        T(c.full, Type.title)
                        Toggle("Block diagonals", "Only up, down, left and right get through. Good for menus and 2D games.", s.config.diagonalLock, can) { on -> act.tune { it.copy(diagonalLock = on) } }
                        Toggle("Swap with left stick", "The D-pad moves like the stick, and the stick like the D-pad.", s.config.swapStickDpad, can) { on -> act.tune { it.copy(swapStickDpad = on) } }
                    }
                }
                else -> Zones(c, s, can, live, act, text, font)
            }
        }
    }

@Composable
private fun RowScope.Zones(c: Ctl, s: UiState, can: Boolean, live: LivePad, act: PadActions, text: TextMeasurer, font: TextStyle) {
    val stick = c == Ctl.LS || c == Ctl.RS
    val stored = s.config.zone(c)
    // Follows the finger; the controller is written once, when it lifts.
    var z by remember(c, stored) { mutableStateOf(stored) }
    fun save(v: Zone) { z = v; if (v != stored) act.tune { it.with(c, v) } }

    Canvas(Modifier.size(250.dp, 300.dp)) {
        val out = when (c) { Ctl.LS -> hypot(live.lx, live.ly); Ctl.RS -> hypot(live.rx, live.ry); Ctl.LT -> live.lt; else -> live.rt }.coerceIn(0f, 1f)
        if (stick) stickDial(z, if (c == Ctl.LS) Offset(live.lx, live.ly) else Offset(live.rx, live.ry), out) else triggerDial(z, out, c.left)
        val t = text.measure("Game sees ${(out * 100).roundToInt()}%", font.copy(fontSize = Type.label.fontSize, color = Ink.soft))
        drawText(t, topLeft = Offset((size.width - t.size.width) / 2, size.height - t.size.height))
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        T(c.full, Type.title)
        Slider(
            if (stick) "Dead zone" else "Starts at", if (stick) "Ignores movement smaller than this" else "Ignores a pull lighter than this",
            z.inner, 0..z.outer - 1, can, { z = z.copy(inner = it) }) { save(z) }
        Slider(
            if (stick) "Full tilt at" else "Fully pressed at", if (stick) "Counts as all the way from here" else "Counts as all the way down from here",
            z.outer, z.inner + 1..100, can, { z = z.copy(outer = it) }) { save(z) }
        if (!stick) {
            val on = if (c == Ctl.LT) s.config.quickLeft else s.config.quickRight
            Toggle("Quick trigger", "Presses like a button. Set the switch behind the trigger to long travel.", on, can) { v ->
                act.tune { if (c == Ctl.LT) it.copy(quickLeft = v) else it.copy(quickRight = v) }
            }
        }
        Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val factory = G9Config().zone(c); val o = other(c)
            Chip("Copy to ${o.full.lowercase()}", can && s.config.zone(o) != z) { act.tune { it.with(o, it.zone(c)) } }
            Chip("Reset", can && z != factory) { save(factory) }
        }
    }
}

private fun DrawScope.stickDial(z: Zone, push: Offset, out: Float) {
    val r = size.width / 2 - 2.dp.toPx(); val o = Offset(size.width / 2, size.width / 2)
    val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))
    drawCircle(Ink.panel, r, o)
    drawCircle(Ink.hot.copy(alpha = 0.10f), r * z.outer / 100f, o)
    drawLine(Ink.line, o - Offset(r, 0f), o + Offset(r, 0f), 1.dp.toPx()); drawLine(Ink.line, o - Offset(0f, r), o + Offset(0f, r), 1.dp.toPx())
    drawCircle(Ink.line, r, o, style = Stroke(2.dp.toPx()))
    if (z.outer < 100) drawCircle(Ink.hot.copy(alpha = 0.8f), r * z.outer / 100f, o, style = Stroke(2.dp.toPx(), pathEffect = dash))
    drawCircle(Ink.raised, r * z.inner / 100f, o)
    drawCircle(Ink.soft, r * z.inner / 100f, o, style = Stroke(2.dp.toPx()))
    val len = push.getDistance()
    val at = if (len < 0.01f) o else o + push / len * (r * travel(out, z))
    if (out >= 0.01f) drawLine(Ink.hot, o, at, 3.dp.toPx())
    drawCircle(Ink.page, 12.dp.toPx(), at); drawCircle(if (out >= 0.01f) Ink.hot else Ink.text, 9.dp.toPx(), at)
}

/** The trigger from the side: it fills from the top as it is pulled down. */
private fun DrawScope.triggerDial(z: Zone, out: Float, left: Boolean) {
    val w = 120.dp.toPx(); val h = 252.dp.toPx(); val x = (size.width - w) / 2; val big = CornerRadius(w * 0.5f); val small = CornerRadius(w * 0.16f)
    val body = Path().apply { addRoundRect(RoundRect(Rect(x, 0f, x + w, h), if (left) big else small, if (left) small else big, small, small)) }
    fun y(share: Float) = h * share
    val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))
    drawPath(body, Ink.panel)
    clipPath(body) {
        drawRect(Ink.hot.copy(alpha = 0.10f), Offset(x, y(z.inner / 100f)), Size(w, y((z.outer - z.inner) / 100f)))
        drawRect(Ink.hot, Offset(x, 0f), Size(w, y(travel(out, z))))
        if (out < 0.01f) drawRect(Ink.raised, Offset(x, 0f), Size(w, y(z.inner / 100f)))
        drawLine(Ink.soft, Offset(x, y(z.inner / 100f)), Offset(x + w, y(z.inner / 100f)), 2.dp.toPx())
        drawLine(if (out >= 0.99f) Ink.onHot else Ink.hot, Offset(x, y(z.outer / 100f)), Offset(x + w, y(z.outer / 100f)), 2.dp.toPx(), pathEffect = dash)
    }
    drawPath(body, Ink.line, style = Stroke(2.dp.toPx()))
}

private fun DrawScope.dpad(live: LivePad, straight: Boolean) {
    val o = center; val r = size.width / 2 - 2.dp.toPx(); val arm = r * 0.72f; val half = arm * 0.36f; val cr = CornerRadius(half * 0.35f)
    drawCircle(Ink.panel, r, o); drawCircle(Ink.line, r, o, style = Stroke(2.dp.toPx()))
    for (i in listOf(Rect(o.x - arm, o.y - half, o.x + arm, o.y + half), Rect(o.x - half, o.y - arm, o.x + half, o.y + arm))) drawRoundRect(Color(0xFF2B323A), i.topLeft, i.size, cr)
    fun on(v: Float) = if (v > 0.5f) 1 else if (v < -0.5f) -1 else 0
    val x = on(live.dx); val y = on(live.dy)
    for (i in -1..1) for (j in -1..1) {
        if (i == 0 && j == 0) continue
        val slant = i != 0 && j != 0
        if (slant && straight) continue
        drawCircle(if (i == x && j == y) Ink.hot else Ink.faint, if (i == x && j == y) 11.dp.toPx() else if (slant) 4.dp.toPx() else 6.dp.toPx(), o + Offset(i.toFloat(), j.toFloat()) * (arm * if (slant) 0.66f else 0.72f))
    }
}

@Composable
private fun Slider(name: String, hint: String, value: Int, range: IntRange, enabled: Boolean, move: (Int) -> Unit, done: () -> Unit) {
    val limits by rememberUpdatedState(range); val onMove by rememberUpdatedState(move); val onDone by rememberUpdatedState(done)
    Column(Modifier.alpha(if (enabled) 1f else 0.5f)) {
        Row(verticalAlignment = Alignment.Bottom) { T(name, Type.head, Modifier.weight(1f)); T("$value%", Type.head, color = Ink.hot) }
        T(hint, Type.body, lines = 1)
        Canvas(
            Modifier.fillMaxWidth().height(44.dp)
                .semantics {
                    contentDescription = name
                    progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), 0f..100f, 99)
                    if (enabled) setProgress { onMove(it.roundToInt().coerceIn(limits)); onDone(); true } else disabled()
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    val pad = 14.dp.toPx()
                    fun at(x: Float) = onMove(((x - pad) / (size.width - 2 * pad) * 100).roundToInt().coerceIn(limits))
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume(); at(down.position.x)
                        horizontalDrag(down.id) { it.consume(); at(it.position.x) }
                        onDone()
                    }
                },
        ) {
            val pad = 14.dp.toPx(); val y = size.height / 2; val th = 8.dp.toPx(); val x = pad + (size.width - 2 * pad) * value / 100f
            drawRoundRect(Ink.line, Offset(pad - th / 2, y - th / 2), Size(size.width - 2 * pad + th, th), CornerRadius(th))
            drawRoundRect(Ink.hot, Offset(pad - th / 2, y - th / 2), Size(x - pad + th, th), CornerRadius(th))
            drawCircle(Ink.page, 15.dp.toPx(), Offset(x, y)); drawCircle(Ink.text, 12.dp.toPx(), Offset(x, y))
        }
    }
}

@Composable
private fun Toggle(name: String, hint: String, on: Boolean, enabled: Boolean, set: (Boolean) -> Unit) {
    val k by animateFloatAsState(if (on) 1f else 0f, tween(140))
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).toggleable(on, enabled, Role.Switch, set).alpha(if (enabled) 1f else 0.5f),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) { T(name, Type.head); T(hint, Type.body) }
        Canvas(Modifier.size(52.dp, 32.dp)) {
            drawRoundRect(lerp(Ink.line, Ink.hot, k), cornerRadius = CornerRadius(size.height))
            drawCircle(lerp(Ink.soft, Ink.onHot, k), 12.dp.toPx(), Offset(size.height / 2 + (size.width - size.height) * k, size.height / 2))
        }
    }
}

@Composable
private fun Chip(label: String, enabled: Boolean, go: () -> Unit) = Box(
    Modifier.height(48.dp).clip(RoundedCornerShape(12.dp)).background(Ink.raised).clickable(enabled, role = Role.Button, onClick = go).padding(horizontal = 18.dp),
    contentAlignment = Alignment.Center,
) { T(label, Type.label, color = if (enabled) Ink.text else Ink.faint, lines = 1) }
