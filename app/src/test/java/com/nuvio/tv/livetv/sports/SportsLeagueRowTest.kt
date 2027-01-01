package com.nuvio.tv.livetv.sports

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Football page's row: your leagues first, then every one with games that day, never only the first seven. */
class SportsLeagueRowTest {
    private val everywhere = SportsCatalog.regions.map { it.first }.toSet()
    private val polish = League("tsdb/196", Sport.FOOTBALL, "Ekstraklasa", "EKS", regions = everywhere)
    private val s0 = SportsSettings(region = "OTHER")

    @After fun tidy() = SportsCatalog.setExtra(emptyList())

    private fun football(s: SportsSettings) = SportsCatalog.ordered(s).filter { it.sport == Sport.FOOTBALL && SportsCatalog.shown(it, s) }
    private fun row(s: SportsSettings, followed: Set<String> = emptySet(), playing: Set<String> = emptySet()) =
        SportsLeagueRow.of(football(s), SportsLeagueRow.mine(s, followed), playing).map { it.id }

    @Test fun `with nothing chosen it is the usual seven`() {
        SportsCatalog.setExtra(listOf(polish))
        assertEquals(football(s0).take(LEAGUE_ROW_MIN).map { it.id }, row(s0))
        assertFalse(polish.id in row(s0))
    }

    @Test fun `a league switched off and on again comes first, games or not`() {
        SportsCatalog.setExtra(listOf(polish))
        val s = SportsCatalog.toggleShown(polish, SportsCatalog.toggleShown(polish, s0))
        assertTrue(SportsCatalog.shown(polish, s))
        assertEquals(polish.id, row(s, playing = setOf("soccer/eng.1")).first())
        assertEquals(LEAGUE_ROW_MIN, row(s).size)
    }

    @Test fun `switched off it is gone`() {
        SportsCatalog.setExtra(listOf(polish))
        val s = SportsCatalog.toggleShown(polish, SportsCatalog.toggleShown(polish, SportsCatalog.toggleShown(polish, s0)))
        assertFalse(SportsCatalog.shown(polish, s))
        assertFalse(polish.id in row(s))
        assertFalse(polish.id in SportsLeagueRow.mine(s, emptySet()))
    }

    @Test fun `a followed league comes first`() {
        SportsCatalog.setExtra(listOf(polish))
        assertEquals(polish.id, row(s0, followed = setOf(polish.id)).first())
    }

    @Test fun `every league with games is there, however many`() {
        val playing = football(s0).takeLast(12).map { it.id }
        assertEquals(playing, row(s0, playing = playing.toSet()))
    }

    @Test fun `only the league that was moved up counts as chosen`() {
        val list = SportsCatalog.ordered(s0).filter { it.sport == Sport.FOOTBALL }
        val last = list.last()
        val up = generateSequence(s0) { s -> SportsCatalog.moveLeague(last, -1, SportsCatalog.ordered(s).filter { it.sport == Sport.FOOTBALL }, s) }.elementAt(5)
        assertEquals(setOf(last.id), SportsLeagueRow.mine(up, emptySet()))
        val first = list.first()
        val down = generateSequence(s0) { s -> SportsCatalog.moveLeague(first, 1, SportsCatalog.ordered(s).filter { it.sport == Sport.FOOTBALL }, s) }.elementAt(5)
        assertEquals(emptySet<String>(), SportsLeagueRow.mine(down, emptySet()))
    }

    @Test fun `turning a whole sport on is not a choice of leagues`() {
        val all = SportsCatalog.leagues.filter { it.sport == Sport.FOOTBALL }
        val on = SportsCatalog.setShown(all, true, emptySet(), SportsCatalog.setShown(all, false, emptySet(), s0))
        assertEquals(emptySet<String>(), SportsLeagueRow.mine(on, emptySet()))
    }
}
