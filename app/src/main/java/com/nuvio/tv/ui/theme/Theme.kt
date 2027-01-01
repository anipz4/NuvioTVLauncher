package com.nuvio.tv.ui.theme

import androidx.compose.foundation.layout.fillMaxSize
import com.nuvio.tv.mobile.mobileSemanticTap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import com.nuvio.tv.domain.model.AppFont
import com.nuvio.tv.domain.model.AppSkin
import com.nuvio.tv.domain.model.AppTheme
import com.nuvio.tv.domain.model.CustomThemeColors
import com.nuvio.tv.domain.model.SettingsUiStyle
import com.nuvio.tv.domain.model.SkinPiece
import com.nuvio.tv.domain.model.ThemeChoice

data class NuvioExtendedColors(
    val backgroundElevated: Color,
    val backgroundCard: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val focusRing: Color,
    val focusBackground: Color,
    val rating: Color
)

val LocalNuvioColors = staticCompositionLocalOf {
    NuvioColorScheme(ThemeColors.Ocean)
}

/** The app's own colours while a screen shows its own through [LocalNuvioColors]; null: none does. */
val LocalAppColors = staticCompositionLocalOf<NuvioColorScheme?> { null }

/** Pop-ups keep the app's colours, also over a screen that has its own (docs/THEME.md). */
@Composable
fun AppColors(content: @Composable () -> Unit) {
    val app = LocalAppColors.current
    if (app == null) content() else androidx.compose.runtime.CompositionLocalProvider(LocalNuvioColors provides app, content = content)
}

val LocalNuvioExtendedColors = staticCompositionLocalOf {
    NuvioExtendedColors(
        backgroundElevated = Color(0xFF1A1A1A),
        backgroundCard = Color(0xFF242424),
        textSecondary = Color(0xFFB3B3B3),
        textTertiary = Color(0xFF8C8C8C),
        focusRing = ThemeColors.Ocean.focusRing,
        focusBackground = ThemeColors.Ocean.focusBackground,
        rating = Color(0xFFFFD700)
    )
}

val LocalNuvioTextStyles = staticCompositionLocalOf { NuvioTextStyles }

val LocalAppTheme = staticCompositionLocalOf { AppTheme.WHITE }

val LocalThemePalette = staticCompositionLocalOf { ThemeColors.White }

val LocalSettingsUiStyle = staticCompositionLocalOf { SettingsUiStyle.CLASSIC }

val LocalNuvioFocusRingStyle = staticCompositionLocalOf {
    createFocusRingStyle(ThemeColors.Ocean)
}

/** The app's colours as one theme ([NuvioSkin]) draws them. */
private class SkinColors(palette: ThemeColorPalette, amoledMode: Boolean, amoledSurfacesMode: Boolean, skin: NuvioSkin) {
    val scheme = NuvioColorScheme(palette, amoledMode, amoledSurfacesMode, skin)
    val focusRing = createFocusRingStyle(skin.palette)
    val extended = NuvioExtendedColors(
        backgroundElevated = scheme.BackgroundElevated,
        backgroundCard = scheme.BackgroundCard,
        textSecondary = scheme.TextSecondary,
        textTertiary = scheme.TextTertiary,
        focusRing = scheme.FocusRing,
        focusBackground = scheme.FocusBackground,
        rating = scheme.Rating
    )
}

/**
 * The skin in the highlighted picture's colours ([ArtworkAccent]); null: the theme's own. Not static, so that a change redraws
 * only the parts that read it ([NuvioTheme.partSkin]) and never the whole page.
 */
private val LocalPictureSkin = compositionLocalOf<NuvioSkin?> { null }

/** The text styles in the font picked in Settings, before a theme puts its own on the headings. */
@OptIn(ExperimentalTvMaterial3Api::class)
private val LocalPlainTypography = staticCompositionLocalOf { NuvioTypography }

/** The main theme's colours, and those of the pieces with a theme of their own ([PieceTheme]). */
private class PieceColors(val launcher: SkinColors, val own: Map<SkinPiece, Pair<ThemeChoice, SkinColors>>)

/** Null outside [NuvioTheme]. */
private val LocalPieceColors = staticCompositionLocalOf<PieceColors?> { null }

/** The colour theme before a theme draws it, for [SkinPreview]. */
internal val LocalPlainPalette = staticCompositionLocalOf { ThemeColors.White }

@Composable
fun NuvioTheme(
    appTheme: AppTheme = AppTheme.WHITE,
    appFont: AppFont = AppFont.INTER,
    amoledMode: Boolean = false,
    amoledSurfacesMode: Boolean = false,
    settingsUiStyle: SettingsUiStyle = SettingsUiStyle.CLASSIC,
    customThemeColors: CustomThemeColors = CustomThemeColors.Default,
    launcherSkin: ThemeChoice = AppSkin.CLASSIC,
    ownSkins: Map<SkinPiece, ThemeChoice> = emptyMap(),
    content: @Composable () -> Unit
) {
    val palette = remember(appTheme, customThemeColors) { ThemeColors.getColorPalette(appTheme, customThemeColors) }
    val launcherColors = remember(palette, amoledMode, amoledSurfacesMode, launcherSkin) {
        SkinColors(palette, amoledMode, amoledSurfacesMode, NuvioSkins.of(launcherSkin, palette))
    }
    val pieceColors = remember(launcherColors, ownSkins) {
        PieceColors(launcherColors, ownSkins.mapValues { (_, skin) -> skin to SkinColors(palette, amoledMode, amoledSurfacesMode, NuvioSkins.of(skin, palette)) })
    }
    val typography = buildNuvioTypography(getFontFamily(appFont))

    CompositionLocalProvider(
        LocalPieceColors provides pieceColors,
        LocalPlainPalette provides palette,
        LocalAppTheme provides appTheme,
        LocalSettingsUiStyle provides settingsUiStyle,
        LocalPlainTypography provides typography
    ) {
        ProvideSkinColors(launcherColors) {
            com.nuvio.tv.livetv.ui.syncModernLook()
            ProvidePictureSkin(launcherColors, palette, launcherSkin) {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().mobileSemanticTap()) { content() } // Finger taps reach TV buttons
            }
        }
    }
}

/** A place of its own, as it runs again with each change of the picture's colours: [content] and the theme round it don't. */
@Composable
private fun ProvidePictureSkin(colors: SkinColors, palette: ThemeColorPalette, choice: ThemeChoice, content: @Composable () -> Unit) {
    val skin by ArtworkAccent.skinFor(colors.scheme.skin, palette) { NuvioSkins.of(choice, it) }
    CompositionLocalProvider(LocalPictureSkin provides skin, content = content)
}

/** Settings pages and everything that opens from them use the theme picked for Settings (docs/THEMES.md). */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SettingsTheme(content: @Composable () -> Unit) {
    val colors = LocalPieceColors.current
    if (colors == null) content() else ProvideSkinColors(colors.own[SkinPiece.SETTINGS]?.second ?: colors.launcher, content)
}

/** [content] is [piece], in its own theme if it has one. It still takes the highlighted picture's colours where that theme does. */
@Composable
fun PieceTheme(piece: SkinPiece, content: @Composable () -> Unit) {
    val (choice, colors) = LocalPieceColors.current?.own?.get(piece) ?: return content()
    val palette = LocalPlainPalette.current
    ProvideSkinColors(colors) { ProvidePictureSkin(colors, palette, choice, content) }
}

/** [content] in the theme [spec] with the accent in use, whatever theme is on: for the sample page. Pure Black is left out. */
@Composable
internal fun SkinPreview(id: AppSkin, spec: SkinSpec, content: @Composable () -> Unit) {
    val palette = LocalPlainPalette.current
    val colors = remember(palette, id, spec) { SkinColors(palette, amoledMode = false, amoledSurfacesMode = false, NuvioSkins.resolve(id, spec, palette)) }
    ProvideSkinColors(colors, content)
}

/** [content] in the theme [choice], whatever theme is on. */
@Composable
internal fun SkinPreview(choice: ThemeChoice, content: @Composable () -> Unit) {
    val palette = LocalPlainPalette.current
    val colors = remember(palette, choice) { SkinColors(palette, amoledMode = false, amoledSurfacesMode = false, NuvioSkins.of(choice, palette)) }
    ProvideSkinColors(colors, content)
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ProvideSkinColors(colors: SkinColors, content: @Composable () -> Unit) {
    val scheme = colors.scheme
    val plain = LocalPlainTypography.current
    val typography = remember(plain, scheme.skin.headings) { scheme.skin.headings?.let { plain.withHeadings(it) } ?: plain }
    val textStyles = remember(typography) { buildNuvioTextStyles(typography) }
    CompositionLocalProvider(
        LocalNuvioColors provides scheme,
        LocalPictureSkin provides null,
        LocalNuvioExtendedColors provides colors.extended,
        LocalThemePalette provides scheme.skin.palette,
        LocalNuvioFocusRingStyle provides colors.focusRing,
        LocalNuvioTextStyles provides textStyles,
        // Fork: the phone library's Text without a style was drawn in the system's font.
        androidx.compose.material3.LocalTextStyle provides
            androidx.compose.material3.LocalTextStyle.current.copy(fontFamily = typography.bodyLarge.fontFamily)
    ) {
        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = scheme.Primary,
                onPrimary = scheme.OnPrimary,
                secondary = scheme.Secondary,
                onSecondary = scheme.OnSecondary,
                background = scheme.Background,
                surface = scheme.Surface,
                // The library's own buttons redraw this at 80%, which turns Glass's faint white into a light grey under white text.
                surfaceVariant = scheme.SurfaceVariant.compositeOver(scheme.Background),
                onBackground = scheme.TextPrimary,
                onSurface = scheme.TextPrimary,
                onSurfaceVariant = scheme.TextSecondary,
                error = scheme.Error
            ),
            typography = typography,
            content = content
        )
    }
}

object NuvioTheme {
    val palette: ThemeColorPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalThemePalette.current

    val colors: NuvioColorScheme
        @Composable
        @ReadOnlyComposable
        get() = LocalNuvioColors.current

    /** The theme drawn here (Classic, Glass, Material): for the shared pieces in SkinSurfaces.kt, not for screens. */
    val skin: NuvioSkin
        @Composable
        @ReadOnlyComposable
        get() = LocalNuvioColors.current.skin

    /** The side menu's theme, for what makes room for it: it can have one of its own. */
    val sidebarSkin: NuvioSkin
        @Composable
        @ReadOnlyComposable
        get() = LocalPieceColors.current?.let { it.own[SkinPiece.SIDEBAR]?.second ?: it.launcher }?.scheme?.skin ?: skin

    /** [skin] in the colours of the highlighted picture, where the theme follows it: for the shared parts (panels, tabs, highlights). */
    val partSkin: NuvioSkin
        @Composable
        @ReadOnlyComposable
        get() = LocalPictureSkin.current ?: skin

    val extendedColors: NuvioExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalNuvioExtendedColors.current

    val textStyles: NuvioTextStyleTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalNuvioTextStyles.current

    val spacing: NuvioSpacingTokens
        get() = NuvioSpacing.tokens

    val radii: NuvioRadiusTokens
        get() = NuvioRadii.tokens

    val shapes: NuvioShapeTokens
        get() = NuvioShapes.tokens

    val sizes: NuvioSizeTokens
        get() = NuvioSizes.tokens

    val strokes: NuvioStrokeTokens
        get() = NuvioStrokes.tokens

    val elevations: NuvioElevationTokens
        get() = NuvioElevations.tokens

    val effects: NuvioEffectTokens
        get() = NuvioEffects.tokens

    val motion: NuvioMotionTokens
        get() = NuvioMotion.tokens

    val focus: NuvioFocusTokens
        get() = NuvioFocus.tokens

    val focusRing: NuvioFocusRingStyle
        @Composable
        @ReadOnlyComposable
        get() = LocalPictureSkin.current?.ringStyle ?: LocalNuvioFocusRingStyle.current

    val layout: NuvioLayoutTokens
        get() = NuvioLayout.tokens

    val media: NuvioMediaTokens
        get() = NuvioMedia.tokens

    val components: NuvioComponentTokens
        get() = NuvioComponents.tokens

    val currentTheme: AppTheme
        @Composable
        @ReadOnlyComposable
        get() = LocalAppTheme.current

    val settingsUiStyle: SettingsUiStyle
        @Composable
        @ReadOnlyComposable
        get() = LocalSettingsUiStyle.current
}
