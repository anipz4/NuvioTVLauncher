package com.nuvio.tv.islamic

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IslamicPrayerTimesTest {
    private val sampleToday = IslamicPrayerTimes.Day(
        minutes = intArrayOf(355, 795, 995, 1155, 1230), // 05:55, 13:15, 16:35, 19:15, 20:30
        hijri = "15 Rejab 1448"
    )
    private val sampleTomorrow = IslamicPrayerTimes.Day(
        minutes = intArrayOf(356, 796, 996, 1156, 1231), // 05:56 ...
        hijri = "16 Rejab 1448"
    )

    @Test
    fun dateKeyParsesMalayAndEnglishMonths() {
        assertEquals("25-12-2026", IslamicPrayerTimes.dateKey("25-Dis-2026"))
        assertEquals("25-12-2026", IslamicPrayerTimes.dateKey("25-Dec-2026"))
        assertEquals("03-03-2026", IslamicPrayerTimes.dateKey("03-Mac-2026"))
        assertEquals("03-03-2026", IslamicPrayerTimes.dateKey("3-Mar-2026"))
        assertEquals("10-05-2026", IslamicPrayerTimes.dateKey("10-Mei-2026"))
        assertEquals("", IslamicPrayerTimes.dateKey("bad-date"))
    }

    @Test
    fun minutesOfAndFormatTime() {
        assertEquals(355, IslamicPrayerTimes.minutesOf("05:55:00"))
        assertEquals(1230, IslamicPrayerTimes.minutesOf("20:30"))
        assertEquals(-1, IslamicPrayerTimes.minutesOf("25:00"))
        assertEquals(-1, IslamicPrayerTimes.minutesOf("invalid"))
        assertEquals("05:55", IslamicPrayerTimes.formatTime(355, is24 = true))
        assertEquals("5:55", IslamicPrayerTimes.formatTime(355, is24 = false))
        assertEquals("8:30", IslamicPrayerTimes.formatTime(1230, is24 = false))
        assertEquals("12:00", IslamicPrayerTimes.formatTime(0, is24 = false))
    }

    @Test
    fun hijriOfFormatsMalayMonthNames() {
        assertEquals("25 Zulhijjah 1447", IslamicPrayerTimes.hijriOf("1447-12-25"))
        assertEquals("1 Muharram 1448", IslamicPrayerTimes.hijriOf("1448-01-01"))
        assertEquals("", IslamicPrayerTimes.hijriOf("1448-13-01"))
    }

    @Test
    fun nextIndexFindsUpcomingPrayer() {
        assertEquals(0, IslamicPrayerTimes.nextIndex(sampleToday.minutes, 300))
        assertEquals(1, IslamicPrayerTimes.nextIndex(sampleToday.minutes, 355))
        assertEquals(4, IslamicPrayerTimes.nextIndex(sampleToday.minutes, 1155))
        assertEquals(-1, IslamicPrayerTimes.nextIndex(sampleToday.minutes, 1230))
        assertEquals(-1, IslamicPrayerTimes.nextIndex(sampleToday.minutes, 1400))
    }

    @Test
    fun buildUiStateHighlightsOnlyUpcomingAndUsesTomorrowSubuhAfterIsyak() {
        val midday = IslamicPrayerTimes.buildUiState("WLY01", sampleToday, sampleTomorrow, 800, is24 = true)
        assertEquals(5, midday.entries.size)
        assertEquals(1, midday.entries.count { it.isUpcoming })
        assertTrue(midday.entries[2].isUpcoming)
        assertEquals("16:35", midday.entries[2].formattedTime)
        assertFalse(midday.nextDaySubuhNotice)

        val nightWithTomorrow = IslamicPrayerTimes.buildUiState("WLY01", sampleToday, sampleTomorrow, 1300, is24 = true)
        assertEquals(1, nightWithTomorrow.entries.count { it.isUpcoming })
        assertTrue(nightWithTomorrow.entries[0].isUpcoming)
        assertEquals("05:56", nightWithTomorrow.entries[0].formattedTime)
        assertTrue(nightWithTomorrow.nextDaySubuhNotice)

        val nightNoTomorrow = IslamicPrayerTimes.buildUiState("WLY01", sampleToday, null, 1300, is24 = true)
        assertEquals(0, nightNoTomorrow.entries.count { it.isUpcoming })
        assertEquals("05:55", nightNoTomorrow.entries[0].formattedTime)
        assertFalse(nightNoTomorrow.nextDaySubuhNotice)
    }

    @Test
    fun retryReadyRespectsFiveMinuteCooldown() {
        assertTrue(IslamicPrayerTimes.retryReady(1000L, 0L))
        assertFalse(IslamicPrayerTimes.retryReady(100_000L, 50_000L))
        assertTrue(IslamicPrayerTimes.retryReady(350_000L, 50_000L))
        assertTrue(IslamicPrayerTimes.retryReady(10_000L, 50_000L))
    }

    @Test
    fun findDayExtractsValidEntryAndRejectsCorrupt() {
        val arr = JSONArray()
            .put(
                JSONObject()
                    .put("date", "25-Dis-2026")
                    .put("hijri", "1448-07-15")
                    .put("fajr", "05:55:00")
                    .put("dhuhr", "13:15:00")
                    .put("asr", "16:35:00")
                    .put("maghrib", "19:15:00")
                    .put("isha", "20:30:00")
            )
            .put(JSONObject().put("date", "26-Dis-2026").put("fajr", "bad"))
        val found = IslamicPrayerTimes.findDay(arr, "25-12-2026")
        assertNotNull(found)
        assertEquals("15 Rejab 1448", found?.hijri)
        assertEquals(355, found?.minutes?.get(0))
        assertNull(IslamicPrayerTimes.findDay(arr, "26-12-2026"))
        assertNull(IslamicPrayerTimes.findDay(arr, "27-12-2026"))
    }
}
