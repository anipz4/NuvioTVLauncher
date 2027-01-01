package com.nuvio.tv.core.appsources

import com.nuvio.tv.core.network.SharedHttp
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject

/**
 * Asks JustWatch which of the installed services have a title, and for their links to it. No key is needed. It is
 * sent the title's name, the country and the services' codes, nothing about the person.
 */
internal object JustWatchOffers {
    private const val ADDRESS = "https://apis.justwatch.com/graphql"
    private val http by lazy { SharedHttp.builder().callTimeout(6, TimeUnit.SECONDS).build() }

    /** What [apps] offer for the film [imdbId], or for its episode when [season] and [episode] are given. */
    suspend fun find(
        imdbId: String, title: String, season: Int?, episode: Int?, country: String, apps: Map<StreamingService, String>
    ): List<AppOffer> {
        if (apps.isEmpty() || title.isBlank()) return emptyList()
        val series = season != null && episode != null
        val found = ask(SEARCH, country, apps) { put("title", title) } ?: return emptyList()
        val node = titleNode(found, imdbId, series) ?: return emptyList()
        if (season == null || episode == null) return offers(node, apps)
        val seasonId = seasonId(node, season) ?: return emptyList()
        val answer = ask(EPISODE, country, apps) { put("season", seasonId); put("skip", episode - 1) } ?: return emptyList()
        return episodeNode(answer, season, episode)?.let { offers(it, apps) }.orEmpty()
    }

    /** The result that is this very title: names alone would mix up remakes. */
    internal fun titleNode(answer: JSONObject, imdbId: String, series: Boolean): JSONObject? =
        answer.optJSONObject("data")?.optJSONObject("popularTitles")?.optJSONArray("edges").objects()
            .mapNotNull { it.optJSONObject("node") }
            .firstOrNull {
                it.optString("objectType") == (if (series) "SHOW" else "MOVIE") &&
                    it.optJSONObject("content")?.optJSONObject("externalIds")?.optString("imdbId") == imdbId
            }

    internal fun seasonId(show: JSONObject, season: Int): String? = show.optJSONArray("seasons").objects()
        .firstOrNull { it.optJSONObject("content")?.optInt("seasonNumber", -1) == season }?.optString("id")?.ifBlank { null }

    /** The episode asked for, or null when JustWatch's list skips a number and gave another one. */
    internal fun episodeNode(answer: JSONObject, season: Int, episode: Int): JSONObject? =
        answer.optJSONObject("data")?.optJSONObject("node")?.optJSONArray("episodes").objects().firstOrNull {
            val content = it.optJSONObject("content")
            content?.optInt("seasonNumber", -1) == season && content.optInt("episodeNumber", -1) == episode
        }

    /** The best offer of each app: included or free before renting, renting before buying. */
    internal fun offers(node: JSONObject, apps: Map<StreamingService, String>): List<AppOffer> =
        node.optJSONArray("offers").objects().mapNotNull { offer ->
            val code = offer.optJSONObject("package")?.optString("shortName")
            val (service, packageName) = apps.entries.firstOrNull { code in it.key.codes } ?: return@mapNotNull null
            val kind = OfferKind.entries.firstOrNull { it.code == offer.optString("monetizationType") } ?: return@mapNotNull null
            val url = offer.optString("standardWebURL").replaceFirst("http://", "https://")
            if (service.owns(url)) AppOffer(service, packageName, kind, url) else null
        }.sortedBy { it.kind }.distinctBy { it.service }

    private suspend fun ask(query: String, country: String, apps: Map<StreamingService, String>, more: JSONObject.() -> Unit): JSONObject? {
        val variables = JSONObject().put("country", country).put("services", JSONArray(apps.keys.flatMap { it.codes })).apply(more)
        val body = JSONObject().put("query", query).put("variables", variables).toString()
        val call = http.newCall(Request.Builder().url(ADDRESS).post(body.toRequestBody("application/json".toMediaType())).build())
        return suspendCancellableCoroutine { waiting ->
            waiting.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = waiting.resume(null)
                override fun onResponse(call: Call, response: Response) = waiting.resume(
                    runCatching { response.use { if (it.isSuccessful) JSONObject(it.body.string()) else null } }.getOrNull()
                )
            })
        }
    }

    private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull(::optJSONObject)

    private const val OFFERS = "offers(country: \$country, platform: WEB, filter: { packages: \$services }) { package { shortName } standardWebURL monetizationType }"

    private const val SEARCH = "query Find(\$title: String!, \$country: Country!, \$services: [String!]!) { " +
        "popularTitles(country: \$country, first: 20, filter: { searchQuery: \$title, packages: \$services }) { edges { node { objectType " +
        "content(country: \$country, language: \"en\") { externalIds { imdbId } } " +
        "... on Show { seasons { id content(country: \$country, language: \"en\") { seasonNumber } } } $OFFERS } } } }"

    private const val EPISODE = "query Episode(\$season: ID!, \$skip: Int!, \$country: Country!, \$services: [String!]!) { " +
        "node(id: \$season) { ... on Season { episodes(limit: 1, offset: \$skip) { " +
        "content(country: \$country, language: \"en\") { seasonNumber episodeNumber } $OFFERS } } } }"
}
