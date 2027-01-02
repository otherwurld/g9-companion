package com.otherwurld.g9.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** What a release says about itself, as plain text: no Markdown, no bare links, and not too long for the panel. */
fun plainNotes(body: String): String = body.lines()
    .map { it.replace(Regex("""\[([^]]*)]\([^)]*\)"""), "$1").replace(Regex("""[*`#]+"""), "").trim().removePrefix("- ").trim() }
    .filter { it.isNotEmpty() && "http" !in it }
    .joinToString("\n")
    .let { if (it.length <= 400) it else it.take(400).substringBeforeLast(' ') + "..." }

/** Whether to ask about a newer version now. */
val UiState.asksUpdate get() = update != Update.None && !updateLater

/** Asks about a newer version each time the app is opened, until it is installed. "Later" leaves the button at the top. */
@Composable
fun UpdatePanel(s: UiState, act: PadActions) = Box(
    Modifier.fillMaxSize().background(Ink.page.copy(alpha = 0.88f)).pointerInput(Unit) { detectTapGestures { } },
    contentAlignment = Alignment.Center,
) {
    val u = s.update
    Column(
        Modifier.padding(vertical = 24.dp).width(580.dp).clip(RoundedCornerShape(28.dp)).background(Ink.panel)
            .verticalScroll(rememberScrollState()).padding(36.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        T(
            when (u) {
                is Update.Busy -> if (u.percent < 100) "Downloading ${u.name}: ${u.percent}%" else "Installing ${u.name}"
                is Update.Failed -> "The update didn't work"
                else -> "PadAway ${u.version} is ready"
            }, Type.title, align = TextAlign.Center,
        )
        when (u) {
            is Update.Busy -> T("PadAway closes when it's done. Open it again to use the new version.", Type.body, align = TextAlign.Center)
            is Update.Failed -> T("Check your internet connection, then try again.", Type.body, align = TextAlign.Center)
            is Update.Ready -> if (u.notes.isNotEmpty()) T(u.notes, Type.body, align = TextAlign.Center)
            Update.None -> Unit
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Big(if (u is Update.Busy) "Hide" else "Later", false) { act.updateLater() }
            if (u !is Update.Busy) Big(if (u is Update.Failed) "Try again" else "Update now", true) { act.update() }
        }
    }
}
