package com.nuvio.tv.islamic

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class IslamicDailyQuranTest {
    @Test
    fun versesListHas41ValidReferencesAndCyclesDeterministically() {
        assertEquals(41, IslamicDailyQuran.VERSES.size)
        val refRegex = Regex("^[1-9][0-9]*:[1-9][0-9]*$")
        IslamicDailyQuran.VERSES.forEach { ref ->
            assertTrue("Invalid ref: $ref", refRegex.matches(ref))
        }
        val d0 = LocalDate.of(2026, 12, 25)
        val d41 = d0.plusDays(41)
        assertEquals(IslamicDailyQuran.referenceFor(d0), IslamicDailyQuran.referenceFor(d41))
    }

    @Test
    fun retryReadyRespectsFiveMinuteCooldown() {
        assertTrue(IslamicDailyQuran.retryReady(1000L, 0L))
        assertFalse(IslamicDailyQuran.retryReady(100_000L, 50_000L))
        assertTrue(IslamicDailyQuran.retryReady(350_000L, 50_000L))
    }

    @Test
    fun parseResponseAcceptsValidArabicAndMalayEditions() {
        val date = LocalDate.of(2026, 12, 25)
        val ref = IslamicDailyQuran.referenceFor(date)
        val (surahNum, ayahNum) = ref.split(":").map { it.toInt() }
        val payload = JSONObject()
            .put("code", 200)
            .put(
                "data",
                JSONArray()
                    .put(editionItem(surahNum, ayahNum, 6000, "quran-uthmani", "ar", "text", "Ash-Sharh", "فَإِنَّ مَعَ الْعُسْرِ يُسْرًا"))
                    .put(editionItem(surahNum, ayahNum, 6000, "ms.basmeih", "ms", "text", "Ash-Sharh", "Maka sesungguhnya bersama kesulitan ada kemudahan."))
            )
        val quote = IslamicDailyQuran.parseResponse(payload, date)
        assertEquals(ref, quote.reference)
        assertEquals(date.toString(), quote.date)
        assertEquals("Ash-Sharh", quote.surah)
        assertTrue(quote.arabic.isNotBlank())
        assertTrue(quote.translation.isNotBlank())
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseResponseRejectsHtmlInTranslation() {
        val date = LocalDate.of(2026, 12, 25)
        val ref = IslamicDailyQuran.referenceFor(date)
        val (surahNum, ayahNum) = ref.split(":").map { it.toInt() }
        val payload = JSONObject()
            .put("code", 200)
            .put(
                "data",
                JSONArray()
                    .put(editionItem(surahNum, ayahNum, 6000, "quran-uthmani", "ar", "text", "Ash-Sharh", "فَإِنَّ مَعَ الْعُسْرِ يُسْرًا"))
                    .put(editionItem(surahNum, ayahNum, 6000, "ms.basmeih", "ms", "text", "Ash-Sharh", "<b>bad</b>"))
            )
        IslamicDailyQuran.parseResponse(payload, date)
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseResponseRejectsWrongEditionAndEmptyText() {
        val date = LocalDate.of(2026, 12, 25)
        val ref = IslamicDailyQuran.referenceFor(date)
        val (surahNum, ayahNum) = ref.split(":").map { it.toInt() }
        val payload = JSONObject()
            .put("code", 200)
            .put(
                "data",
                JSONArray()
                    .put(editionItem(surahNum, ayahNum, 6000, "quran-uthmani", "ar", "text", "Ash-Sharh", ""))
                    .put(editionItem(surahNum, ayahNum, 6000, "en.sahih", "en", "text", "Ash-Sharh", "English"))
            )
        IslamicDailyQuran.parseResponse(payload, date)
    }

    private fun editionItem(
        surah: Int,
        ayahInSurah: Int,
        globalNumber: Int,
        identifier: String,
        lang: String,
        format: String,
        surahName: String,
        text: String
    ): JSONObject = JSONObject()
        .put("number", globalNumber)
        .put("numberInSurah", ayahInSurah)
        .put("text", text)
        .put("surah", JSONObject().put("number", surah).put("englishName", surahName))
        .put("edition", JSONObject().put("identifier", identifier).put("language", lang).put("format", format))
}
