package com.nuvio.tv.livetv.mui

import com.nuvio.tv.livetv.sports.League
import com.nuvio.tv.livetv.sports.Sport
import java.util.Locale

/** Countries the names of these leagues only give as an adjective ("Croatian Cup"), or spell their own way. */
private val ADJECTIVES = mapOf(
    "icelandic" to "is", "croatian" to "hr", "belarusian" to "by", "bulgarian" to "bg", "austrian" to "at", "swiss" to "ch",
    "slovak" to "sk", "macedonian" to "mk", "turkish" to "tr", "czech" to "cz", "welsh" to "gb", "irish" to "gb",
    "bosnia-herzegovina" to "ba",
)

/** The country a name begins with, before the rest of it: "Premier League" alone is England's and "Ligue 1" France's, also in "Egypt Premier League". */
private fun flagOf(name: String): String? {
    val words = name.split(' ')
    return ((1..minOf(3, words.size - 1)).map { words.take(it).joinToString(" ") } + name)
        .firstNotNullOfOrNull { part -> MuiFlags.detect(part)?.takeIf { it != MuiFlags.GLOBE } }
}

/**
 * The country of a football league that comes with the data (its id says nothing), from its names: "Poland Ekstraklasa".
 * [known]: the countries the built-in leagues have, so both end up in one part of the page. Null when no name says it.
 */
internal fun dataLeagueCountry(l: League, known: Map<String, Pair<String, String>>): LeagueOrigin? {
    if (l.sport != Sport.FOOTBALL || !l.id.startsWith("tsdb/")) return null
    // The country is in the longer names; the short one ("Premier League", "1. CFL") could be read as another one's.
    val code = (l.guideWords + l.name).distinct().sortedByDescending { it.length }.firstNotNullOfOrNull { name ->
        ADJECTIVES[name.substringBefore(' ').lowercase(Locale.ROOT)] ?: flagOf(name)
    } ?: return null
    known.entries.firstOrNull { it.value.second == code }?.let { (key, country) -> return LeagueOrigin(key, country.first, code) }
    return LeagueOrigin("data-$code", Locale("", code).getDisplayCountry(Locale.ENGLISH), code)
}
