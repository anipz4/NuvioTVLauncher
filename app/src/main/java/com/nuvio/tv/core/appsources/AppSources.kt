package com.nuvio.tv.core.appsources

import android.content.Context
import android.content.res.Resources
import com.nuvio.tv.R
import com.nuvio.tv.core.apps.InstalledAppsRepository
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.core.util.withAppLocale
import com.nuvio.tv.data.local.PlayerSettingsDataStore
import com.nuvio.tv.domain.model.AddonStreams
import com.nuvio.tv.domain.model.Stream
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** The film or episode whose source page is open. */
internal data class AppSourceTitle(val videoId: String, val type: String, val name: String, val season: Int?, val episode: Int?)

/**
 * The streaming apps on this device as sources of a title, the way Nuvio ReSeq (GPL-3.0) lists them: a group of their
 * own after every other source, never played by itself. Picking one opens the title in its app.
 */
@Singleton
internal class AppSources @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apps: InstalledAppsRepository,
    private val tmdb: TmdbService,
    private val settings: PlayerSettingsDataStore
) {
    /** The services on this device that may be asked for. Apps hidden from the Apps page are left out. */
    private val services: Flow<Map<StreamingService, String>> = combine(
        apps.apps.map { list -> installedServices(list.filterNot { it.hiddenOnPage }.mapTo(HashSet()) { it.packageName }) },
        settings.playerSettings.map { it.appSources }.distinctUntilChanged()
    ) { installed, on -> if (on) installed else emptyMap() }

    /** Whether any title could be offered by an app here: then Play works with no add-on installed. */
    val ready: Flow<Boolean> = services.map { it.isNotEmpty() }.distinctUntilChanged()

    /** The apps that have [title], or null when none does. */
    suspend fun find(title: AppSourceTitle): AddonStreams? {
        val series = title.type == "series"
        if (!series && title.type != "movie" || series && (title.season == null || title.episode == null)) return null
        // The device's own region: the app's language can be one of another country.
        val country = Resources.getSystem().configuration.locales[0].country.uppercase()
        val here = services.first().filterKeys { it.country == null || it.country == country }
        if (here.isEmpty() || !country.matches(COUNTRY)) return null
        val imdbId = imdbId(title) ?: return null
        val offers = JustWatchOffers.find(imdbId, title.name, title.season.takeIf { series }, title.episode.takeIf { series }, country, here)
        val texts = context.withAppLocale()
        return offers.takeIf { it.isNotEmpty() }?.let { found -> AddonStreams(GROUP_NAME, null, found.map { source(it, title, texts) }) }
    }

    private fun source(offer: AppOffer, title: AppSourceTitle, texts: Context) = Stream(
        name = texts.getString(R.string.app_sources_watch_on, offer.service.label) + " · " + texts.getString(offer.kind.text),
        title = null,
        description = if (title.type == "series") texts.getString(R.string.app_sources_check_episode, title.season, title.episode) else null,
        url = null, ytId = null, infoHash = null, fileIdx = null, externalUrl = offer.url, behaviorHints = null,
        addonName = GROUP_NAME,
        addonLogo = runCatching { context.packageManager.getApplicationInfo(offer.packageName, 0).icon }.getOrNull()
            ?.takeIf { it != 0 }?.let { "android.resource://${offer.packageName}/$it" }
    )

    private suspend fun imdbId(title: AppSourceTitle): String? {
        title.videoId.substringBefore(':').takeIf { it.startsWith("tt") }?.let { return it }
        return tmdb.ensureTmdbId(title.videoId, title.type)?.toIntOrNull()?.let { tmdb.tmdbToImdb(it, title.type) }
    }

    /** Opens [link] in its app; failing that, the app's search for [name], or just the app. */
    suspend fun open(link: String, name: String): Boolean {
        val packageName = services.first().entries.firstOrNull { it.key.owns(link) }?.value ?: return false
        return apps.openLink(packageName, link, name)
    }

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Access {
        fun appSources(): AppSources
    }

    companion object {
        /** The group's name wherever sources are compared, the same in every language ([com.nuvio.tv.livetv.ondemand.shownSourceName] translates it). */
        const val GROUP_NAME = "Streaming Apps"
        private val COUNTRY = Regex("[A-Z]{2}")

        fun of(context: Context): AppSources = EntryPointAccessors.fromApplication(context.applicationContext, Access::class.java).appSources()
    }
}
