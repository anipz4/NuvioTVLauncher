package com.nuvio.tv.livetv.sports

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import org.json.JSONArray
import org.json.JSONObject

/**
 * Leagues that only our own sports backend has (backend/sports, "ours/shl"): it reads the league's site for everybody
 * and writes the season as ESPN writes its scoreboard, so nothing here depends on that site.
 */
internal object SportsOwnFeeds {
    const val PREFIX = "ours/"
    private const val FRESH_MS = 60_000L
    private const val DAY = 86_400_000L

    private val kept = SportsFeedCache()
    private val dayOf = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneId.of("America/New_York"))

    fun handles(path: String?): Boolean = path?.startsWith(PREFIX) == true

    private fun season(path: String, get: (String) -> String): JSONObject =
        kept.getOrLoad(path, FRESH_MS, FRESH_MS) { JSONObject(get(SportsBackend.URL + path.removePrefix(PREFIX) + ".json")) }

    private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull(::optJSONObject)

    private fun games(path: String, get: (String) -> String, keep: (JSONObject) -> Boolean): String =
        JSONObject().put("events", JSONArray(season(path, get).optJSONArray("events").objects().filter(keep))).toString()

    /** The games of the days [from] to [to] ("yyyyMMdd", as ESPN counts them; a month is "yyyyMM"). */
    fun scoreboard(path: String, from: String, to: String, get: (String) -> String): String = games(path, get) { game ->
        val day = runCatching { dayOf.format(Instant.parse(game.optString("date"))) }.getOrNull()
        day != null && day.take(from.length) >= from && day.take(to.length) <= to
    }

    /** The league's teams, in the shape of ESPN's teams list. */
    fun teams(path: String, get: (String) -> String): String {
        val teams = JSONArray(season(path, get).optJSONArray("teams").objects().map { JSONObject().put("team", it) })
        val league = JSONObject().put("teams", teams)
        return JSONObject().put("sports", JSONArray().put(JSONObject().put("leagues", JSONArray().put(league)))).toString()
    }

    /** A team's games from a few weeks back to a couple of months ahead. */
    fun teamSchedule(path: String, teamId: String, now: Long, get: (String) -> String): String = games(path, get) { game ->
        val start = runCatching { Instant.parse(game.optString("date")).toEpochMilli() }.getOrNull()
        start != null && start in now - 21 * DAY..now + 75 * DAY && game.optJSONArray("competitions").objects()
            .flatMap { it.optJSONArray("competitors").objects() }.any { it.optJSONObject("team")?.optString("id") == teamId }
    }
}
