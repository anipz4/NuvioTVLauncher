package com.nuvio.tv.core.debrid

import com.nuvio.tv.core.debrid.DirectDebridStreamFilter.hasToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The words read out of a source's name are the ones the patterns used before would have found. */
class StreamTokenTest {
    private fun pattern(words: String) = Regex("(^|[^a-z0-9])($words)([^a-z0-9]|$)")

    private val before = mapOf(
        listOf("dv", "dovi", "dolbyvision", "dolby vision", "dolby.vision", "dolby_vision", "dolby-vision") to pattern("dv|dovi|dolby[ ._-]?vision"),
        listOf("hdr", "hdr10", "hdr10plus", "hdr10+", "hlg") to pattern("hdr|hdr10|hdr10plus|hdr10\\+|hlg"),
        listOf("2160", "2160p", "4k", "uhd") to pattern("2160p?|4k|uhd"),
        listOf("720", "720p", "hd") to pattern("720p?|hd"),
        listOf("5.1") to pattern("5\\.1"),
        listOf("dd") to pattern("dd"),
        listOf("ts") to pattern("ts"),
        listOf("it", "ita", "italian", "italiano") to pattern("it|ita|italian|italiano")
    )
    private val parts = before.keys.flatten() +
        listOf("2160i", "dvd", "dts", "tsts", "ddp5.1", "51", "x265", "web-dl", "dolby", "vision", "caf\u00e9", "\ud83c\udf29", "\u0130t", "a", "7")
    private val between = listOf("", "", ".", " ", "-", "_", "\n", "\r\n", "[", "]", "+", "\u00e9", "\u26a1")

    @Test fun `finds the same words as the patterns did`() {
        val random = Random(7)
        var found = 0
        repeat(20_000) {
            val name = buildString { repeat(random.nextInt(0, 7)) { append(between.random(random)).append(parts.random(random)) }; append(between.random(random)) }.lowercase()
            before.forEach { (words, pattern) ->
                val expected = pattern.containsMatchIn(name)
                if (expected) found++
                assertEquals("$words in \"$name\"", expected, words.any { name.hasToken(it) })
            }
        }
        assertTrue("both answers came up often enough: $found", found in 20_000..140_000)
    }
}
