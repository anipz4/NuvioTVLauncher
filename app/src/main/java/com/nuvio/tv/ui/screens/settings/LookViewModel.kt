package com.nuvio.tv.ui.screens.settings

import com.nuvio.tv.ui.components.PageCardChoices
import com.nuvio.tv.ui.components.OwnCards
import com.nuvio.tv.ui.components.CardPage
import com.nuvio.tv.data.local.LayoutPreferenceDataStore
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.core.apps.AppNameMode
import com.nuvio.tv.core.apps.AppNameModeStore
import com.nuvio.tv.core.apps.AppTileShape
import com.nuvio.tv.core.apps.AppTileShapeStore
import com.nuvio.tv.core.apps.AppsBackdropMode
import com.nuvio.tv.core.apps.AppsRowBackdropStore
import com.nuvio.tv.core.apps.AppsRowOrientation
import com.nuvio.tv.core.apps.AppsRowSize
import com.nuvio.tv.core.apps.InstalledAppsRepository
import com.nuvio.tv.data.local.LookReset
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.data.local.PlayerSettingsDataStore
import com.nuvio.tv.data.local.ThemeDataStore
import com.nuvio.tv.domain.model.AppFont
import com.nuvio.tv.domain.model.SettingsUiStyle
import com.nuvio.tv.domain.model.SkinPiece
import com.nuvio.tv.launcher.LauncherMenuLogo
import com.nuvio.tv.livetv.data.LiveTvPreferences
import com.nuvio.tv.livetv.model.LiveTvSettings
import com.nuvio.tv.mobile.BarStyle
import com.nuvio.tv.mobile.MobileAppBar
import com.nuvio.tv.ui.screens.home.HomeQuickTiles
import com.nuvio.tv.ui.screens.home.HomeSize
import com.nuvio.tv.ui.screens.home.HomeTopBarItem
import com.nuvio.tv.ui.screens.home.HomeTopBarOrder
import com.nuvio.tv.ui.screens.home.HomeWeather
import com.nuvio.tv.ui.screens.home.LauncherClockFormat
import com.nuvio.tv.ui.screens.home.LauncherClockVisibility
import com.nuvio.tv.youtube.YouTubeSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What Themes & Look's pieces read that no other settings page has, and how each goes back to how it came. */
@HiltViewModel
internal class LookViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val live: LiveTvPreferences,
    private val themes: ThemeDataStore,
    private val stored: LookReset,
    private val apps: InstalledAppsRepository,
    player: PlayerSettingsDataStore,
    private val cards: LayoutPreferenceDataStore,
) : ViewModel() {
    val liveSettings: StateFlow<LiveTvSettings> = live.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LiveTvSettings())
    val playerSettings: StateFlow<PlayerSettings> = player.playerSettings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlayerSettings())

    /** The pages with cards of their own ([PageCardChoices]). */
    val pageCards: StateFlow<String?> = cards.pageCards.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The page whose cards are being chosen. */
    var cardPage by mutableStateOf(CardPage.DISCOVER)

    /** nuTube's own card width; 0 follows Home. */
    var nuTubeCard by mutableIntStateOf(YouTubeSettings.cardSizeDp(context))
        private set

    fun setOwnCards(page: CardPage, own: OwnCards) {
        viewModelScope.launch { cards.editPageCards { PageCardChoices.with(it, page, own) } }
    }

    fun chooseNuTubeCard(width: Int) {
        nuTubeCard = width
        YouTubeSettings.setCardSizeDp(context, width)
    }

    fun updateLive(change: (LiveTvSettings) -> LiveTvSettings) {
        viewModelScope.launch { live.updateSettings(change) }
    }

    /** Puts [piece]'s settings back to how they came. What was typed or added (a city, a poster address, badge rules, a wallpaper) stays. */
    fun reset(piece: LookPiece) {
        viewModelScope.launch {
            FORGOTTEN[piece].orEmpty().forEach { (store, names) -> stored.forget(store, names) }
            when (piece) {
                LookPiece.SIDEBAR -> {
                    themes.setOwnSkin(null, SkinPiece.SIDEBAR)
                    live.updateSettings { it.copy(sideMenuLine = LiveTvSettings().sideMenuLine) }
                    LauncherMenuLogo.setShown(context, false)
                }
                LookPiece.MENU_BAR -> {
                    themes.setOwnSkin(null, SkinPiece.MENU_BAR)
                    MobileAppBar.setStyle(context, BarStyle.STANDARD)
                    MobileAppBar.set(context, true)
                }
                LookPiece.QUICK_SETTINGS -> {
                    themes.setOwnSkin(null, SkinPiece.QUICK_SETTINGS)
                    HomeTopBarOrder.set(context, HomeTopBarItem.entries)
                    HomeQuickTiles.get(context).hidden.forEach { HomeQuickTiles.setHidden(context, it, false) }
                    LauncherClockVisibility.Spot.entries.forEach { LauncherClockVisibility.setShown(context, it, !it.hiddenByStock) }
                    LauncherClockFormat.set(context, LauncherClockFormat.Mode.AUTO)
                    HomeWeather.setUnits(context, "auto")
                    HomeWeather.refresh(context)
                }
                LookPiece.APPS -> {
                    AppTileShapeStore.set(context, AppTileShape.CIRCLE)
                    AppTileShapeStore.set(context, AppTileShape.PILL, menu = true)
                    AppNameModeStore.set(context, AppNameMode.FOCUSED)
                    AppsRowSize.set(context, AppsRowSize.BALANCED)
                    AppsRowOrientation.set(context, AppsRowOrientation.LANDSCAPE)
                    AppsRowBackdropStore.setMode(context, AppsBackdropMode.GLOW)
                    apps.setIconPack(null)
                }
                LookPiece.SETTINGS -> {
                    themes.setOwnSkin(null, SkinPiece.SETTINGS)
                    themes.setSettingsUiStyle(SettingsUiStyle.CLASSIC)
                }
                LookPiece.LIVE_TV -> {
                    live.updateSettings { it.withStockLook() }
                    com.nuvio.tv.livetv.home.LiveTvLauncherRows.refresh(context, afterMs = 1_500)
                }
                LookPiece.TEXT -> {
                    themes.setFont(AppFont.INTER)
                    HomeSize.set(context, HomeSize())
                }
                LookPiece.POSTERS -> chooseNuTubeCard(0)
                LookPiece.PHONE, LookPiece.HOME, LookPiece.TITLE_PAGES, LookPiece.PLAYER, LookPiece.APP_ICON, LookPiece.SCREENSAVER -> Unit
            }
        }
    }
}

/** The stored settings of each piece, by store, that a reset forgets. */
private val FORGOTTEN: Map<LookPiece, Map<String, Set<String>>> = mapOf(
    LookPiece.SIDEBAR to mapOf(
        "layout_settings" to setOf(
            "modern_sidebar_enabled", "glass_sidepanel_enabled", "modern_sidebar_blur_enabled", "modern_sidebar_glass", "sidebar_collapsed_by_default"
        )
    ),
    LookPiece.HOME to mapOf(
        "layout_settings" to setOf(
            "selected_layout", "modern_hero_landing", "hero_landing_centred_row", "modern_hero_full_screen_backdrop", "home_background_mode",
            "classic_focus_gradient_enabled", "hero_section_enabled", "catalog_addon_name_enabled", "catalog_type_suffix_enabled", "home_imdb_ratings_visibility"
        )
    ),
    LookPiece.POSTERS to mapOf(
        "layout_settings" to setOf(
            "poster_card_width_dp", "poster_card_height_dp", "poster_card_corner_radius_dp", "page_cards", "modern_landscape_posters_enabled",
            "always_show_landscape_clearlogo", "show_library_badge", "poster_labels_enabled", "modern_poster_labels_enabled",
            "focused_poster_backdrop_expand_enabled", "focused_poster_backdrop_expand_delay_seconds", "continue_watching_card_style",
            "card_depth_enabled", "card_depth_edge_strength", "card_depth_sheen_strength", "card_depth_edge_coverage", "card_depth_posters_enabled",
            "card_depth_continue_watching_enabled", "card_depth_episode_cards_enabled", "card_depth_cast_enabled", "card_depth_trailers_enabled"
        )
    ),
    LookPiece.TITLE_PAGES to mapOf(
        "layout_settings" to setOf(
            "detail_background_mode", "episode_options_overlay_style", "detail_season_posters_enabled", "blur_unwatched_episodes", "detail_imdb_ratings_visibility"
        ),
        "stream_badge_settings" to setOf("show_file_size_badges", "show_addon_logo", "stream_badge_placement", "show_badges_in_player", "player_badge_source")
    ),
    LookPiece.PLAYER to mapOf(
        "player_settings" to setOf(
            "loading_overlay_enabled", "show_player_loading_status", "pause_overlay_enabled", "osd_clock_enabled",
            "subtitle_size", "subtitle_vertical_offset", "subtitle_bold", "subtitle_text_color", "subtitle_background_color", "subtitle_outline_enabled",
            "subtitle_outline_color", "subtitle_outline_width", "subtitle_hdr_style_enabled", "subtitle_hdr_text_color", "subtitle_hdr_brightness",
            "subtitle_hdr_dim_player_controls", "subtitle_font_id", "subtitle_background_radius", "subtitle_shadow_enabled", "subtitle_shadow_opacity",
            "subtitle_shadow_size", "subtitle_second_style", "subtitle_customize_ass"
        )
    )
)
