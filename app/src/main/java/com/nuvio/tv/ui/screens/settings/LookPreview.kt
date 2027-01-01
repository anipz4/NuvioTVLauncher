package com.nuvio.tv.ui.screens.settings

import com.nuvio.tv.ui.components.PageCardChoices
import com.nuvio.tv.ui.components.OwnCards
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.tv.domain.model.SkinPiece
import com.nuvio.tv.livetv.model.LiveTvSettings
import com.nuvio.tv.mobile.rememberIsMobileView
import com.nuvio.tv.ui.theme.SkinPreview

/** The [piece] as its settings make it, in the theme it wears: close up, and turned to what the setting changed last is about ([rememberLastChange]). */
@Composable
internal fun LookPreview(piece: LookPiece, layout: LayoutSettingsUiState, theme: ThemeSettingsUiState, live: LiveTvSettings, modifier: Modifier = Modifier) {
    if (piece == LookPiece.PHONE) return PhonePreview(theme, modifier)
    val phone = rememberIsMobileView()
    SkinPreview(if (piece == LookPiece.SETTINGS) theme.skinOf(SkinPiece.SETTINGS) else theme.launcherSkin) {
        when (piece) {
            LookPiece.PHONE -> Unit
            LookPiece.SIDEBAR -> SidebarPreview(theme.launcherSkin.shownName(), layout, theme, live, modifier)
            LookPiece.MENU_BAR -> MenuBarPreview(theme, modifier)
            LookPiece.QUICK_SETTINGS -> QuickSettingsPreview(theme, modifier)
            LookPiece.HOME -> HomePreview(layout, phone, modifier)
            LookPiece.POSTERS -> {
                val look = hiltViewModel<LookViewModel>()
                val own by look.pageCards.collectAsStateWithLifecycle()
                CardsPreview(layout, phone, modifier, PageCardsLook(look.cardPage, PageCardChoices.decode(own)[look.cardPage] ?: OwnCards(), look.nuTubeCard))
            }
            LookPiece.TITLE_PAGES -> {
                val badges by hiltViewModel<LayoutSettingsViewModel>().streamBadgeUiState.collectAsStateWithLifecycle()
                TitlePreview(layout, badges, phone, modifier)
            }
            LookPiece.APPS -> AppsPreview(modifier)
            LookPiece.SETTINGS -> SettingsPreview(theme, phone, modifier)
            LookPiece.LIVE_TV -> GuidePreview(live, phone, modifier)
            LookPiece.PLAYER -> {
                val player by hiltViewModel<LookViewModel>().playerSettings.collectAsStateWithLifecycle()
                PlayerPreview(player, phone, modifier)
            }
            LookPiece.TEXT -> TextPreview(theme.selectedFont.name, phone, modifier)
            LookPiece.APP_ICON -> {
                val icon by hiltViewModel<ThemeSettingsViewModel>().appIconState.collectAsStateWithLifecycle()
                IconPreview(icon, phone, modifier)
            }
            LookPiece.SCREENSAVER -> {
                val screensaver by hiltViewModel<AmbientModeSettingsViewModel>().uiState.collectAsStateWithLifecycle()
                ScreensaverPreview(screensaver.settings, phone, modifier)
            }
        }
    }
}
