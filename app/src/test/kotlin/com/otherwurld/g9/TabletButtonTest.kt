package com.otherwurld.g9

import com.otherwurld.g9.protocol.*
import com.otherwurld.g9.ui.*
import kotlin.test.*

class TabletButtonTest {
    private var now = 0L
    private var due: Pair<Long, () -> Unit>? = null
    private val ran = mutableListOf<TabletAction>()
    private var actions = defaultGestures
    private val logic = GestureLogic({ actions[it] }, { ms, f -> due = now + ms to f; { due = null } }, { _, a -> ran += a })

    private fun pass(ms: Long) { now += ms; due?.let { (at, f) -> if (now >= at) { due = null; f() } } }
    private fun press(ms: Long) { logic.key(true); pass(ms); logic.key(true); logic.key(false) }

    @Test fun tap() { press(80); assertEquals(emptyList(), ran); pass(300); assertEquals(listOf(TabletAction.RECENTS), ran) }

    @Test fun doubleTapDoesNotAlsoTap() { press(80); pass(100); press(80); pass(1000); assertEquals(listOf(TabletAction.NOTIFICATIONS), ran) }

    @Test fun holdActsWhileStillDownAndOnlyOnce() {
        logic.key(true); pass(450); assertEquals(listOf(TabletAction.QUICK_SETTINGS), ran)
        logic.key(false); pass(1000); assertEquals(1, ran.size)
        press(80); pass(300); assertEquals(TabletAction.RECENTS, ran.last())
    }

    @Test fun tapIsInstantWithoutADoubleTap() { actions = actions - Gesture.DOUBLE; press(80); assertEquals(listOf(TabletAction.RECENTS), ran) }

    @Test fun twoSlowTapsAreTwoTaps() { press(80); pass(300); press(80); pass(300); assertEquals(listOf(TabletAction.RECENTS, TabletAction.RECENTS), ran) }

    @Test fun savesAndLoads() {
        assertEquals(defaultGestures, GestureText.read(GestureText.write(defaultGestures)))
        assertEquals(emptyMap(), GestureText.read(""))
    }

    @Test fun setupsLeaveTheTabletButtonAlone() {
        val c = Setup.SHOOTER.on(G9Config(back = mapOf(BackButton.L5 to tabletKey)))
        assertEquals(listOf(Ctl.L5), c.tabletButtons())
        assertEquals(BackAction.Press(PadKey.L3), c.backAction(BackButton.L4))
        assertTrue(Setup.SHOOTER.isOn(c))
    }
}
