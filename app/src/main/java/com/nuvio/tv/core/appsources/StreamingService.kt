package com.nuvio.tv.core.appsources

import com.nuvio.tv.R
import java.net.URI

/**
 * A streaming app whose titles can be listed among a title's sources: its package names (the TV app first), JustWatch's
 * short codes for it, and the web addresses its links use. [country]: a broadcaster that only has its home catalogue.
 * The list of services was checked against Nuvio ReSeq's (GPL-3.0).
 */
internal enum class StreamingService(
    val label: String, val packages: List<String>, val codes: List<String>, private val hosts: List<String>, val country: String? = null
) {
    NETFLIX("Netflix", listOf("com.netflix.ninja", "com.netflix.mediaclient"), listOf("nfx", "nfa"), listOf("netflix.com")),
    PRIME_VIDEO(
        "Prime Video", listOf("com.amazon.amazonvideo.livingroom", "com.amazon.avod.thirdpartyclient"), listOf("prv", "amp"),
        listOf("primevideo.com", "amazon.com", "amazon.co.uk", "amazon.de", "amazon.com.au")
    ),
    DISNEY("Disney+", listOf("com.disney.disneyplus"), listOf("dnp"), listOf("disneyplus.com")),
    HBO_MAX("HBO Max", listOf("com.wbd.stream"), listOf("mxx"), listOf("max.com", "hbomax.com")),
    APPLE_TV("Apple TV", listOf("com.apple.atve.androidtv.appletv"), listOf("atp"), listOf("tv.apple.com")),
    PARAMOUNT("Paramount+", listOf("com.cbs.ott", "com.cbs.ca", "com.cbs.app"), listOf("pmp", "ppe", "ppp", "pba"), listOf("paramountplus.com")),
    HULU("Hulu", listOf("com.hulu.livingroomplus", "com.hulu.plus"), listOf("hlu"), listOf("hulu.com"), "US"),
    PEACOCK("Peacock", listOf("com.peacocktv.peacockandroid", "com.peacock.peacockfiretv"), listOf("pct", "pcp"), listOf("peacocktv.com"), "US"),
    TUBI("Tubi", listOf("com.tubitv", "com.tubitv.ott.tubi"), listOf("tbv"), listOf("tubitv.com")),
    PLUTO("Pluto TV", listOf("tv.pluto.android"), listOf("ptv"), listOf("pluto.tv"));

    /** Whether [url] is a safe link to this service, and to nothing else. */
    fun owns(url: String): Boolean = runCatching {
        val link = URI(url)
        val host = link.host?.lowercase() ?: return false
        link.scheme == "https" && link.userInfo == null && link.port == -1 && hosts.any { host == it || host.endsWith(".$it") }
    }.getOrDefault(false)
}

/** What watching costs: JustWatch's word for it, and ours. The first ones need no extra payment, so they are listed first. */
internal enum class OfferKind(val code: String, val text: Int) {
    SUBSCRIPTION("FLATRATE", R.string.app_sources_subscription),
    FREE("FREE", R.string.app_sources_free),
    FREE_WITH_ADS("ADS", R.string.app_sources_free_with_ads),
    RENT("RENT", R.string.app_sources_rent),
    BUY("BUY", R.string.app_sources_buy)
}

/** One installed app that has the title: where its link opens it. */
internal data class AppOffer(val service: StreamingService, val packageName: String, val kind: OfferKind, val url: String)

/** The services with an app among [installed] packages, each with the package to open. */
internal fun installedServices(installed: Set<String>): Map<StreamingService, String> =
    StreamingService.entries.mapNotNull { service -> service.packages.firstOrNull { it in installed }?.let { service to it } }.toMap()
