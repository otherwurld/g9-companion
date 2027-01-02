package com.otherwurld.g9

import com.otherwurld.g9.ui.*
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.*

class NightTest {
    private val zone = ZoneId.of("America/Toronto")
    private fun at(h: Int, m: Int = 0, day: Int = 5) = ZonedDateTime.of(2027, 1, day, h, m, 0, 0, zone)
    private fun ms(t: ZonedDateTime) = t.toInstant().toEpochMilli()
    private val plan = Night(on = true) // 10 PM to 7 AM

    @Test fun followsTheScheduleAcrossMidnight() {
        assertFalse(plan.dark(at(21, 59))); assertTrue(plan.dark(at(22))); assertTrue(plan.dark(at(0))); assertTrue(plan.dark(at(6, 59))); assertFalse(plan.dark(at(7)))
        val nap = Night(on = true, from = 13 * 60, to = 15 * 60)
        assertFalse(nap.dark(at(12, 59))); assertTrue(nap.dark(at(13))); assertFalse(nap.dark(at(15)))
        assertFalse(Night().dark(at(23)))
    }

    @Test fun knowsTheNextChange() {
        assertEquals(ms(at(22)), plan.next(at(12))); assertEquals(ms(at(7, day = 6)), plan.next(at(22))); assertEquals(ms(at(22)), plan.next(at(7)))
        assertNull(Night().next(at(12)))
        // The night the clocks go forward is an hour shorter.
        val spring = ZonedDateTime.of(2027, 3, 13, 22, 0, 0, 0, zone)
        assertEquals(8 * 3_600_000L, plan.next(spring)!! - ms(spring))
    }

    @Test fun aTapWinsUntilTheScheduleNextChangesSomething() {
        val early = plan.byHand(true, at(20))
        assertTrue(early.dark(at(21))); assertTrue(early.dark(at(23))); assertFalse(early.dark(at(7, day = 6)))
        val late = plan.byHand(false, at(23))
        assertFalse(late.dark(at(6, day = 6))); assertFalse(late.dark(at(12, day = 6))); assertTrue(late.dark(at(22, day = 6)))
        assertEquals(plan, late.byHand(true, at(23, 30)))
        val always = Night().byHand(true, at(12))
        assertTrue(always.dark(at(12, day = 20)))
    }

    @Test fun changingTheScheduleKeepsWhatWasTapped() {
        val off = Night().byHand(true, at(18)).edit(at(18, 1)) { it.copy(on = true) }
        assertTrue(off.dark(at(18, 2))); assertFalse(off.dark(at(8, day = 6)))
        assertFalse(plan.edit(at(23)) { it.copy(on = false) }.dark(at(23)))
        assertNull(plan.byHand(false, at(23)).edit(at(9, day = 6)) { it.move(true, 1) }.hand) // that tap had run out
    }

    @Test fun timesWrapAroundAndAreNeverEqual() {
        assertEquals(23 * 60 + 30, Night(from = 0).move(true, -1).from); assertEquals(0, Night(from = 23 * 60 + 30).move(true, 1).from)
        assertEquals(8 * 60, Night(from = 7 * 60 + 30, to = 7 * 60).move(false, 1).to)
    }

    @Test fun savesAndLoads() {
        for (n in listOf(Night(), plan, plan.byHand(false, at(23)), Night(home = false).byHand(true, at(1)))) assertEquals(n, Night.read(n.write()))
        assertEquals(Night(), Night.read("")); assertEquals(Night(), Night.read("true,99999,5"))
    }

    @Test fun saysTheTime() {
        assertEquals(listOf("12:00 AM", "7:30 AM", "12:00 PM", "10:00 PM"), listOf(0, 450, 720, 1320).map { clock(it, false) })
        assertEquals("07:30", clock(450, true))
        assertEquals("The lights are off until 7:00 AM.", nightStatus(UiState(link = Link.READY, dark = true, nextNight = "7:00 AM")))
    }
}
