package com.nuvio.tv.core.appsources

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** JustWatch's answers, in the shape it sent them on 2026-12-30. */
class JustWatchOffersTest {
    private val apps = mapOf(StreamingService.TUBI to "com.tubitv", StreamingService.NETFLIX to "com.netflix.ninja")

    private fun offer(code: String, kind: String, url: String) =
        """{"package":{"shortName":"$code"},"monetizationType":"$kind","standardWebURL":"$url"}"""

    private fun search(vararg nodes: String) =
        JSONObject("""{"data":{"popularTitles":{"edges":[${nodes.joinToString(",") { """{"node":$it}""" }}]}}}""")

    private fun title(kind: String, imdb: String, more: String = "") =
        """{"objectType":"$kind","content":{"externalIds":{"imdbId":"$imdb"}}$more}"""

    @Test fun `only the very same film counts, not a remake or a show`() {
        val answer = search(title("MOVIE", "tt0100258"), title("SHOW", "tt0063350"), title("MOVIE", "tt0063350", ""","offers":[]"""))
        assertTrue(JustWatchOffers.titleNode(answer, "tt0063350", series = false)!!.has("offers"))
        assertNull(JustWatchOffers.titleNode(answer, "tt9999999", series = false))
        assertNull(JustWatchOffers.titleNode(JSONObject("""{"errors":[]}"""), "tt0063350", series = false))
    }

    @Test fun `one offer for each installed app, renting and buying only when it is not included`() {
        val node = JSONObject("""{"offers":[
            ${offer("nfx", "FLATRATE", "https://www.netflix.com/title/80057281")}, ${offer("nfa", "FLATRATE", "https://www.netflix.com/title/80057281")},
            ${offer("tbv", "RENT", "https://tubitv.com/movies/1")}, ${offer("tbv", "ADS", "http://tubitv.com/movies/675222")},
            ${offer("dnp", "FLATRATE", "https://www.disneyplus.com/x")}]}""")
        assertEquals(
            listOf(
                AppOffer(StreamingService.NETFLIX, "com.netflix.ninja", OfferKind.SUBSCRIPTION, "https://www.netflix.com/title/80057281"),
                AppOffer(StreamingService.TUBI, "com.tubitv", OfferKind.FREE_WITH_ADS, "https://tubitv.com/movies/675222")
            ),
            JustWatchOffers.offers(node, apps)
        )
        val paid = JSONObject("""{"offers":[${offer("tbv", "BUY", "https://tubitv.com/movies/1")},${offer("tbv", "RENT", "https://tubitv.com/movies/1")}]}""")
        assertEquals(listOf(OfferKind.RENT), JustWatchOffers.offers(paid, apps).map { it.kind })
    }

    @Test fun `a link to another address is left out`() {
        assertTrue(JustWatchOffers.offers(JSONObject("""{"offers":[${offer("tbv", "ADS", "https://tubitv.com.bad.test/1")}]}"""), apps).isEmpty())
        assertFalse(StreamingService.TUBI.owns("https://user@tubitv.com/1"))
        assertFalse(StreamingService.TUBI.owns("intent://tubitv.com/1"))
        assertTrue(StreamingService.PRIME_VIDEO.owns("https://watch.amazon.co.uk/detail?gti=1"))
    }

    @Test fun `the season and the episode are the ones asked for`() {
        val show = JSONObject(title("SHOW", "tt1", ""","seasons":[{"id":"s1","content":{"seasonNumber":1}},{"id":"s2","content":{"seasonNumber":2}}]"""))
        assertEquals("s2", JustWatchOffers.seasonId(show, 2))
        assertNull(JustWatchOffers.seasonId(show, 3))
        val answer = JSONObject("""{"data":{"node":{"episodes":[{"content":{"seasonNumber":2,"episodeNumber":3}}]}}}""")
        assertEquals(3, JustWatchOffers.episodeNode(answer, 2, 3)!!.getJSONObject("content").getInt("episodeNumber"))
        assertNull(JustWatchOffers.episodeNode(answer, 2, 4))
    }

    @Test fun `the TV app is opened before the phone one`() {
        assertEquals(mapOf(StreamingService.NETFLIX to "com.netflix.ninja"), installedServices(setOf("com.netflix.mediaclient", "com.netflix.ninja", "org.other")))
    }
}
