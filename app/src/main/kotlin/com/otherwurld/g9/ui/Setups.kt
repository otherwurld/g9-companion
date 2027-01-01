package com.otherwurld.g9.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.otherwurld.g9.protocol.*

/** Ready-made settings for a kind of game. [lines] says what it does, in words that need no explaining. */
enum class Setup(
    val label: String, val light: Hsb, private val stick: Zone, private val trigger: Zone, private val back: List<PadKey>,
    private val lines: List<Pair<String, String>>,
) {
    /** For getting around Android. Its lines come from the tablet button's own settings. */
    DEFAULT(
        "Default", Hsb(0, 0, 100), Zone(10, 100), Zone(5, 95), listOf(PadKey.VIEW, PadKey.B, PadKey.HOME, PadKey.A), emptyList(),
    ),
    SHOOTER(
        "Shooter", Hsb(10, 100, 100), Zone(7, 95), Zone(3, 50), listOf(PadKey.L3, PadKey.R3, PadKey.B, PadKey.A),
        listOf("LT RT" to "Fire with half a pull", "Sticks" to "React to smaller moves", "L4" to "Sprint", "R4" to "Melee", "L5" to "Crouch", "R5" to "Jump"),
    ),
    RACING(
        "Racing", Hsb(150, 100, 100), Zone(4, 100), Zone(3, 100), listOf(PadKey.X, PadKey.B, PadKey.LB, PadKey.A),
        listOf("LT RT" to "Use the whole pull", "Sticks" to "Steer from the lightest touch", "L4" to "Gear down", "R4" to "Gear up", "L5" to "Clutch", "R5" to "Handbrake"),
    ),
    ADVENTURE(
        "Adventure", Hsb(96, 100, 100), Zone(10, 98), Zone(5, 90), listOf(PadKey.L3, PadKey.R3, PadKey.B, PadKey.A),
        listOf("LT RT" to "Balanced", "Sticks" to "Steady, no drifting", "L4" to "Sprint", "R4" to "Lock on", "L5" to "Dodge", "R5" to "Jump"),
    ),
    RETRO(
        "Retro", Hsb(195, 100, 100), Zone(20, 85), Zone(5, 30), listOf(PadKey.VIEW, PadKey.MENU, PadKey.LB, PadKey.RB),
        listOf("LT RT" to "Short, like buttons", "Sticks" to "Full tilt sooner", "L4" to "Select", "R4" to "Start", "L5" to "L shoulder", "R5" to "R shoulder"),
    );

    /** Vibration, the Home light, the button layout and a tablet button are yours, so they stay as they are. */
    fun on(c: G9Config): G9Config {
        val ring = Ring(light, RingEffect.SOLID, c.leftRing.speed, c.leftRing.level)
        return c.copy(
            leftStick = stick, rightStick = stick, leftTrigger = trigger, rightTrigger = trigger,
            quickLeft = false, quickRight = false, diagonalLock = false, swapStickDpad = false, leftRing = ring, rightRing = ring,
            back = BackButton.entries.associateWith { b -> if (c.backAction(b) == tabletKey) tabletKey else BackAction.Press(back[b.ordinal]) },
        )
    }

    fun lines(s: UiState): List<Pair<String, String>> {
        if (this == DEFAULT) {
            fun does(g: Gesture) = s.gestures[g]?.label ?: "Nothing"
            return listOf(
                "L5 tap" to does(Gesture.TAP), "R5" to "Select", "L5 twice" to does(Gesture.DOUBLE), "R4" to "Back",
                "L5 hold" to does(Gesture.HOLD), "L4" to "Hold for shortcuts",
            )
        }
        val tablet = s.config.tabletButtons().map { it.cap }
        return lines.map { (cap, what) -> cap to if (cap in tablet) "Your tablet button" else what }
    }

    /** Colours are left out: the controller rounds them, and a new colour doesn't make it another setup. */
    fun isOn(c: G9Config) = on(c).copy(leftRing = c.leftRing, rightRing = c.rightRing) == c
}

@Composable
fun SetupPanel(s: UiState, act: PadActions, modifier: Modifier) {
    val can = s.link == Link.READY && !s.busy
    Column(modifier, verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        T("Pick a setup", Type.title)
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Setup.entries.forEach { p -> Card(p, p == s.setup, can && p.isOn(s.config), Modifier.weight(1f)) { act.pick(p) } }
        }
        Spacer(Modifier.height(18.dp))
        AnimatedContent(s.setup, transitionSpec = { (fadeIn(tween(160, 40)) togetherWith fadeOut(tween(90))) using SizeTransform(clip = false) }) { p ->
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                p.lines(s).chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { (cap, what) ->
                            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.width(76.dp).height(30.dp).clip(RoundedCornerShape(8.dp)).background(Ink.raised), contentAlignment = Alignment.Center) { T(cap, Type.cap, lines = 1) }
                                T(what, Type.label, lines = 1)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            val on = can && s.setup.isOn(s.config)
            Press(if (on) "${s.setup.label} is on" else "Use ${s.setup.label}", if (on) Ink.raised else Ink.hot, if (on) Ink.soft else Ink.onHot, can && !on) { act.use(s.setup) }
            if (s.before != null) Press("Undo", Ink.raised, Ink.text, can) { act.undo() }
            if (s.setup == Setup.DEFAULT && !s.shortcutsOn) {
                Press("Turn on shortcuts", if (on) Ink.hot else Ink.raised, if (on) Ink.onHot else Ink.text, true) { act.turnOnShortcuts() }
                Press("It's greyed out", Ink.raised, Ink.text, true) { act.openAppInfo() }
            }
        }
        Spacer(Modifier.height(10.dp))
        T(
            if (s.setup != Setup.DEFAULT) "Names are what most of these games use. Some games differ."
            else if (s.shortcutsOn) shortcutStatus(s)
            else "L5 works once shortcuts are on. If the switch is greyed out: $GREYED_OUT", Type.body, color = Ink.faint, align = TextAlign.Center)
    }
}

@Composable
private fun Press(label: String, fill: Color, ink: Color, enabled: Boolean, go: () -> Unit) = Box(
    Modifier.height(50.dp).clip(RoundedCornerShape(16.dp)).background(if (enabled) fill else Ink.raised)
        .clickable(enabled, role = Role.Button, onClick = go).padding(horizontal = 26.dp),
    contentAlignment = Alignment.Center,
) { T(label, Type.label, color = if (enabled) ink else Ink.soft, lines = 1) }

@Composable
private fun Card(p: Setup, picked: Boolean, on: Boolean, modifier: Modifier, go: () -> Unit) {
    val tint = lightColor(p.light)
    val edge by animateColorAsState(if (picked) tint else Ink.line, tween(160))
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.height(124.dp).clip(shape)
            .background(Brush.verticalGradient(listOf(tint.copy(alpha = if (picked) 0.34f else 0.14f), tint.copy(alpha = 0.04f))))
            .border(if (picked) 2.dp else 1.dp, edge, shape).semantics { selected = picked }.clickable(role = Role.RadioButton, onClick = go),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.size(48.dp)) { icon(p, if (picked) Color.White else Ink.soft) }
        Spacer(Modifier.height(8.dp))
        T(p.label, Type.head, color = if (picked) Ink.text else Ink.soft, lines = 1)
        if (on) T("On now", Type.cap, color = Ink.soft)
    }
}

private fun DrawScope.icon(p: Setup, ink: Color) {
    val o = center; val r = size.width * 0.38f; val w = size.width * 0.065f; val line = Stroke(w, cap = StrokeCap.Round)
    fun bar(a: Offset, b: Offset) = drawLine(ink, o + a * r, o + b * r, w, StrokeCap.Round)
    when (p) {
        Setup.DEFAULT -> {
            drawRoundRect(ink, o + Offset(-r * 1.15f, -r * 0.78f), Size(r * 2.3f, r * 1.56f), CornerRadius(r * 0.26f), style = line)
            bar(Offset(-0.36f, 0.44f), Offset(0.36f, 0.44f))
        }
        Setup.SHOOTER -> {
            drawCircle(ink, r * 0.80f, o, style = line); drawCircle(ink, w * 0.8f, o)
            for (d in listOf(Offset(0f, 1f), Offset(0f, -1f), Offset(1f, 0f), Offset(-1f, 0f))) bar(d * 0.55f, d * 1.15f)
        }
        Setup.RACING -> {
            drawCircle(ink, r, o, style = Stroke(w * 1.4f)); drawCircle(ink, r * 0.26f, o)
            bar(Offset(-0.26f, 0f), Offset(-1f, -0.12f)); bar(Offset(0.26f, 0f), Offset(1f, -0.12f)); bar(Offset(0f, 0.26f), Offset(0f, 1f))
        }
        Setup.ADVENTURE -> {
            drawCircle(ink, r, o, style = line)
            drawPath(Path().apply {
                listOf(Offset(0.5f, -0.5f), Offset(0.16f, 0.16f), Offset(-0.5f, 0.5f), Offset(-0.16f, -0.16f)).forEachIndexed { i, q -> (o + q * r).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
                close()
            }, ink)
        }
        Setup.RETRO -> {
            drawRoundRect(ink, o + Offset(-r * 1.15f, -r * 0.72f), Size(r * 2.3f, r * 1.44f), CornerRadius(r * 0.34f), style = line)
            bar(Offset(-0.82f, 0f), Offset(-0.26f, 0f)); bar(Offset(-0.54f, -0.28f), Offset(-0.54f, 0.28f))
            drawCircle(ink, w * 0.95f, o + Offset(r * 0.34f, r * 0.20f)); drawCircle(ink, w * 0.95f, o + Offset(r * 0.76f, -r * 0.16f))
        }
    }
}
