package com.nuvio.tv.ui.screens.settings

import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoSizeSelectLarge
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.tv.R
import com.nuvio.tv.core.apps.AppNameMode
import com.nuvio.tv.core.apps.AppNameModeStore
import com.nuvio.tv.core.apps.AppTileShape
import com.nuvio.tv.core.apps.AppTileShapeStore
import com.nuvio.tv.core.apps.AppsBackdropMode
import com.nuvio.tv.core.apps.AppsRowBackdropStore
import com.nuvio.tv.core.apps.AppsRowSize
import com.nuvio.tv.core.apps.rememberAppsRowSize
import com.nuvio.tv.core.apps.rememberAppNameMode
import com.nuvio.tv.core.apps.rememberAppTileShape
import kotlinx.coroutines.launch

/** Themes & Look > Apps: the app tiles on Home, the Apps page and the panel. */
@Composable
internal fun LookApps() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tileShape = rememberAppTileShape()
    val menuShape = rememberAppTileShape(menu = true)
    val nameMode = rememberAppNameMode()
    val rowSize = rememberAppsRowSize()
    remember(context) { com.nuvio.tv.core.apps.AppsRowOrientation.ensureLoaded(context) }
    val rowOrientation by com.nuvio.tv.core.apps.AppsRowOrientation.value.collectAsState()
    // Which tile style is being picked: false the Home row, true the Apps page and panel; null none.
    var pickingStyleFor by remember { mutableStateOf<Boolean?>(null) }
    AppsRowBackdropStore.ensureLoaded(context)
    val background by AppsRowBackdropStore.mode.collectAsState()
    val wallpaper by AppsRowBackdropStore.wallpaper.collectAsState()
    var showWallpaperPicker by remember { mutableStateOf(false) }

    val iconPacks: IconPackSettingsViewModel = hiltViewModel()
    val iconPackState by iconPacks.uiState.collectAsStateWithLifecycle()
    var showIconPackDialog by remember { mutableStateOf(false) }

    PageRow(
        label = stringResource(R.string.launcher_settings_tile_style),
        icon = Icons.Default.ViewModule,
        description = stringResource(R.string.launcher_settings_tile_style_desc),
        value = tileShape.label(),
        chevron = true,
        onClick = { pickingStyleFor = false }
    )
    PageRow(
        label = stringResource(R.string.launcher_settings_menu_tile_style),
        icon = Icons.Default.Apps,
        description = stringResource(R.string.launcher_settings_menu_tile_style_desc),
        value = menuShape.label(),
        chevron = true,
        onClick = { pickingStyleFor = true }
    )
    if (tileShape.usesIcon && tileShape != AppTileShape.PILL) {
        PageChoice(
            label = stringResource(R.string.launcher_settings_app_names),
            icon = Icons.Default.Title,
            description = stringResource(R.string.launcher_settings_app_names_desc),
            options = AppNameMode.values().toList(),
            selected = nameMode,
            optionLabel = { it.label() },
            onSelect = { AppNameModeStore.set(context, it) }
        )
    }
    PageChoice(
        label = stringResource(R.string.launcher_settings_row_size),
        icon = Icons.Default.PhotoSizeSelectLarge,
        description = stringResource(R.string.launcher_settings_row_size_desc),
        options = AppsRowSize.values().toList(),
        selected = rowSize,
        optionLabel = { it.label() },
        onSelect = { AppsRowSize.set(context, it) }
    )
    // Landscape or portrait tiles, apart from the posters' landscape mode.
    PageChoice(
        label = stringResource(R.string.launcher_settings_row_orientation),
        icon = Icons.Default.ViewModule,
        description = stringResource(R.string.launcher_settings_row_orientation_desc),
        options = com.nuvio.tv.core.apps.AppsRowOrientation.values().toList(),
        selected = rowOrientation,
        optionLabel = {
            stringResource(
                if (it.landscape) R.string.launcher_settings_row_orientation_landscape else R.string.launcher_settings_row_orientation_portrait
            )
        },
        onSelect = { com.nuvio.tv.core.apps.AppsRowOrientation.set(context, it) }
    )
    PageChoice(
        label = stringResource(R.string.launcher_settings_app_background),
        icon = Icons.Default.Wallpaper,
        description = stringResource(
            when (background) {
                AppsBackdropMode.GLOW -> R.string.launcher_settings_background_glow_desc
                AppsBackdropMode.ARTWORK -> R.string.launcher_settings_background_artwork_desc
                AppsBackdropMode.CUSTOM -> R.string.launcher_settings_background_custom_desc
                AppsBackdropMode.NONE -> R.string.launcher_settings_background_none_desc
            }
        ),
        options = AppsBackdropMode.values().toList(),
        selected = background,
        optionLabel = { it.label() },
        // Only the choice changes here; the picture is picked from its own row below, when asked.
        onSelect = { AppsRowBackdropStore.setMode(context, it) }
    )
    if (background == AppsBackdropMode.CUSTOM) {
        PageRow(
            label = stringResource(R.string.launcher_settings_wallpaper),
            icon = Icons.Default.Image,
            description = stringResource(R.string.launcher_settings_wallpaper_desc),
            value = stringResource(if (wallpaper != null) R.string.launcher_settings_change else R.string.launcher_settings_choose),
            chevron = true,
            onClick = { showWallpaperPicker = true }
        )
    }
    PageRow(
        label = stringResource(R.string.appearance_icon_pack_row_title),
        icon = Icons.Default.Palette,
        description = com.nuvio.tv.mobile.touchDescription(stringResource(R.string.launcher_settings_icon_pack_desc)),
        value = iconPackState.selectedIconPackName ?: stringResource(R.string.launcher_settings_none),
        chevron = true,
        onClick = {
            iconPacks.refresh()
            showIconPackDialog = true
        }
    )

    if (showWallpaperPicker) {
        PictureBrowserDialog(
            title = stringResource(R.string.apps_row_wallpaper_title),
            onDismiss = { showWallpaperPicker = false },
            onPicked = { uri ->
                showWallpaperPicker = false
                scope.launch {
                    if (!AppsRowBackdropStore.setWallpaper(context, uri)) {
                        Toast.makeText(context, R.string.apps_row_wallpaper_failed, Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }
    pickingStyleFor?.let { menu ->
        AppTileStyleDialog(
            title = stringResource(if (menu) R.string.launcher_settings_menu_tile_style else R.string.launcher_settings_tile_style),
            options = TILE_STYLES,
            selected = if (menu) menuShape else tileShape,
            label = { it.label() },
            onSelect = { AppTileShapeStore.set(context, it, menu); pickingStyleFor = null },
            onDismiss = { pickingStyleFor = null }
        )
    }
    if (showIconPackDialog) {
        IconPackPickerDialog(
            installedPacks = iconPackState.installedIconPacks,
            selectedPackage = iconPackState.selectedIconPackPackage,
            isLoading = iconPackState.isLoadingIconPacks,
            ownPackInstalled = iconPacks.ownPackInstalled.collectAsState().value,
            ownPackStatus = iconPacks.ownPackStatus?.collectAsState()?.value,
            onDownloadOwnPack = iconPacks::downloadOwnPack,
            onSelect = { pkg ->
                iconPacks.select(pkg)
                showIconPackDialog = false
            },
            onDismiss = { showIconPackDialog = false }
        )
    }
}

/** The order the Tile style row steps through. */
private val TILE_STYLES = listOf(
    AppTileShape.BANNER,
    AppTileShape.PILL,
    AppTileShape.CIRCLE,
    AppTileShape.ROUNDED_SQUARE,
    AppTileShape.SQUARE
)

@Composable
internal fun AppTileShape.label(): String = stringResource(
    when (this) {
        AppTileShape.BANNER -> R.string.appearance_app_tile_shape_banner
        AppTileShape.PILL -> R.string.launcher_settings_tile_pill
        AppTileShape.CIRCLE -> R.string.appearance_app_tile_shape_circle
        AppTileShape.ROUNDED_SQUARE -> R.string.appearance_app_tile_shape_rounded_square
        AppTileShape.SQUARE -> R.string.appearance_app_tile_shape_square
    }
)

@Composable
private fun AppNameMode.label(): String = stringResource(
    when (this) {
        AppNameMode.FOCUSED -> R.string.launcher_settings_names_focused
        AppNameMode.ALWAYS -> R.string.launcher_settings_names_always
        AppNameMode.OFF -> R.string.launcher_settings_off
    }
)

@Composable
private fun AppsBackdropMode.label(): String = stringResource(
    when (this) {
        AppsBackdropMode.GLOW -> R.string.launcher_settings_background_glow
        AppsBackdropMode.ARTWORK -> R.string.launcher_settings_background_artwork
        AppsBackdropMode.CUSTOM -> R.string.launcher_settings_background_custom
        AppsBackdropMode.NONE -> R.string.launcher_settings_none
    }
)

@Composable
private fun AppsRowSize.label(): String = stringResource(
    when (this) {
        AppsRowSize.SMALL -> R.string.launcher_settings_size_small
        AppsRowSize.COMPACT -> R.string.layout_preset_compact
        AppsRowSize.DENSE -> R.string.layout_preset_dense
        AppsRowSize.STANDARD -> R.string.layout_preset_standard
        AppsRowSize.BALANCED -> R.string.layout_preset_balanced
        AppsRowSize.COMFORT -> R.string.layout_preset_comfort
        AppsRowSize.LARGE -> R.string.layout_preset_large
    }
)
