package com.nuvio.tv.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R
import com.nuvio.tv.core.performance.PerformanceMode
import com.nuvio.tv.domain.model.AppSkin
import com.nuvio.tv.domain.model.SidebarGlass
import com.nuvio.tv.domain.model.SkinPiece
import com.nuvio.tv.domain.model.ThemeChoice
import com.nuvio.tv.mobile.rememberMenuBlurs
import com.nuvio.tv.ui.theme.LocalPlainPalette
import com.nuvio.tv.ui.theme.NuvioSkins

/** Its name, or for none "Same as Main Theme". */
@Composable
internal fun ThemeChoice?.nameOrSame(): String = this?.shownName() ?: stringResource(R.string.look_same_as_theme)

/** The theme of [piece]: the main one, or one of its own. */
@Composable
internal fun PieceThemeRow(
    piece: SkinPiece,
    theme: ThemeSettingsUiState,
    onEvent: (ThemeSettingsEvent) -> Unit,
    title: String = stringResource(R.string.look_theme),
    subtitle: String? = null
) = ThemeRow(
    title, subtitle, theme.ownSkins[piece], (listOf(null) + AppSkin.entries + theme.myThemes).map { ThemeOption(it) }
) { onEvent(ThemeSettingsEvent.SelectOwnSkin(piece, it)) }

/**
 * The sidebar's theme. Where Classic's can be glass, that is part of the choice: its dark glass looks as the Glass theme's
 * does, so the list has Glass, Light Glass, and Classic without either.
 */
@Composable
internal fun SidebarThemeRow(
    theme: ThemeSettingsUiState,
    layout: LayoutSettingsUiState,
    modern: Boolean,
    onTheme: (ThemeSettingsEvent) -> Unit,
    onLayout: (LayoutSettingsEvent) -> Unit
) {
    if (!modern || !rememberMenuBlurs()) return PieceThemeRow(SkinPiece.SIDEBAR, theme, onTheme)
    val own = theme.ownSkins[SkinPiece.SIDEBAR]
    val glass = layout.modernSidebarGlass
    val takesGlass = NuvioSkins.of(theme.skinOf(SkinPiece.SIDEBAR), LocalPlainPalette.current).panel == null
    ThemeRow(
        title = stringResource(R.string.look_theme),
        subtitle = stringResource(R.string.layout_turned_off_by_performance_mode).takeIf { takesGlass && PerformanceMode.Effect.MENU_BLUR in layout.heldBack },
        selected = sidebarTheme(own, theme.launcherSkin, glass.takeIf { takesGlass }),
        options = listOf(
            ThemeOption(null),
            ThemeOption(AppSkin.CLASSIC, R.string.layout_modern_sidebar_glass_none_desc),
            ThemeOption(AppSkin.GLASS, R.string.layout_modern_sidebar_glass_dark_desc),
            ThemeOption(LightGlass, R.string.layout_modern_sidebar_glass_light_desc),
            ThemeOption(AppSkin.MATERIAL)
        ) + theme.myThemes.map { ThemeOption(it) }
    ) { picked ->
        onTheme(ThemeSettingsEvent.SelectOwnSkin(SkinPiece.SIDEBAR, if (picked == LightGlass) AppSkin.CLASSIC else picked))
        val wanted = when (picked) {
            LightGlass -> SidebarGlass.LIGHT
            AppSkin.CLASSIC -> SidebarGlass.NONE
            null -> SidebarGlass.DARK
            else -> glass // Not drawn there
        }
        if (wanted != glass) onLayout(LayoutSettingsEvent.SetModernSidebarGlass(wanted))
    }
}

/** Classic's sidebar with its light glass, as one of the themes to pick. Never saved: it is Classic and [SidebarGlass.LIGHT]. */
internal object LightGlass : ThemeChoice {
    override val key = "LIGHT_GLASS"
}

/** What the sidebar's theme list has picked, for its [own] theme over [main] and the [glass] it is drawn with (null: that theme has none). */
internal fun sidebarTheme(own: ThemeChoice?, main: ThemeChoice, glass: SidebarGlass?): ThemeChoice? = when {
    glass == null || (own ?: main) != AppSkin.CLASSIC -> own
    glass == SidebarGlass.LIGHT -> LightGlass
    glass == SidebarGlass.NONE -> AppSkin.CLASSIC
    else -> if (own == null) null else AppSkin.GLASS
}

private class ThemeOption(val skin: ThemeChoice?, val about: Int? = null)

@Composable
private fun ThemeRow(title: String, subtitle: String?, selected: ThemeChoice?, options: List<ThemeOption>, onPicked: (ThemeChoice?) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val name: @Composable (ThemeChoice?) -> String = { if (it == LightGlass) stringResource(R.string.layout_modern_sidebar_glass_light) else it.nameOrSame() }
    SettingsActionRow(title = title, subtitle = subtitle, value = name(selected), onClick = { picking = true })
    if (picking) SettingsSingleChoiceDialog<ThemeChoice?>(
        title = title,
        options = options.map { SettingsPickerOption<ThemeChoice?>(it.skin, name(it.skin), it.about?.let { about -> stringResource(about) }) },
        selectedValue = selected,
        onOptionSelected = {
            picking = false
            onPicked(it)
        },
        onDismiss = { picking = false }
    )
}
