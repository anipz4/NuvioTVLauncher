package com.nuvio.tv.core.timelimit

import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeLimitsTest {
    /** 2026-12-28 is a Monday. */
    private fun at(day: Int, hour: Int, minute: Int = 0) = ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, ZoneId.of("America/New_York"))
    private fun limits(rules: TimeRules) = TimeLimits(rules = mapOf(2 to rules))
    private val nights = TimeRules().with(DayOfWeek.entries, LockedHours.NIGHT)
    private fun minutes(n: Long) = n * 60_000

    @Test fun `no rules, no end`() = assertEquals(TimeState.Open(null), TimeLimits().stateOf(2, at(28, 23)))

    @Test fun `the limit counts every device together and starts over the next day`() {
        val day = at(28, 15)
        val some = limits(TimeRules(60)).watch(2, "tv", 1800, day.toLocalDate()).watch(2, "phone", 600, day.toLocalDate())
        assertEquals(TimeState.Open(minutes(20)), some.stateOf(2, day))
        val all = some.watch(2, "tv", 1300, day.toLocalDate())
        assertEquals(TimeState.UsedUp(60), all.stateOf(2, day))
        assertEquals(TimeState.Open(null), all.stateOf(3, day))
        assertEquals(TimeState.Open(minutes(60)), all.stateOf(2, at(29, 0)))
    }

    @Test fun `a night runs into the next morning`() {
        val monday = limits(TimeRules().with(listOf(DayOfWeek.MONDAY), LockedHours.NIGHT))
        assertEquals(TimeState.Open(minutes(1)), monday.stateOf(2, at(28, 19, 59)))
        assertEquals(TimeState.Locked(at(29, 8)), monday.stateOf(2, at(28, 20)))
        assertEquals(TimeState.Locked(at(29, 8)), monday.stateOf(2, at(29, 7, 59)))
        assertTrue(monday.stateOf(2, at(29, 8)) is TimeState.Open)
        assertTrue("Tuesday has none", monday.stateOf(2, at(29, 21)) is TimeState.Open)
    }

    @Test fun `hours that meet count as one`() {
        val rules = nights.with(listOf(DayOfWeek.TUESDAY), LockedHours(7 * 60, 12 * 60))
        assertEquals(TimeState.Locked(at(29, 12)), limits(rules).stateOf(2, at(28, 22)))
        assertEquals("the same start and end is a whole day", TimeState.Locked(at(29, 6)),
            limits(TimeRules().with(listOf(DayOfWeek.MONDAY), LockedHours(360, 360))).stateOf(2, at(28, 12)))
    }

    @Test fun `extra time opens a used-up day`() {
        val used = limits(TimeRules(30)).watch(2, "tv", 2000, at(28, 15).toLocalDate())
        assertEquals(TimeState.Open(minutes(30) - 200_000), used.give(2, 30, at(28, 15), "a").stateOf(2, at(28, 15)))
        assertTrue(used.give(2, null, at(28, 15), "a").stateOf(2, at(28, 23, 59)) is TimeState.Open)
        assertTrue(used.give(3, 30, at(28, 15), "a").stateOf(2, at(28, 15)) is TimeState.UsedUp)
    }

    @Test fun `extra time in locked hours ends by the clock, and isn't there again in the morning`() {
        val given = limits(nights.copy(dailyMinutes = 60)).give(2, 30, at(28, 21), "a")
        assertEquals(TimeState.Open(minutes(30)), given.stateOf(2, at(28, 21)))
        assertEquals(TimeState.Locked(at(29, 8)), given.stateOf(2, at(28, 21, 30)))
        val early = limits(nights.copy(dailyMinutes = 60)).give(2, 30, at(29, 7), "a")
        assertEquals(TimeState.Open(minutes(60)), early.stateOf(2, at(29, 9)))
    }

    @Test fun `two copies put together lose nothing, in either order`() {
        val day = at(28, 15).toLocalDate()
        val start = limits(TimeRules(60, changedAt = 1)).watch(2, "tv", 100, day)
        val tv = start.watch(2, "tv", 50, day)
        val phone = start.watch(2, "phone", 30, day).give(2, 15, at(28, 15), "x").copy(rules = mapOf(2 to TimeRules(90, changedAt = 2)))
        val both = tv.merge(phone, day)
        assertEquals(both, phone.merge(tv, day))
        assertEquals(both, both.merge(phone, day))
        assertEquals(180L, both.watchedSeconds(2, day))
        assertEquals(90, both.rulesOf(2).dailyMinutes)
        assertEquals(1, both.extra.size)
        assertEquals("old days go", emptyList<ExtraTime>(), both.merge(TimeLimits(), day.plusDays(5)).extra)
        assertNull(TimeLimits().leftSeconds(2, day))
    }
}
