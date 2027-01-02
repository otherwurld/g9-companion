package com.otherwurld.g9.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * When the controller's lights are off. [from] and [to] are minutes after midnight.
 * [hand] is a choice made by tapping; it wins until [handUntil], when the schedule next changes something.
 */
data class Night(
    val on: Boolean = false, val from: Int = 22 * 60, val to: Int = 7 * 60,
    /** The Home light goes dark too. It can't go fully off, only as dim as the controller allows. */
    val home: Boolean = true,
    val hand: Boolean? = null, val handUntil: Long = Long.MAX_VALUE,
) {
    private fun planned(now: ZonedDateTime): Boolean {
        val m = now.hour * 60 + now.minute
        return on && if (from <= to) m in from until to else m >= from || m < to
    }

    fun dark(now: ZonedDateTime) = if (hand != null && now.toInstant().toEpochMilli() < handUntil) hand else planned(now)

    /** When the schedule next turns the lights off or on, or null without a schedule. */
    fun next(now: ZonedDateTime): Long? = if (!on) null else listOf(from, to).minOf { m ->
        val t = LocalTime.of(m / 60, m % 60)
        val today = now.toLocalDate().atTime(t).atZone(now.zone)
        (if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(t).atZone(now.zone)).toInstant().toEpochMilli()
    }

    /** Turns the lights off or on by hand. Once that is what the schedule wants anyway, the schedule is back in charge. */
    fun byHand(dark: Boolean, now: ZonedDateTime) =
        if (dark == planned(now)) copy(hand = null, handUntil = Long.MAX_VALUE) else copy(hand = dark, handUntil = next(now) ?: Long.MAX_VALUE)

    /** Changes the schedule. A choice made by hand stays, until the new schedule's next change. */
    fun edit(now: ZonedDateTime, change: (Night) -> Night): Night {
        val held = hand?.takeIf { now.toInstant().toEpochMilli() < handUntil }
        val new = change(this).copy(hand = null, handUntil = Long.MAX_VALUE)
        return if (held == null) new else new.byHand(held, now)
    }

    /** Half an hour earlier or later. The two times are never the same. */
    fun move(start: Boolean, steps: Int): Night {
        fun step(m: Int) = Math.floorMod(m + steps * 30, 24 * 60)
        var t = step(if (start) from else to)
        if (t == (if (start) to else from)) t = step(t)
        return if (start) copy(from = t) else copy(to = t)
    }

    fun write() = listOf(on, from, to, home, hand ?: "", handUntil).joinToString(",")

    companion object {
        fun read(s: String): Night {
            val p = s.split(',')
            fun time(i: Int) = p.getOrNull(i)?.toIntOrNull()?.takeIf { it in 0 until 24 * 60 }
            val from = time(1); val to = time(2)
            if (from == null || to == null || from == to) return Night()
            return Night(p[0] == "true", from, to, p.getOrNull(3) != "false", p.getOrNull(4)?.toBooleanStrictOrNull(), p.getOrNull(5)?.toLongOrNull() ?: Long.MAX_VALUE)
        }
    }
}

fun clock(minutes: Int, clock24: Boolean): String {
    val h = minutes / 60; val m = "%02d".format(minutes % 60)
    return if (clock24) "%02d:$m".format(h) else "${(h + 11) % 12 + 1}:$m ${if (h < 12) "AM" else "PM"}"
}

fun clockAt(ms: Long, zone: ZoneId, clock24: Boolean) = Instant.ofEpochMilli(ms).atZone(zone).let { clock(it.hour * 60 + it.minute, clock24) }

/** Says what the lights are doing and what happens next. */
fun nightStatus(s: UiState): String {
    val how = if (s.dark) "off" else "on"
    val until = if (s.nextNight == null) "until you change it" else "until ${s.nextNight}"
    return if (s.link == Link.READY) "The lights are $how $until." else "Once the controller is connected, the lights are $how $until."
}

/** One tap turns the controller's lights off or on, from every page. */
@Composable
fun LightsButton(s: UiState, act: PadActions, modifier: Modifier) = Row(
    modifier.height(52.dp).clip(CircleShape).background(Ink.panel).clickable(role = Role.Switch) { act.setDark(!s.dark) }.padding(start = 18.dp, end = 22.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    Canvas(Modifier.size(20.dp)) {
        val r = size.width * 0.46f
        if (s.dark) {
            fun disc(o: Offset, r: Float) = Path().apply { addOval(androidx.compose.ui.geometry.Rect(o, r)) }
            drawPath(Path.combine(PathOperation.Difference, disc(center, r), disc(center + Offset(r * 0.55f, -r * 0.4f), r * 0.85f)), Ink.hot)
        } else {
            drawCircle(Ink.text, r * 0.48f)
            for (i in 0 until 8) {
                val a = i * Math.PI / 4; val d = Offset(Math.cos(a).toFloat(), Math.sin(a).toFloat())
                drawLine(Ink.text, center + d * (r * 0.75f), center + d * r, r * 0.17f, androidx.compose.ui.graphics.StrokeCap.Round)
            }
        }
    }
    T(if (s.dark) "Lights: off" else "Lights: on", Type.label, lines = 1)
}

@Composable
fun NightPanel(s: UiState, act: PadActions) = Box(
    Modifier.fillMaxSize().background(Ink.page.copy(alpha = 0.88f)).pointerInput(Unit) { detectTapGestures { } },
    contentAlignment = Alignment.Center,
) {
    val n = s.night
    Column(
        Modifier.padding(vertical = 24.dp).width(580.dp).clip(RoundedCornerShape(28.dp)).background(Ink.panel)
            .verticalScroll(rememberScrollState()).padding(36.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        T("Night mode", Type.title, align = TextAlign.Center)
        T(nightStatus(s), Type.body, align = TextAlign.Center)
        SwitchRow("Turn the lights off every night", "They come back by themselves in the morning.", n.on) { act.setNight { it.copy(on = !it.on) } }
        if (n.on) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TimePick("Lights off at", clock(n.from, s.clock24), Modifier.weight(1f)) { d -> act.setNight { it.move(true, d) } }
            TimePick("Back on at", clock(n.to, s.clock24), Modifier.weight(1f)) { d -> act.setNight { it.move(false, d) } }
        }
        SwitchRow("Include the Home light", "It gets as dim as the controller allows. It also shows the controller's mode, so you may want to keep it.", n.home) { act.setNight { it.copy(home = !it.home) } }
        T("If the controller reconnects while PadAway is closed, open PadAway once so it can change the lights.", Type.body, color = Ink.faint, align = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Big(if (s.dark) "Turn the lights on now" else "Turn the lights off now", false) { act.setDark(!s.dark) }
            Big("Done", true) { act.nightPanel(false) }
        }
    }
}

@Composable
private fun TimePick(title: String, time: String, modifier: Modifier, step: (Int) -> Unit) = Column(
    modifier.clip(RoundedCornerShape(16.dp)).background(Ink.page).padding(14.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    T(title, Type.body)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        StepButton(false, "$title: half an hour earlier") { step(-1) }
        T(time, Type.head, Modifier.weight(1f), align = TextAlign.Center, lines = 1)
        StepButton(true, "$title: half an hour later") { step(1) }
    }
}

@Composable
private fun StepButton(plus: Boolean, label: String, go: () -> Unit) = Box(
    Modifier.size(48.dp).clip(CircleShape).background(Ink.raised).clickable(onClickLabel = label, role = Role.Button, onClick = go), contentAlignment = Alignment.Center,
) {
    Canvas(Modifier.size(16.dp)) {
        val w = 2.dp.toPx()
        drawLine(Ink.text, Offset(0f, center.y), Offset(size.width, center.y), w)
        if (plus) drawLine(Ink.text, Offset(center.x, 0f), Offset(center.x, size.height), w)
    }
}
