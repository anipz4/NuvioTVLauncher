package com.nuvio.tv.mobile

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import com.nuvio.tv.ui.navigation.Screen
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.nuvio.tv.R
import com.nuvio.tv.ui.screens.settings.SettingsToggleRow

/** A page of nuTube's or Music's own, as a button of the phone's bar. */
internal data class AppPage(val label: String, val icon: ImageVector, val selected: Boolean, val mark: AppMark? = null)

/** The [pages] of the app open at [route], its [mark] on their icons, in [color] on the open one; [open] goes to one by its place in the list. */
internal data class AppPages(val route: String, val mark: ImageVector, val color: Color, val pages: List<AppPage>, val open: (Int) -> Unit)

/**
 * Settings › Themes & Look › Menu Bar › "Contextual Menu Bar" (upright phones, on unless switched off): while nuTube or Music is open
 * the bar at the bottom has that app's Home, Search and Library ([AppBarPages]), and its Menu has all of Nuvio's pages.
 */
internal object MobileAppBar {
    /** What the page that is open put in the bar. */
    var app by mutableStateOf<AppPages?>(null)
    /** What the page before put there, while it is under an upright nuTube video. */
    var under by mutableStateOf<AppPages?>(null)
    /** Picked in the bar over that video: opened once its page is back. */
    var wanted by mutableStateOf<Int?>(null)

    /** The bar of the page under the video: a page picked there [leave]s the video first. */
    fun overVideo(leave: () -> Unit): AppPages? = (app ?: under)?.let { pages -> pages.copy(open = { place -> wanted = place; leave() }) }

    private var changes by mutableIntStateOf(0)
    private fun store(context: Context) = context.getSharedPreferences("mobile_app_bar", Context.MODE_PRIVATE) // sync-check: ok: LauncherSettingsSync carries it

    fun on(context: Context): Boolean {
        changes // read, so what shows it follows a change
        return store(context).getBoolean("on", true)
    }

    fun set(context: Context, on: Boolean) { store(context).edit().putBoolean("on", on).apply(); changes++ }

    /** How the bar looks (Settings › Themes & Look › Menu Bar › "Navigation Bar"). */
    fun style(context: Context): BarStyle {
        changes
        return BarStyle.of(store(context).getString("style", null))
    }

    fun setStyle(context: Context, style: BarStyle) { store(context).edit().putString("style", style.key).apply(); changes++ }

    /** After Setup Sync wrote the settings. */
    fun reload() { changes++ }
}

/** Whether nuTube and Music have their pages in the bar at the bottom, with the rest as chips at their top. */
@Composable
internal fun rememberAppBarOn(): Boolean = rememberIsMobileView() && rememberIsPhoneDevice() && MobileAppBar.on(LocalContext.current)

/** Puts the [pages] of the app at [route] in the bar while it is on screen: its Home, Search and Library. */
@Composable
internal fun AppBarPages(route: String, mark: ImageVector, color: Color, pages: List<AppPage>, onOpen: (Int) -> Unit) {
    val latest by rememberUpdatedState(onOpen)
    val open = remember { { place: Int -> latest(place) } }
    SideEffect { MobileAppBar.app = AppPages(route, mark, color, pages, open) }
    LaunchedEffect(open) { MobileAppBar.wanted?.takeIf { MobileAppBar.under?.route == route }?.let(open); MobileAppBar.wanted = null }
    DisposableEffect(open) { onDispose { if (MobileAppBar.app?.open === open) { MobileAppBar.under = MobileAppBar.app; MobileAppBar.app = null } } }
}

/** The bar at the bottom while nuTube or Music is open: its Home, Search and Library, then the Menu with all of Nuvio's pages. [onNuvio] opens Nuvio's own Home or Search, held here. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MobileAppPagesBar(app: AppPages, onNuvio: (route: String) -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier) = MobileBarRow(modifier) {
    app.pages.forEachIndexed { place, page ->
        val nuvio = when (page.mark) { AppMark.CORNER -> Screen.Home.route; AppMark.LENS -> Screen.Search.route; else -> null }
        val hint = nuvioNames[nuvio]?.let { stringResource(it) }
        MobileBarButton(rememberAppBarIcon(page, app.mark), page.label, page.selected, Modifier
            .combinedClickable(role = Role.Tab, onLongClickLabel = hint, onLongClick = nuvio?.let { { onNuvio(it) } }) { app.open(place) }
            .semantics { selected = page.selected }, rememberAppBarMark(page, app.mark), app.color)
    }
    MobileMoreButton(selected = false, onMore, R.string.phone_app_menu)
}

/** The setting's row on Settings › Themes & Look › Menu Bar. */
@Composable
internal fun AppBarRow() {
    val context = LocalContext.current
    val on = MobileAppBar.on(context)
    SettingsToggleRow(stringResource(R.string.phone_app_bar), stringResource(R.string.phone_app_bar_sub), checked = on, onToggle = { MobileAppBar.set(context, !on) })
}
