package com.otherwurld.g9.ui

import androidx.compose.foundation.background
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

enum class GuideStep { SWITCH, BLOCKED, STOPPED, TRY, DONE }

/** Where someone is in turning shortcuts on, worked out from what Android really says. */
fun guideStep(s: UiState): GuideStep = when {
    s.shortcutsOn -> if (s.lastShortcut?.second == true) GuideStep.DONE else GuideStep.TRY
    s.shortcutsAllowed -> GuideStep.STOPPED
    s.triedSwitch -> GuideStep.BLOCKED
    else -> GuideStep.SWITCH
}

/** The shortcut to try at the end: recent apps if it is set, otherwise any. */
fun guideTest(m: Map<Ctl, TabletAction>): Pair<Ctl, TabletAction>? =
    (m.entries.firstOrNull { it.value == TabletAction.RECENTS } ?: m.entries.firstOrNull())?.toPair()

/** Walks through turning shortcuts on. It moves on by itself when the switch is on and when a shortcut has run. */
@Composable
fun ShortcutGuide(s: UiState, act: PadActions) = Box(
    // Also keeps touches from reaching the page underneath.
    Modifier.fillMaxSize().background(Ink.page.copy(alpha = 0.88f)).pointerInput(Unit) { detectTapGestures { } },
    contentAlignment = Alignment.Center,
) {
    val step = guideStep(s)
    Column(
        Modifier.padding(vertical = 24.dp).width(580.dp).clip(RoundedCornerShape(28.dp)).background(Ink.panel)
            .verticalScroll(rememberScrollState()).padding(36.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        fun at(vararg of: GuideStep) = step in of
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val now = if (at(GuideStep.DONE)) 2 else if (at(GuideStep.TRY)) 1 else 0
            repeat(2) { Box(Modifier.size(44.dp, 5.dp).clip(CircleShape).background(if (it <= now) Ink.hot else Ink.line)) }
        }
        T(
            when (step) {
                GuideStep.SWITCH -> "Turn on shortcuts"
                GuideStep.BLOCKED -> "Still off. Was it blocked?"
                GuideStep.STOPPED -> "Android stopped the shortcuts"
                GuideStep.TRY -> "Now try one"
                GuideStep.DONE -> "Shortcuts work"
            }, Type.title, align = TextAlign.Center,
        )
        when (step) {
            GuideStep.SWITCH -> {
                T("They open recent apps, notifications and more from the controller. Android needs your permission once.", Type.body, align = TextAlign.Center)
                Steps("Tap Open settings below.", "Find G9 Companion shortcuts. It may be under Downloaded apps.", "Switch it on, allow it, and come back here.")
                SwitchPicture()
                Big("Open settings", true) { act.openAccessibility() }
            }
            GuideStep.BLOCKED -> {
                T("Android often blocks this switch for apps that aren't from the Play Store. You only have to allow it once.", Type.body, align = TextAlign.Center)
                Steps("Tap Open App info below.", "Tap the three dots at the top right, then Allow restricted settings.", "Come back here, tap Try the switch again, and turn it on.")
                MenuPicture()
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Big("Open App info", true) { act.openAppInfo() }
                    Big("Try the switch again", false) { act.openAccessibility() }
                }
                T("No three dots? Tap the greyed-out switch once first, then look again.", Type.body, color = Ink.faint, align = TextAlign.Center)
            }
            GuideStep.STOPPED -> {
                T("The switch is on, but the shortcuts aren't running.", Type.body, align = TextAlign.Center)
                Steps("Tap Open settings below.", "Switch G9 Companion shortcuts off, then on again.", "Come back here.")
                Big("Open settings", true) { act.openAccessibility() }
            }
            GuideStep.TRY -> {
                val t = guideTest(s.shortcuts)
                T(
                    if (t == null) "Shortcuts are on, but no button has one yet. Choose them under Buttons, View + button."
                    else "Hold View and press ${t.first.cap}. ${t.second.label} should open. Then come back here.", Type.body, align = TextAlign.Center,
                )
                if (t != null) T(
                    if (s.lastShortcut?.second == false) "Android wouldn't open it. Try once more."
                    else if (s.shortcutsHear) "The controller is heard."
                    else if (s.link == Link.NONE) "Attach the controller first."
                    else "Waiting for the controller.", Type.body, color = Ink.faint, align = TextAlign.Center,
                )
            }
            GuideStep.DONE -> T("You can change what each button opens under Buttons, View + button.", Type.body, align = TextAlign.Center)
        }
        Big(if (step == GuideStep.DONE) "Done" else if (step == GuideStep.TRY) "Close" else "Not now", step == GuideStep.DONE) { act.guide(false) }
    }
}

@Composable
private fun Steps(vararg lines: String) = Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    lines.forEachIndexed { i, line ->
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(Ink.raised), contentAlignment = Alignment.Center) { T("${i + 1}", Type.cap) }
            T(line, Type.label, Modifier.weight(1f))
        }
    }
}

/** What to look for in Android's settings. Lenovo's own look differs a little. */
@Composable
private fun SwitchPicture() = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ink.page).padding(horizontal = 20.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    T("G9 Companion shortcuts", Type.label, Modifier.weight(1f))
    Box(Modifier.size(50.dp, 28.dp).clip(CircleShape).background(Ink.hot).padding(4.dp), contentAlignment = Alignment.CenterEnd) {
        Box(Modifier.size(20.dp).clip(CircleShape).background(Ink.onHot))
    }
}

@Composable
private fun MenuPicture() = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ink.page).padding(horizontal = 20.dp, vertical = 14.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
) {
    T("App info", Type.label, Modifier.weight(1f))
    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(Ink.raised).padding(horizontal = 16.dp, vertical = 10.dp)) { T("Allow restricted settings", Type.label) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { repeat(3) { Box(Modifier.size(5.dp).clip(CircleShape).background(Ink.hot)) } }
}
