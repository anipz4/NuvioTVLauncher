package com.nuvio.tv.livetv.sports

/** The row is filled up to this many with the usual leagues when fewer are yours or play that day. */
internal const val LEAGUE_ROW_MIN = 7

/** More than this many switched on by hand is "Turn all on", not a choice of leagues. */
private const val MOST_PICKED = 30

/** The leagues of the Football page's row; the rest are behind its See All. */
internal object SportsLeagueRow {
    /**
     * [leagues] (one sport's, in your order) cut down to the row: the [mine] ones first, games or not, then every one
     * [withGames] that day. When that is fewer than [LEAGUE_ROW_MIN], the next ones in order fill it up.
     */
    fun of(leagues: List<League>, mine: Set<String>, withGames: Set<String>): List<League> {
        val (yours, others) = leagues.partition { it.id in mine }
        val (playing, rest) = others.partition { it.id in withGames }
        val row = yours + playing
        return row + rest.take((LEAGUE_ROW_MIN - row.size).coerceAtLeast(0))
    }

    /** Your leagues: [followed], switched on by hand (see [SportsCatalog.toggleShown]) or moved up in Edit League List. */
    fun mine(s: SportsSettings, followed: Set<String>): Set<String> {
        val picked = s.hiddenLeagues.mapNotNull { id -> id.takeIf { it.startsWith("+") }?.drop(1) }
        return followed + picked.takeIf { it.size <= MOST_PICKED }.orEmpty() + movedUp(s)
    }

    /**
     * The leagues you moved up. Moving one saves its whole sport's order, so the saved order is compared with the usual
     * one: the longest run still in the usual order wasn't touched, and of the others those now higher were moved up.
     */
    private fun movedUp(s: SportsSettings): Set<String> {
        if (s.leagueOrder.isEmpty()) return emptySet()
        val saved = s.leagueOrder.toHashSet()
        val usual = SportsCatalog.ordered(s.copy(leagueOrder = emptyList())).filter { it.id in saved }.groupBy { it.sport }
        return usual.values.flatMapTo(HashSet()) { list ->
            val place = list.withIndex().associate { (i, l) -> l.id to i }
            val now = s.leagueOrder.filter { it in place }
            val untouched = longestRising(now.map { place.getValue(it) })
            now.filterIndexed { i, id -> place.getValue(id).let { it !in untouched && i < it } }
        }
    }

    /** The values of the longest rising run through [values] (all different), gaps allowed. */
    private fun longestRising(values: List<Int>): Set<Int> {
        val length = IntArray(values.size) { 1 }
        val before = IntArray(values.size) { -1 }
        for (i in values.indices) for (j in 0 until i) {
            if (values[j] < values[i] && length[j] + 1 > length[i]) { length[i] = length[j] + 1; before[i] = j }
        }
        var at = length.indices.maxByOrNull { length[it] } ?: return emptySet()
        val run = HashSet<Int>()
        while (at >= 0) { run += values[at]; at = before[at] }
        return run
    }
}
