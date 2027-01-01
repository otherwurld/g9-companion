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
        assertEquals(listOf(Ctl.L5), Setup.DEFAULT.on(G9Config()).tabletButtons())
        // and it stays when a game's setup is used
        assertEquals(listOf(Ctl.L5), Setup.SHOOTER.on(Setup.DEFAULT.on(G9Config())).tabletButtons())
    }

    @Test fun roundedColoursStillCount() {
        val c = Setup.RACING.on(G9Config())
        assertTrue(Setup.RACING.isOn(c.copy(leftRing = c.leftRing.copy(color = Hsb(149, 99, 99)))))
        assertFalse(Setup.RACING.isOn(c.copy(leftStick = Zone(5, 100))))
    }
}
