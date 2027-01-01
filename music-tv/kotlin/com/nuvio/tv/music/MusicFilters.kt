/*
 * Nuvio One by zoga2o3-ops and contributors. Original source and history
 * https://github.com/zoga2o3-ops/Nuvio-One/blob/54951ad0aca957299fea1d38f13b76e08097ff60/app/src/main/java/com/nuvio/tv/music/MusicFilters.kt
 * Adapted for Nuvio + IPTV on 2026-12-16. See MEDIA_CREDITS.md.
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.nuvio.tv.music

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis

/**
 * Track/artist helpers shared by the Music curator, the listening history and the
 * recommendation UI. Ported from the desktop MusicRecommendations.kt so both apps
 * agree on what is a real song, what is a variant, and when two uploads are the
 * same recording.
 */
internal object MusicFilters {
    private val NON_WORD = Regex("[^\\p{L}\\p{N}]+")
    private val SPACES = Regex("\\s+")
    private val BRACKETS = Regex("\\([^)]*\\)|\\[[^]]*]")
    private val ANY_BRACKETS = Regex("[\\[(][^)\\]]*[)\\]]")
    private val ARTIST_SEPARATOR = Regex("\\s*(?:,|&|\\bfeat\\.?|\\bft\\.?|\\band\\b)\\s*", RegexOption.IGNORE_CASE)
    private val DASH = Regex("^\\s*(.+?)\\s+[-–—]\\s+(.+)$")
    private val FEATURING = Regex("\\s+(?:ft\\.?|feat\\.?|featuring)\\s.*$", RegexOption.IGNORE_CASE)
    private val QUOTES = Regex("[\"'’‘“”`]")

    /**
     * True for a video the music curator should never recommend: covers, karaoke,
     * sped-up/nightcore edits, lessons, compilations and the like.
     */
    fun isVariant(title: String): Boolean =
        variantWords.containsMatchIn(title)

    /** Interviews, reactions, podcasts, tutorials and other non-music uploads. */
    fun looksLikeTalk(title: String): Boolean =
        talkWords.containsMatchIn(title)

    /**
     * Any of [words] as a whole word, so "Discovery" is not a cover and "Preview" is not a review. Made once, like every
     * pattern here: Android takes about a millisecond to make one, and a big library has thousands of titles.
     */
    private fun anyWord(vararg words: String) = Regex(
        "(^|[^\\p{L}\\p{N}])(?:${words.joinToString("|") { Regex.escape(it) }})([^\\p{L}\\p{N}]|$)",
        RegexOption.IGNORE_CASE
    )

    /**
     * True when two results are the same song under different uploads. Artist names
     * are deliberately not part of this: lyric channels and re-uploads credit
     * different authors. Single-word titles fall back to artist + title.
     */
    fun sameSong(left: Song, right: Song): Boolean {
        val a = significantTitleTokens(left.title)
        val b = significantTitleTokens(right.title)
        if (a.size < 2 || b.size < 2) return songKey(left) == songKey(right)
        val shared = a.count { it in b }
        return shared.toDouble() / minOf(a.size, b.size) >= 0.6
    }

    fun songKey(song: Song): String {
        val tokens = significantTitleTokens(song.title)
        val titleKey = if (tokens.isEmpty()) {
            song.title.lowercase().replace(NON_WORD, " ").trim()
        } else {
            tokens.sorted().joinToString(" ")
        }
        if (titleKey.isBlank()) return ""
        val artist = normalizeArtistName(song.artist)
        return if (tokens.size >= 2) titleKey else "$artist|$titleKey"
    }

    /** Title words that identify the song, ignoring decorations and stop words. */
    fun significantTitleTokens(title: String): Set<String> =
        title.lowercase()
            .replace(BRACKETS, " ")
            .replace(NON_WORD, " ")
            .split(' ')
            .filter { it.length >= 3 && it !in titleStopWords }
            .toSet()

    /** A YouTube Music/catalogue track; local files cannot seed a YouTube radio. */
    fun Song.isYouTubeTrack(): Boolean =
        videoId.isNotBlank() &&
            localUri == null &&
            !videoId.startsWith("local:") &&
            !videoId.startsWith("webdav:") &&
            !videoId.startsWith("navidrome:") &&
            !videoId.startsWith(MusicEmbyStore.PREFIX)

    /**
     * A track the curator may put on a personal shelf. Live/Shorts are not in the
     * TV model, so the duration and title checks carry that weight here.
     */
    fun Song.isUsable(): Boolean {
        if (!isYouTubeTrack()) return false
        if (isVariant(title) || looksLikeTalk(title)) return false
        val duration = durationMillis()
        return duration == 0L || duration in 45_000L..900_000L
    }

    fun cleanArtistName(author: String?): String {
        var value = author.orEmpty().substringBefore(" • ").trim()
        if (value.isBlank()) return ""
        if (value.endsWith("VEVO", ignoreCase = true) && value.length > 4) {
            value = value.dropLast(4).trim()
        }
        var changed = true
        while (changed) {
            changed = false
            for (suffix in artistSuffixes) {
                if (value.endsWith(suffix)) {
                    value = value.removeSuffix(suffix).trim()
                    changed = true
                }
            }
        }
        return value.ifBlank { author.orEmpty().substringBefore(" • ").trim() }
    }

    /** Artist matching key: lowercase, channel suffixes removed, punctuation folded. */
    fun normalizeArtistName(author: String?): String {
        var value = author.orEmpty().substringBefore(" • ").lowercase().trim()
        if (value.isBlank()) return ""
        value = value.removeSuffix(" - topic").removeSuffix(" topic").trim()
        if (value.endsWith("vevo")) value = value.removeSuffix("vevo").trim()
        value = value.removeSuffix(" official")
            .removeSuffix(" official audio")
            .removeSuffix(" official video")
            .trim()
        value = value.replace(NON_WORD, " ").replace(SPACES, " ").trim()
        return if (value in ignoredArtists) "" else value
    }

    /** Splits a byline like "A, B & C feat. D" into separate artist names. */
    fun splitArtistNames(byline: String?): List<String> {
        val clean = byline?.substringBefore(" • ")?.trim().orEmpty()
        if (clean.isBlank()) return emptyList()
        return clean.split(ARTIST_SEPARATOR)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
    }

    /** Removes the "(Official Video)" and "Artist - " decoration from a song title. */
    fun cleanSongTitle(title: String, artist: String?): String {
        var text = title
        if (artist != null) {
            val dash = DASH.find(text)
            if (dash != null) {
                val left = normalizeArtistName(dash.groupValues[1])
                val wanted = normalizeArtistName(artist)
                if (left.contains(wanted) || wanted.contains(left)) {
                    text = dash.groupValues[2]
                }
            }
        }
        text = text.replace(ANY_BRACKETS, " ")
        text = text.replace(FEATURING, "")
        text = text.replace(QUOTES, "")
        return text.replace(SPACES, " ").trim()
    }

    private val variantWords = anyWord(
        "cover", "karaoke", "instrumental", "nightcore", "slowed", "reverb",
        "8d audio", "sped up", "tribute", "made famous", "in the style of",
        "backing track", "live at", "live from", "live on", "remix",
        "choreography", "dance studio", "guitar lesson", "how to play",
        "tiktok", "fortnite", "mashup", "nonstop", "medley", "compilation",
        "party mix", "mega mix", "dj mix", "playlist"
    )

    private val talkWords = anyWord(
        "interview", "reaction", "podcast", "behind the scenes", "making of",
        "tutorial", "unboxing", "review", "trailer", "teaser", "performs",
        "late late show", "homefest", "choreography", "dance studio",
        "guitar lesson", "how to play"
    )

    private val artistSuffixes = listOf(
        " - Topic", " - topic", " VEVO", " vevo", " Official", " official",
        " Official Audio", " Official Video", " - Official"
    )

    private val ignoredArtists = setOf(
        "unknown artist", "music", "youtube music", "various artists", "vevo"
    )

    private val titleStopWords = setOf(
        "the", "a", "an", "and", "or", "of", "to", "in", "on", "for", "with", "from",
        "official", "video", "audio", "lyrics", "lyric", "music", "feat", "ft",
        "remix", "version", "edit", "hd", "hq", "visualizer", "visualiser",
        "topic", "live", "performance", "full", "album", "explicit", "remaster",
        "remastered", "legendado", "traducao", "tradução", "clipe", "oficial"
    )
}
