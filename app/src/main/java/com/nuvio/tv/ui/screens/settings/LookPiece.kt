package com.nuvio.tv.ui.screens.settings

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.ui.graphics.vector.ImageVector
import com.nuvio.tv.R

/** A part of the app on Themes & Look, with a page of its own for how it looks. */
internal enum class LookPiece(@param:StringRes val title: Int, val icon: ImageVector, val resets: Boolean = true) {
    PHONE(R.string.look_phone_tablet, Icons.Default.PhoneAndroid, resets = false),
    SIDEBAR(R.string.iptv_side_menu_menu_features, Icons.Default.Menu),
    MENU_BAR(R.string.phone_menu_bar, Icons.Default.Menu),
    QUICK_SETTINGS(R.string.hidden_apps_place_gear, Icons.Default.Tune),
    HOME(R.string.nav_home, Icons.Default.Home),
    POSTERS(R.string.look_posters, Icons.Default.PhotoLibrary),
    TITLE_PAGES(R.string.look_title_pages, Icons.Default.Movie),
    APPS(R.string.apps_title, Icons.Default.Apps),
    SETTINGS(R.string.nav_settings, Icons.Default.Settings),
    LIVE_TV(R.string.look_live, Icons.Default.LiveTv),
    PLAYER(R.string.look_player, Icons.Default.Subtitles),
    TEXT(R.string.look_text, Icons.Default.FormatSize),
    APP_ICON(R.string.appearance_app_icon_and_banner, Icons.Default.Image, resets = false),
    SCREENSAVER(R.string.quick_settings_screensaver, Icons.Default.Wallpaper, resets = false);

    companion object {
        fun of(name: String?): LookPiece? = entries.firstOrNull { it.name == name }

        /** The pieces there are: a phone held [upright] has a menu bar, and neither the sidebar, Quick Settings nor the Apps page. [essential] leaves out the finer ones, as Settings does. */
        fun shown(upright: Boolean, essential: Boolean): List<LookPiece> = entries.filter { piece ->
            when (piece) {
                PHONE -> false // Beside Black Background, on a TV
                SIDEBAR, QUICK_SETTINGS, APPS -> !upright
                MENU_BAR -> upright
                POSTERS, TITLE_PAGES, PLAYER -> !essential
                else -> true
            }
        }
    }
}
