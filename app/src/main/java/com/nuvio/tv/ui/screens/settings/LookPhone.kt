package com.nuvio.tv.ui.screens.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.SkinPiece
import com.nuvio.tv.mobile.MobileAppBar
import com.nuvio.tv.ui.theme.LocalPlainPalette
import com.nuvio.tv.ui.theme.SkinPreview
import com.nuvio.tv.ui.theme.ThemeColors

/** Themes & Look > Phone & Tablet, on a TV: the theme phones and tablets wear. */
@Composable
internal fun PhoneLookRows(state: ThemeSettingsUiState, onEvent: (ThemeSettingsEvent) -> Unit) {
    SameAsTvRow(state, onEvent)
    if (state.phoneSameAsTv) return
    var showBlack by remember { mutableStateOf(false) }
    InPhoneColors(state) { ThemeChoices(state, state.phoneLook, phone = true, onEvent = onEvent, forPhone = true) }
    SettingsActionRow(
        title = stringResource(R.string.look_black_background),
        subtitle = stringResource(R.string.look_black_about),
        value = stringResource(state.phoneLook.black.label),
        onClick = { showBlack = true }
    )
    if (showBlack) BlackBackgroundDialog(state.phoneLook.black, { onEvent(ThemeSettingsEvent.SelectBlackBackground(it, forPhone = true)) }) { showBlack = false }
}

/** Phones and tablets have the TV's theme, or one of their own. */
@Composable
internal fun SameAsTvRow(state: ThemeSettingsUiState, onEvent: (ThemeSettingsEvent) -> Unit) = SettingsToggleRow(
    title = stringResource(R.string.look_same_as_tv),
    subtitle = stringResource(R.string.look_same_as_tv_sub),
    checked = state.phoneSameAsTv,
    onToggle = { onEvent(ThemeSettingsEvent.SetPhoneSameAsTv(!state.phoneSameAsTv)) }
)

/** A phone in the theme phones wear. */
@Composable
internal fun PhonePreview(state: ThemeSettingsUiState, modifier: Modifier) = Box(modifier, contentAlignment = Alignment.TopCenter) {
    InPhoneColors(state) {
        SkinPreview(state.phoneLook.skin) {
            ThemeCloseUp(Modifier.fillMaxHeight(), HomeLook(phone = true, bar = MobileAppBar.style(LocalContext.current), ownSkins = listOfNotNull(state.phoneMenuBar?.let { SkinPiece.MENU_BAR to it }).toMap()))
        }
    }
}

/** The previews in [content] have the phones' accent color, not this device's. */
@Composable
private fun InPhoneColors(state: ThemeSettingsUiState, content: @Composable () -> Unit) {
    val look = state.phoneLook
    val palette = remember(look.accent, look.customColors) { ThemeColors.getColorPalette(look.accent, look.customColors) }
    CompositionLocalProvider(LocalPlainPalette provides palette, content = content)
}
