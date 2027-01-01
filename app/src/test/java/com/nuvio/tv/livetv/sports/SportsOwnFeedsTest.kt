package com.nuvio.tv.livetv.sports

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The leagues from our own backend's files, with the Swedish Hockey League as the example. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SportsOwnFeedsTest {
    private val asked = mutableListOf<String>()
    private fun team(id: String) = """{"id":"$id","displayName":"$id Hockey","shortDisplayName":"$id","abbreviation":"$id","logo":"https://logos.test/$id.svg"}"""
    private fun game(id: String, date: String, state: String, detail: String, h: String, a: String) = """{"id":"$id","date":"$date","name":"$a at $h",
        "status":{"type":{"name":"","state":"$state","description":"","shortDetail":"$detail"}},"competitions":[{"status":{"type":{"name":"","state":"$state","description":"","shortDetail":"$detail"}},
        "competitors":[{"homeAway":"home","team":${team(h)},"score":"2","winner":true},{"homeAway":"away","team":${team(a)},"score":"1","winner":false}]}]}"""
    private val file = """{"teams":[${team("LHF")},${team("TIK")},${team("BIF")}],"events":[
        ${game("shl-1", "2026-12-30T18:00:00.000Z", "post", "Final/OT", "LHF", "TIK")},
        ${game("shl-2", "2027-01-03T02:00:00.000Z", "pre", "", "BIF", "LHF")}]}"""
    private val path = "ours/shl"
    private fun read(url: String): String { asked += url; return file }
    private fun ids(raw: String) = JSONObject(raw).getJSONArray("events").let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("id") } }

    @Test fun `the league is known and asks only our backend`() {
        val league = checkNotNull(SportsCatalog.league(path))
        assertTrue(OtherFeeds.handles(league.espnPath))
        assertFalse(OtherFeeds.espnExtras(league.espnPath))
        assertEquals(SportsScoreProvider.OURS, SportsScoreProvider.forPath(league.espnPath))
        OtherFeeds.scoreboard(path, "20261230", "20261230", ::read)
        assertTrue(asked.all { it == SportsBackend.URL + "shl.json" })
    }

    @Test fun `European basketball is asked for by its own names`() {
        for (name in listOf("euroleague", "eurocup", "plk")) {
            val league = checkNotNull(SportsCatalog.league("ours/$name"))
            assertEquals(Sport.BASKETBALL, league.sport)
            asked.clear()
            OtherFeeds.scoreboard(checkNotNull(league.espnPath), "20261230", "20261230", ::read)
            assertEquals(listOf(SportsBackend.URL + name + ".json"), asked)
        }
    }

    @Test fun `days and months are cut out as ESPN counts them`() {
        assertEquals(listOf("shl-1"), ids(OtherFeeds.scoreboard(path, "20261230", "20261231", ::read)))
        assertEquals(listOf("shl-2"), ids(OtherFeeds.scoreboard(path, "20270102", "20270102", ::read)))
        assertEquals(listOf("shl-2"), ids(OtherFeeds.scoreboard(path, "202701", "202701", ::read)))
    }

    @Test fun `its games and teams read like any other league's`() {
        val league = checkNotNull(SportsCatalog.league(path))
        val game = SportsFeeds.parseScoreboard(league, OtherFeeds.scoreboard(path, "20261230", "20261230", ::read)).single()
        assertEquals(GameState.POST, game.state)
        assertEquals("LHF Hockey", game.home?.team?.fullName)
        assertNotNull(game.home?.team?.logo)
        assertEquals(3, SportsFeeds.parseTeams(league, OtherFeeds.teams(path, ::read)).size)
        assertEquals(listOf("shl-1", "shl-2"), ids(SportsOwnFeeds.teamSchedule(path, "LHF", 1_798_700_000_000, ::read)))
        assertEquals(listOf("shl-1"), ids(SportsOwnFeeds.teamSchedule(path, "TIK", 1_798_700_000_000, ::read)))
    }
}
