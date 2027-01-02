package com.otherwurld.g9.ui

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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * The controller is known to sleep after 10 minutes without use, and then leaves USB altogether.
 * Asking it something well within that time may keep it awake. No way to wake it over USB is known.
 */
const val NUDGE_MS = 3 * 60_000L

/** What is known about the last time the controller dropped off, to tell sleep from a loose connection. */
fun dropNote(time: String, quietMinutes: Long, awakeOn: Boolean): String {
    val quiet = if (quietMinutes < 1) "less than a minute" else if (quietMinutes == 1L) "1 minute" else "$quietMinutes minutes"
    return "Last dropped off at $time, $quiet after the last button press. Keep awake was ${if (awakeOn) "on" else "off"}."
}

@Composable
fun AwakePanel(s: UiState, act: PadActions) = Box(
    Modifier.fillMaxSize().background(Ink.page.copy(alpha = 0.88f)).pointerInput(Unit) { detectTapGestures { } },
    contentAlignment = Alignment.Center,
) {
    Column(
        Modifier.padding(vertical = 24.dp).width(580.dp).clip(RoundedCornerShape(28.dp)).background(Ink.panel)
            .verticalScroll(rememberScrollState()).padding(36.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        T(if (s.dropped) "Is the controller asleep?" else "Keep the controller awake", Type.title, align = TextAlign.Center)
        T(
            if (s.dropped) "Press Home on the controller once, briefly. You don't have to unplug it."
            else "If it does fall asleep, press Home on it once, briefly. You don't have to unplug it.", Type.body, align = TextAlign.Center,
        )
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ink.page)
                .clickable(role = Role.Switch) { act.setKeepAwake(!s.keepAwake) }.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 20.dp)) {
                T("Keep awake", Type.label)
                T(
                    if (s.shortcutsOn) "Checks in with it every 3 minutes while the screen is on." else "Works only while PadAway is open. Turn on shortcuts to have it work in games.",
                    Type.body,
                )
            }
            Box(
                Modifier.size(50.dp, 28.dp).clip(CircleShape).background(if (s.keepAwake) Ink.hot else Ink.line).padding(4.dp),
                contentAlignment = if (s.keepAwake) Alignment.CenterEnd else Alignment.CenterStart,
            ) { Box(Modifier.size(20.dp).clip(CircleShape).background(if (s.keepAwake) Ink.onHot else Ink.soft)) }
        }
        s.lastDrop?.let { T(it, Type.body, color = Ink.faint, align = TextAlign.Center) }
        Big("Done", true) { act.awake(false) }
    }
}
