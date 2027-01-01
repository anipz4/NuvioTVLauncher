package com.nuvio.tv.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.AppSkin
import com.nuvio.tv.domain.model.AppTheme
import com.nuvio.tv.domain.model.BlackBackground
import com.nuvio.tv.domain.model.ThemeChoice
import com.nuvio.tv.ui.screens.detail.requestFocusAfterFrames
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.theme.SkinPreview

/**
 * The themes as pictures (of a [phone] where that is held) and the accent colors, with [look]'s ticked. [forPhone]: a pick is
 * for phones and tablets, not this device. [inUse] lands on the theme in use, and [onShown] runs once the rows stand on it.
 */
@Composable
internal fun ThemeChoices(
    state: ThemeSettingsUiState,
    look: LookChoice,
    phone: Boolean,
    onEvent: (ThemeSettingsEvent) -> Unit,
    forPhone: Boolean = false,
    inUse: FocusRequester? = null,
    onShown: suspend () -> Unit = {}
) {
    var showCustom by remember(state.customThemeGradientEnabled) { mutableStateOf(false) }
    var restoreCustom by remember { mutableStateOf(false) }
    val firstColor = remember { FocusRequester() }
    val customColor = remember { FocusRequester() }
    LaunchedEffect(showCustom, state.availableThemes) {
        if (AppTheme.CUSTOM !in state.availableThemes) {
            val wasEditing = showCustom
            showCustom = false
            restoreCustom = false
            if (wasEditing) firstColor.requestFocusAfterFrames()
        } else if (!showCustom && restoreCustom) {
            restoreCustom = false
            customColor.requestFocusAfterFrames()
        }
    }

    val skinRow = rememberLazyListState()
    val colorRow = rememberLazyListState()
    // The themes in use as the page opens: scrolled to, and the theme's picture is where focus lands.
    var initialSkin by remember { mutableStateOf<String?>(null) }
    val skins: List<ThemeChoice> = AppSkin.entries + state.myThemes
    val peek = with(LocalDensity.current) { NuvioTheme.spacing.xxl.roundToPx() } // Clear of the row's faded edge
    LaunchedEffect(state.themesLoaded) {
        if (!state.themesLoaded || initialSkin != null) return@LaunchedEffect
        initialSkin = look.skin.key
        colorRow.scrollToItem(state.availableThemes.indexOf(look.accent).coerceAtLeast(0), -peek)
        skinRow.scrollToItem(skins.indexOfFirst { it.key == initialSkin }.coerceAtLeast(0), -peek)
        onShown()
    }

    val window = phone && !forPhone // On the phone itself: one picture big enough to see what differs, and the themes small under it
    if (window) SkinPreview(look.skin) { ThemeWindow(Modifier.widthIn(max = 440.dp).fillMaxWidth()) }
    ChoiceRow(skinRow, Modifier.settingsSearchTarget(stringResource(R.string.appearance_launcher_theme), enabled = true), firstOf(skins.size)) { first ->
        itemsIndexed(skins, key = { _, skin -> skin.key }) { i, skin ->
            ThemePicture(
                skin = skin,
                phone = phone,
                small = window,
                isSelected = skin.key == look.skin.key,
                onClick = { onEvent(ThemeSettingsEvent.SelectLauncherSkin(skin, forPhone)) },
                modifier = Modifier
                    .then(if (i == 0) Modifier.focusRequester(first) else Modifier)
                    .then(if (skin.key == initialSkin && inUse != null) Modifier.focusRequester(inUse) else Modifier)
            )
        }
    }
    look.skin.about?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = NuvioTheme.colors.TextSecondary) }
    SettingsSectionLabel(stringResource(R.string.appearance_color_theme))
    ChoiceRow(colorRow, Modifier.settingsSearchTarget(stringResource(R.string.appearance_color_theme), enabled = true), firstColor) { first ->
        itemsIndexed(items = state.availableThemes, key = { _, theme -> theme.name }) { i, theme ->
            ThemeSwatchChip(
                theme = theme,
                customColors = look.customColors,
                isSelected = theme == look.accent,
                onClick = {
                    if (theme == AppTheme.CUSTOM) {
                        restoreCustom = true
                        showCustom = true
                    } else {
                        onEvent(ThemeSettingsEvent.SelectTheme(theme, forPhone))
                    }
                },
                modifier = Modifier
                    .then(if (i == 0) Modifier.focusRequester(first) else Modifier)
                    .then(if (theme == AppTheme.CUSTOM) Modifier.focusRequester(customColor) else Modifier)
            )
        }
    }

    if (showCustom && AppTheme.CUSTOM in state.availableThemes) CustomThemeDialog(
        initialColors = look.customColors,
        allowGradient = state.customThemeGradientEnabled,
        onSave = { colors ->
            onEvent(ThemeSettingsEvent.SaveCustomTheme(colors, forPhone))
            showCustom = false
        },
        onDismiss = { showCustom = false }
    )
}

/** Add or Make a Theme, with how many were ([count]). */
@Composable
internal fun AddThemeRow(count: Int) {
    var showMyThemes by remember { mutableStateOf(false) }
    SettingsActionRow(
        title = stringResource(R.string.my_themes_add),
        subtitle = null,
        value = count.takeIf { it > 0 }?.toString(),
        onClick = { showMyThemes = true }
    )
    if (showMyThemes) MyThemesDialog(onDismiss = { showMyThemes = false })
}

/** Off, Pages or Everything. */
@Composable
internal fun BlackBackgroundDialog(selected: BlackBackground, onSelected: (BlackBackground) -> Unit, onDismiss: () -> Unit) = SettingsSingleChoiceDialog(
    title = stringResource(R.string.look_black_background),
    subtitle = stringResource(R.string.look_black_about),
    options = BlackBackground.entries.map { SettingsPickerOption(it, stringResource(it.label), it.about?.let { about -> stringResource(about) }) },
    selectedValue = selected,
    onOptionSelected = {
        onSelected(it)
        onDismiss()
    },
    onDismiss = onDismiss
)

@Composable
private fun firstOf(count: Int): FocusRequester = remember(count) { FocusRequester() }

/** Choices side by side, with arrows where there are more. */
@Composable
private fun ChoiceRow(state: LazyListState, modifier: Modifier, first: FocusRequester, content: LazyListScope.(FocusRequester) -> Unit) {
    Box(modifier = Modifier.fillMaxWidth()) {
        LazyRow(
            state = state,
            modifier = modifier.fillMaxWidth().settingsOptionRow(first).settingsRowArrowRoom(state),
            contentPadding = PaddingValues(top = NuvioTheme.spacing.sm, end = NuvioTheme.spacing.sm, bottom = NuvioTheme.spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)
        ) { content(first) }
        SettingsHorizontalScrollIndicators(state = state)
    }
}

internal val BlackBackground.label: Int
    get() = when (this) {
        BlackBackground.OFF -> R.string.mui7_off
        BlackBackground.PAGES -> R.string.iptv_side_menu_pages
        BlackBackground.EVERYTHING -> R.string.muisearch_everything
    }

private val BlackBackground.about: Int?
    get() = when (this) {
        BlackBackground.OFF -> null
        BlackBackground.PAGES -> R.string.appearance_amoled_mode_subtitle
        BlackBackground.EVERYTHING -> R.string.appearance_amoled_surfaces_mode_subtitle
    }

/** What sets a theme of ours apart, in a few words. */
private val ThemeChoice.about: Int?
    get() = when (this) {
        AppSkin.CLASSIC -> R.string.look_about_classic
        AppSkin.GLASS -> R.string.look_about_glass
        AppSkin.MATERIAL -> R.string.look_about_material
        else -> null
    }

/** A theme to pick: what it changes, drawn in it, its name and a tick on the one in use. */
@Composable
private fun ThemePicture(skin: ThemeChoice, phone: Boolean, small: Boolean, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val name = skin.shownName()
    PictureChoice(name, isSelected, onClick, modifier, Modifier.width(if (small) 88.dp else if (phone) 112.dp else 168.dp)) {
        SkinPreview(skin) { if (small) ThemeThumb(Modifier.fillMaxWidth()) else ThemeCloseUp(Modifier.fillMaxWidth(), HomeLook(phone = phone)) }
    }
}
