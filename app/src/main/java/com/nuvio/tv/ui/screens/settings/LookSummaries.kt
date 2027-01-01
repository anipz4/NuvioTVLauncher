package com.nuvio.tv.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.tv.R
import com.nuvio.tv.data.local.SubtitleStyleSettings
import com.nuvio.tv.domain.model.BackgroundMode
import com.nuvio.tv.domain.model.HomeLayout
import com.nuvio.tv.domain.model.SkinPiece
import com.nuvio.tv.domain.model.ThemeChoice
import com.nuvio.tv.mobile.MobileAppBar
import com.nuvio.tv.mobile.rememberIsMobileView
import com.nuvio.tv.mobile.rememberIsPhoneDevice
import com.nuvio.tv.core.apps.rememberAppTileShape
import com.nuvio.tv.ui.screens.home.HomeSize

/** What is chosen now in each piece, for the line under its name on Themes & Look. */
@Composable
internal fun lookSummaries(theme: ThemeSettingsUiState): @Composable (LookPiece) -> String {
    val layout by hiltViewModel<LayoutSettingsViewModel>().uiState.collectAsStateWithLifecycle()
    val look = hiltViewModel<LookViewModel>()
    val live by look.liveSettings.collectAsStateWithLifecycle()
    val player by look.playerSettings.collectAsStateWithLifecycle()
    val icon by hiltViewModel<ThemeSettingsViewModel>().appIconState.collectAsStateWithLifecycle()
    val screensaver by hiltViewModel<AmbientModeSettingsViewModel>().uiState.collectAsStateWithLifecycle()
    return { piece ->
        when (piece) {
            LookPiece.PHONE -> if (theme.phoneSameAsTv) stringResource(R.string.look_same_as_tv) else theme.phoneLook.skin.shownName()
            LookPiece.SIDEBAR -> stringResource(if (layout.modernSidebarEnabled || rememberIsPhoneDevice()) R.string.look_modern else R.string.theme_classic).and(theme.ownSkins[SkinPiece.SIDEBAR])
            LookPiece.MENU_BAR -> stringResource(MobileAppBar.style(LocalContext.current).label).and(theme.ownSkins[SkinPiece.MENU_BAR])
            LookPiece.QUICK_SETTINGS -> theme.ownSkins[SkinPiece.QUICK_SETTINGS].nameOrSame()
            LookPiece.HOME -> stringResource(
                when (layout.selectedLayout) {
                    HomeLayout.MODERN -> R.string.layout_modern
                    HomeLayout.GRID -> R.string.layout_grid
                    HomeLayout.CLASSIC -> R.string.layout_classic
                }
            )
            LookPiece.POSTERS -> listOfNotNull(
                posterWidths().firstOrNull { it.value == layout.posterCardWidthDp }?.label,
                posterCorners().firstOrNull { it.value == layout.posterCardCornerRadiusDp }?.label
            ).joinToString(" · ").ifEmpty { stringResource(R.string.theme_color_custom) }
            LookPiece.TITLE_PAGES -> stringResource(
                when (layout.detailBackgroundMode) {
                    BackgroundMode.NORMAL -> R.string.layout_background_mode_normal
                    BackgroundMode.CINEMATIC -> R.string.layout_background_mode_cinematic
                    BackgroundMode.DOMINANT_COLOR -> R.string.layout_background_mode_dominant_color
                }
            )
            LookPiece.APPS -> rememberAppTileShape().label()
            LookPiece.SETTINGS -> theme.ownSkins[SkinPiece.SETTINGS].nameOrSame()
            LookPiece.LIVE_TV -> guideDarknessLabel(live.guideInfoBackground)
            LookPiece.PLAYER -> stringResource(if (player.subtitleStyle.looksStock()) R.string.settings_style_classic else R.string.theme_color_custom)
            LookPiece.TEXT ->
                if (rememberIsMobileView()) theme.selectedFont.displayName
                else theme.selectedFont.displayName + " · " + stringResource(R.string.launcher_settings_percent, HomeSize.remembered().interfacePercent)
            LookPiece.APP_ICON -> icon.selected.localizedName()
            LookPiece.SCREENSAVER -> stringResource(if (screensaver.settings.enabled) R.string.mui7_on else R.string.mui7_off)
        }
    }
}

/** This and, after it, the theme a piece has of its [own]. */
@Composable
private fun String.and(own: ThemeChoice?): String = if (own == null) this else this + " · " + own.shownName()

/** Subtitles drawn as they came, whatever is chosen about their languages. */
private fun SubtitleStyleSettings.looksStock(): Boolean = this == SubtitleStyleSettings(
    preferredLanguage = preferredLanguage,
    isPreferredLanguageSystemDefault = isPreferredLanguageSystemDefault,
    secondaryPreferredLanguage = secondaryPreferredLanguage,
    useForcedSubtitles = useForcedSubtitles,
    showOnlyPreferredLanguages = showOnlyPreferredLanguages,
    stripSdh = stripSdh
)
