package com.otherwurld.g9

import com.otherwurld.g9.ui.*
import kotlin.test.*

class ShortcutTest {
    private val logic = ShortcutLogic({ home }, defaultShortcuts::get)
    private var home = false

    @Test fun nothingHappensWithoutView() {
        assertEquals(ShortcutLogic.Result(false), logic.key(Ctl.LB, true))
        assertEquals(ShortcutLogic.Result(false), logic.key(Ctl.LB, false))
    }

    @Test fun viewPlusButtonRunsOnceAndHidesTheButtonFromTheGame() {
        assertFalse(logic.key(Ctl.VIEW, true).swallow)
        assertEquals(ShortcutLogic.Result(true, TabletAction.RECENTS), logic.key(Ctl.LB, true))
        assertEquals(ShortcutLogic.Result(true), logic.key(Ctl.LB, true)) // key repeat
        logic.key(Ctl.VIEW, false)
        assertTrue(logic.key(Ctl.LB, false).swallow)
        assertFalse(logic.key(Ctl.LB, true).swallow)
    }

    @Test fun aButtonAlreadyHeldStillGetsItsRelease() {
        logic.key(Ctl.A, true); logic.key(Ctl.VIEW, true)
        assertFalse(logic.key(Ctl.A, false).swallow)
    }

    @Test fun viewIsHiddenFromTheHomeScreenAndStillWorksInCombos() {
        home = true
        assertTrue(logic.key(Ctl.VIEW, true).swallow)
        assertEquals(TabletAction.RECENTS, logic.key(Ctl.LB, true).run)
        home = false
        assertTrue(logic.key(Ctl.VIEW, true).swallow) // key repeat
        assertTrue(logic.key(Ctl.VIEW, false).swallow)
        assertFalse(logic.key(Ctl.VIEW, true).swallow)
        home = true
        assertFalse(logic.key(Ctl.VIEW, false).swallow)
    }

    @Test fun unassignedButtonsPassThrough() {
        logic.key(Ctl.VIEW, true)
        assertFalse(logic.key(Ctl.X, true).swallow)
    }

    @Test fun savesAndLoads() {
        assertEquals(defaultShortcuts, ShortcutText.read(ShortcutText.write(defaultShortcuts)))
        assertEquals(emptyMap(), ShortcutText.read(ShortcutText.write(emptyMap())))
        assertEquals(mapOf(Ctl.Y to TabletAction.BACK), ShortcutText.read("LT=HOME;Y=BACK;Q=HOME;A=FLY"))
    }
}

class ShortcutStatusTest {
    @Test fun saysWhatIsReallyHappening() {
        val on = UiState(shortcutsOn = true)
        assertTrue("off" in shortcutStatus(UiState()))
        assertTrue("Press any button" in shortcutStatus(on))
        assertTrue("heard" in shortcutStatus(on.copy(shortcutsHear = true)))
        assertTrue("work" in shortcutStatus(on.copy(lastShortcut = TabletAction.RECENTS to true)))
        assertTrue("wouldn't" in shortcutStatus(on.copy(lastShortcut = TabletAction.RECENTS to false)))
    }
}
