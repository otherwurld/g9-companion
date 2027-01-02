package com.otherwurld.g9

import com.otherwurld.g9.protocol.*
import com.otherwurld.g9.ui.*
import kotlin.test.*

class SetupTest {
    @Test fun eachSetupIsValidAndKnowsWhenItIsOn() {
        val mine = G9Config(vibrationLeft = 25, homeLight = Hsb(40, 50, 60), swapFaceButtons = true)
        for (p in Setup.entries) {
            val c = p.on(mine)
            assertFalse(p.isOn(mine)); assertTrue(p.isOn(c))
            assertEquals(listOf(p), Setup.entries.filter { it.isOn(c) })
            // reading a profile back also checks every range
            assertEquals(c, ProfileText.read(ProfileText.write(c), G9Config()))
            assertEquals(listOf(25, 75), listOf(c.vibrationLeft, c.vibrationRight))
            assertEquals(mine.homeLight, c.homeLight); assertTrue(c.swapFaceButtons)
        }
    }

    @Test fun defaultComesFirstAndHasTheTabletButton() {
        assertEquals(Setup.DEFAULT, Setup.entries.first())
        assertEquals(listOf(Ctl.L4), Setup.DEFAULT.on(G9Config()).tabletButtons())
    }

    private fun back(vararg k: PadKey) = BackButton.entries.zip(k.map { BackAction.Press(it) }).toMap()

    @Test fun setupsNeverChangeL5OrR5() {
        val mine = G9Config(back = mapOf(BackButton.L5 to BackAction.Press(PadKey.X), BackButton.R5 to tabletKey))
        for (p in Setup.entries) {
            assertEquals(BackAction.Press(PadKey.X), p.on(mine).backAction(BackButton.L5))
            assertEquals(tabletKey, p.on(mine).backAction(BackButton.R5))
            assertTrue(p.isOn(p.on(mine)))
            assertEquals("Kept as you set them", p.lines(UiState(config = mine)).toMap()["L5 R5"])
            assertEquals("Empty, set your own", p.lines(UiState()).toMap()["L5 R5"])
        }
    }

    @Test fun onlyWhatAnOldSetupPutThereIsCleared() {
        val old = withoutOldSetup(G9Config(back = back(PadKey.VIEW, PadKey.B, PadKey.HOME, PadKey.A)))!!
        assertEquals(listOf(Ctl.L4), old.tabletButtons()); assertEquals(BackAction.None, old.backAction(BackButton.R5))
        val game = withoutOldSetup(G9Config(back = back(PadKey.L3, PadKey.R3, PadKey.B, PadKey.A)))!!
        assertEquals(BackAction.Press(PadKey.L3), game.backAction(BackButton.L4)); assertEquals(BackAction.None, game.backAction(BackButton.L5))
        assertNull(withoutOldSetup(G9Config(back = back(PadKey.L3, PadKey.R3, PadKey.X, PadKey.A))))
    }

    @Test fun roundedColoursStillCount() {
        val c = Setup.RACING.on(G9Config())
        assertTrue(Setup.RACING.isOn(c.copy(leftRing = c.leftRing.copy(color = Hsb(149, 99, 99)))))
        assertFalse(Setup.RACING.isOn(c.copy(leftStick = Zone(5, 100))))
    }
}
