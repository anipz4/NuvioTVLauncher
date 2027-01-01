package com.nuvio.tv.ui.screens.settings

import androidx.compose.runtime.collectAsState
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.livetv.model.ChannelSort
import com.nuvio.tv.livetv.model.EpgSource
import com.nuvio.tv.livetv.model.LiveSubtitleAppearance
import com.nuvio.tv.livetv.model.LiveTvSettings
import com.nuvio.tv.livetv.model.PlaylistSource
import com.nuvio.tv.livetv.model.ZapMode
import com.nuvio.tv.livetv.model.OpenGroup
import com.nuvio.tv.livetv.ui.LiveTvSettingsViewModel
import com.nuvio.tv.livetv.ui.TextInputDialog
import com.nuvio.tv.ui.components.NuvioDialog
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal val Context.settingsLocale: java.util.Locale
    get() = resources.configuration.locales[0]


/**
 * Recordings settings on their own, opened from the gear on the Recordings page; Back goes
 * back to Recordings.
 */
@Composable
fun RecordingSettingsScreen(
    viewModel: LiveTvSettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val first = androidx.compose.runtime.remember { FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(150)
        runCatching { first.requestFocus() }
    }
    SettingsStandaloneScaffold(title = context.getString(R.string.iptv_settings_recordings), subtitle = context.getString(R.string.iptv_settings_recordings_tab_subtitle)) {
        LiveTvSettingsContent(viewModel = viewModel, initialFocusRequester = first, page = LiveTvPage.RECORDINGS)
    }
}

private sealed interface LiveDialog {
    data object AddM3u : LiveDialog
    data object AddXtream : LiveDialog
    data object AddStalker : LiveDialog
    data object AddEpg : LiveDialog
    data object AddFromPhone : LiveDialog
    data object AddFromAddon : LiveDialog
    data class PlaylistActions(val source: PlaylistSource) : LiveDialog
    data class CatchupZone(val source: PlaylistSource) : LiveDialog
    data class EditPlaylist(val source: PlaylistSource) : LiveDialog
    data class EpgActions(val source: EpgSource) : LiveDialog
    data class EditEpg(val source: EpgSource) : LiveDialog
    data object HiddenChannels : LiveDialog
    data object HiddenGroups : LiveDialog
    data class PlaylistGuideShift(val source: PlaylistSource) : LiveDialog
    data class PlaylistGuides(val playlistId: String) : LiveDialog
    data class XtreamLineup(val source: PlaylistSource) : LiveDialog
    data class PlaylistProfiles(val playlistId: String) : LiveDialog
    data class PlaylistCatchupShift(val source: PlaylistSource) : LiveDialog
    data class EpgSourceShift(val source: EpgSource) : LiveDialog
    data object ClockMode : LiveDialog
    data object FrameRate : LiveDialog
    data object RecordPre : LiveDialog
    data object RecordPost : LiveDialog
    data object ClockPosition : LiveDialog
    data object ClockSize : LiveDialog
    data object ClockOpacity : LiveDialog
    data object ZapModeChoice : LiveDialog
    data object OpenGroupChoice : LiveDialog
    data object BannerTime : LiveDialog
    data object PlaylistRefresh : LiveDialog
    data object EpgRefresh : LiveDialog
    data object Dns : LiveDialog
    data object FutureDays : LiveDialog
    data object PastHours : LiveDialog
    data object SortChoice : LiveDialog
    data object CustomGroups : LiveDialog
    data object ListChannels : LiveDialog
    data object ChannelRow : LiveDialog
    data object BackupOrder : LiveDialog
    data object BackupPhone : LiveDialog
    data object BackupsOnTv : LiveDialog
    data class ConfirmRestoreBackup(val backup: com.nuvio.tv.livetv.sync.LiveTvBackupFile.Backup) : LiveDialog
    data object PinCheck : LiveDialog
    data object PinNew : LiveDialog
    data object PinRemove : LiveDialog
    /** The PIN before playlist logins are shown or handed out; [then] runs once it's right. */
    data class LoginPin(val then: () -> Unit) : LiveDialog
    data object AdultLockOff : LiveDialog
    data object Reminders : LiveDialog
    data object StartPage : LiveDialog
    data object NameEditor : LiveDialog
    data object PosterTest : LiveDialog
    data object ButtonTester : LiveDialog
    data object LoadReport : LiveDialog
    data object HomeRowSource : LiveDialog
    data object HomeRowTitle : LiveDialog
    data class ConfirmDeletePlaylist(val source: PlaylistSource) : LiveDialog
    data class ConfirmDeleteEpg(val source: EpgSource) : LiveDialog
    /** "Are you sure?" before a reset, clear or similar. */
    data class Confirm(val title: String, val message: String, val label: String, val action: () -> Unit) : LiveDialog
}

private fun openGroupLabel(context: Context, group: OpenGroup): String = when (group) {
    OpenGroup.LAST -> context.getString(R.string.iptv_settings_open_group_last)
    OpenGroup.FAVORITES -> context.getString(R.string.iptv_settings_favorites)
    OpenGroup.DEFAULT -> context.getString(R.string.iptv_settings_open_group_default)
}

@Composable
internal fun LiveTvSettingsContent(
    viewModel: LiveTvSettingsViewModel = hiltViewModel(),
    initialFocusRequester: FocusRequester? = null,
    page: LiveTvPage,
    /** Opens Settings › Account & Profiles, where Setup Sync and backups live. */
    onOpenSharing: (() -> Unit)? = null
) {
    val context = LocalContext.current
    // HUB: one Live TV page with its own row of tabs; the tab picked is the page shown.
    val hub = page == LiveTvPage.HUB
    val jump = LocalSettingsSearchJump.current
    var tab by remember(jump) { mutableStateOf(jump?.destination?.livePage ?: LiveTvPage.MAIN) }
    @Suppress("NAME_SHADOWING") val page = if (hub) tab else page
    fun show(p: LiveTvPage) = page == p
    val flat = page != LiveTvPage.MAIN
    /** The first section takes the focus when you come in from the list on the left (the tab row does, in a hub). */
    val firstRequester = if (hub) null else initialFocusRequester
    fun firstFocus(p: LiveTvPage): FocusRequester? = firstRequester.takeIf { page == p }
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val epgs by viewModel.epgSources.collectAsStateWithLifecycle()
    val s by viewModel.settings.collectAsStateWithLifecycle()
    val user by viewModel.userState.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val hiddenPlaylistsByProfile by viewModel.hiddenPlaylistsByProfile.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<LiveDialog?>(null) }
    /** The backup file section's last result ("Saved to …", "Restored"), shown as its summary. */
    var backupMessage by remember { mutableStateOf<String?>(null) }
    var dnsChoice by remember { mutableStateOf(com.nuvio.tv.livetv.data.ForkDns.choice) }
    val cloud by viewModel.cloudSync.state.collectAsStateWithLifecycle()
    val developerToolsOn by com.nuvio.tv.livetv.model.DeveloperTools.enabled.collectAsStateWithLifecycle()
    val onDemandHas by viewModel.onDemand.hasContent.collectAsStateWithLifecycle()
    val onDemandStatus by viewModel.onDemand.status.collectAsStateWithLifecycle()
    var pinWrong by remember { mutableStateOf(false) }

    fun update(t: (LiveTvSettings) -> LiveTvSettings) = viewModel.update(t)

    // Every section starts folded; OK on its header opens or closes it (not remembered).
    var open by remember(jump) { mutableStateOf(setOfNotNull(jump?.destination?.section)) }
    fun toggle(key: String) { open = if (key in open) open - key else open + key }
    /** Asks before doing something that can't simply be undone. */
    fun confirm(title: String, message: String, label: String, action: () -> Unit) {
        dialog = LiveDialog.Confirm(title, message, label, action)
    }
    val hasPin = s.parentalPin.length >= 4
    /** Runs [go] now, or after the PIN when playlist logins are locked. */
    fun withLogins(go: () -> Unit) {
        if (com.nuvio.tv.livetv.parental.ParentalControls.loginsLocked(s)) { pinWrong = false; dialog = LiveDialog.LoginPin(go) } else go()
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)
    ) {
        SettingsDetailHeader(
            title = context.getString(page.title),
            subtitle = if (status.loading && !flat) (status.message ?: context.getString(R.string.iptv_settings_updating)) else context.getString(page.subtitle)
        )
        // Live TV switched off (Settings → Sidebar): say so, with a way to turn it back on.
        if (!s.showInSidebar) {
            SettingsGroupCard {
                SettingsActionRow(
                    title = context.getString(R.string.iptv_settings_live_tv_is_turned_off),
                    subtitle = com.nuvio.tv.mobile.menuSettingsPath(R.string.iptv_settings_the_guide_its_row_on_home_and_everything),
                    value = context.getString(R.string.iptv_settings_turn_on),
                    onClick = { update { it.copy(showInSidebar = true) } }
                )
            }
        }
        if (hub) LiveTabRow(selected = tab, first = initialFocusRequester, onSelect = { tab = it })
        androidx.compose.runtime.key(page) {
        androidx.compose.runtime.CompositionLocalProvider(LocalLiveFlat provides flat) {
        val listState = rememberSettingsSearchListState()
        val settleScope = androidx.compose.runtime.rememberCoroutineScope()
        val hiddenTop = with(androidx.compose.ui.platform.LocalDensity.current) { 150.dp.toPx() }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .settingsScrollArrows(listState)
                .onPreviewKeyEvent { e ->
                    // Going up onto the first rows of a section: bring its heading into view too
                    // (it was left cut off at the top, as if behind the tabs).
                    if (e.key == Key.DirectionUp && e.type == KeyEventType.KeyDown) {
                        settleScope.launch {
                            kotlinx.coroutines.delay(90)
                            val top = listState.layoutInfo.visibleItemsInfo.firstOrNull()
                            if (top != null && top.offset < 0 && top.offset > -hiddenTop) listState.animateScrollToItem(top.index)
                        }
                    }
                    false
                },
            contentPadding = PaddingValues(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)
        ) {
            // ------------------------------------------------------------ Sync & backups
            // Setup Sync, Google Drive and backup files live in Settings › Account & Profiles; this
            // row takes you there.
            if (show(LiveTvPage.MAIN) && onOpenSharing != null) item(key = "sync_shortcut") {
                val syncStatus = when {
                    cloud.available && cloud.signedIn && cloud.enabled -> context.getString(R.string.live_sync_shortcut_on)
                    else -> context.getString(R.string.live_sync_shortcut_off)
                }
                SettingsActionRow(
                    title = context.getString(R.string.live_sync_shortcut_title),
                    subtitle = syncStatus + " · " + context.getString(R.string.live_sync_shortcut_opens),
                    onClick = onOpenSharing,
                    leadingIcon = Icons.Default.Backup,
                    modifier = if (firstRequester != null) Modifier.focusRequester(firstRequester) else Modifier
                )
            }

            // ------------------------------------------------------------ Playlists & Guides
            if (show(LiveTvPage.MAIN)) item(key = "sources") {
                LiveSection(
                    title = context.getString(R.string.iptv_settings_playlists_guides),
                    summary = if (status.loading) (status.message ?: context.getString(R.string.iptv_settings_updating))
                    else context.getString(R.string.iptv_settings_source_counts, context.resources.getQuantityString(R.plurals.iptv_settings_playlist_count, playlists.size, playlists.size), context.resources.getQuantityString(R.plurals.iptv_settings_guide_count, epgs.size, epgs.size)),
                    icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                    open = "sources" in open,
                    onToggle = { toggle("sources") }
                ) {
                    SubHeading(context.getString(R.string.iptv_settings_playlists))
                    PrivatePlaylistsRow(viewModel)
                    if (!com.nuvio.tv.mobile.MobileMode.phoneDevice) SettingsActionRow(
                        title = context.getString(R.string.iptv_settings_add_from_your_phone),
                        subtitle = context.getString(R.string.iptv_settings_scan_a_qr_code_then_paste_your_playlist),
                        leadingIcon = Icons.Default.PhoneAndroid,
                        onClick = { dialog = LiveDialog.AddFromPhone }
                    )
                    if (status.loading) LoadingLine(status.message ?: context.getString(R.string.iptv_settings_updating))
                    playlists.forEach { pl ->
                        val account = accounts[pl.id]
                        val expiring = pl.enabled && account?.expiringSoon() == true
                        SettingsActionRow(
                            title = pl.name + when { pl.isStalker -> context.getString(R.string.iptv_settings_stalker); pl.isXtream -> context.getString(R.string.iptv_settings_xtream); pl.isAddon -> context.getString(R.string.iptv_addon_suffix); else -> "" },
                            subtitle = when {
                                pl.hasCatalog && pl.enabled && !pl.importLive && pl.importVod -> context.getString(R.string.iptv_settings_movies_series_only_tv_channels_off)
                                pl.hasCatalog && pl.enabled && !pl.importLive && !pl.importVod -> context.getString(R.string.iptv_settings_nothing_included_turn_on_tv_channels_or_movies)
                                else -> sourceStatus(context, pl.enabled, pl.lastUpdatedMs, pl.lastError, context.resources.getQuantityString(R.plurals.iptv_settings_channel_count, pl.channelCount, pl.channelCount)) +
                                    (if (pl.liveEnabled && pl.sportsOnly) " · " + context.getString(R.string.iptv_settings_sports_only) else "") +
                                    (if (pl.hasVod && pl.importVod && pl.enabled) context.getString(R.string.iptv_settings_movies_series) else "")
                            } + (account?.let { expiryLabel(context, it) }?.let { context.getString(R.string.iptv_settings_expires_1_s, it) } ?: ""),
                            value = when {
                                !pl.enabled -> context.getString(R.string.playback_afr_off)
                                expiring && (account?.expiresAtMs ?: 0L) <= System.currentTimeMillis() -> context.getString(R.string.iptv_settings_expired)
                                expiring -> context.getString(R.string.iptv_settings_expires_soon)
                                else -> context.getString(R.string.iptv_settings_on)
                            },
                            valueColor = if (expiring) NuvioTheme.colors.Error else NuvioTheme.colors.TextSecondary,
                            leadingIcon = Icons.Default.LiveTv,
                            onClick = { dialog = LiveDialog.PlaylistActions(pl) }
                        )
                    }
                    SettingsActionRow(
                        title = context.getString(R.string.iptv_settings_add_m3u_playlist),
                        subtitle = context.getString(R.string.iptv_settings_a_channel_list_from_the_m3u_link_your),
                        leadingIcon = Icons.Default.Add,
                        onClick = { dialog = LiveDialog.AddM3u }
                    )
                    SettingsActionRow(
                        title = context.getString(R.string.iptv_settings_add_xtream_codes_login),
                        subtitle = context.getString(R.string.iptv_settings_sign_in_with_the_server_username_and_password),
                        leadingIcon = Icons.Default.Add,
                        onClick = { dialog = LiveDialog.AddXtream }
                    )
                    SettingsActionRow(
                        title = context.getString(R.string.iptv_settings_add_stalker_ministra_portal),
                        subtitle = context.getString(R.string.iptv_settings_use_the_portal_url_and_mac_address_supplied),
                        leadingIcon = Icons.Default.Add,
                        onClick = { dialog = LiveDialog.AddStalker }
                    )
                    SettingsActionRow(
                        title = context.getString(R.string.iptv_addon_add_title),
                        subtitle = context.getString(R.string.iptv_addon_add_subtitle),
                        leadingIcon = Icons.Default.Add,
                        onClick = { dialog = LiveDialog.AddFromAddon }
                    )
                    SubHeading(context.getString(R.string.iptv_settings_tv_guides_epg))
                    epgs.forEach { e ->
                        SettingsActionRow(
                            title = e.name,
                            subtitle = sourceStatus(context, e.enabled, e.lastUpdatedMs, e.lastError, context.resources.getQuantityString(R.plurals.iptv_settings_program_count, e.programCount, e.programCount)),
                            value = if (e.enabled) context.getString(R.string.iptv_settings_on) else context.getString(R.string.playback_afr_off),
                            leadingIcon = Icons.Default.Link,
                            onClick = { dialog = LiveDialog.EpgActions(e) }
                        )
                    }
                    SettingsActionRow(
                        title = context.getString(R.string.iptv_settings_add_epg_source),
                        subtitle = context.getString(R.string.iptv_settings_extra_tv_listings_from_an_xmltv_link_ending),
                        leadingIcon = Icons.Default.Add,
                        onClick = { dialog = LiveDialog.AddEpg }
                    )
                    SubHeading(context.getString(R.string.iptv_settings_updates))
                    SettingsActionRow(
                        title = context.getString(R.string.iptv_settings_update_everything_now),
                        subtitle = context.getString(R.string.iptv_settings_downloads_the_latest_channels_and_listings_instead_of),
                        leadingIcon = Icons.Default.Refresh,
                        onClick = { viewModel.refreshAll() }
                    )
                    SettingsActionRow(
                        context.getString(R.string.iptv_settings_check_playlists_for_updates_every), context.getString(R.string.iptv_settings_how_often_channel_lists_are_downloaded_again_from),
                        hoursLabel(context, s.playlistRefreshHours), onClick = { dialog = LiveDialog.PlaylistRefresh }
                    )
                    SettingsActionRow(
                        context.getString(R.string.iptv_settings_check_guides_for_updates_every), context.getString(R.string.iptv_settings_how_often_tv_listings_are_downloaded_again),
                        hoursLabel(context, s.epgRefreshHours), onClick = { dialog = LiveDialog.EpgRefresh }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_show_update_banners),
                        context.getString(R.string.iptv_settings_show_playlist_epg_and_on_demand_update_progress),
                        s.showImportProgress,
                        { update { it.copy(showImportProgress = !it.showImportProgress) } }
                    )
                    SubHeading(context.getString(R.string.iptv_settings_connection))
                    SettingsActionRow(
                        context.getString(R.string.iptv_settings_dns),
                        context.getString(R.string.iptv_settings_dns_subtitle),
                        dnsLabel(context, dnsChoice), onClick = { dialog = LiveDialog.Dns }
                    )
                }
            }

            // ------------------------------------------------------------ Channels
            if (show(LiveTvPage.MAIN)) item(key = "channels") {
                LiveSection(
                    title = context.getString(R.string.iptv_settings_channels),
                    summary = context.getString(R.string.iptv_settings_name_cleanup_hidden_channels_and_groups_your_groups),
                    icon = Icons.Default.LiveTv,
                    open = "channels" in open,
                    onToggle = { toggle("channels") }
                ) {
                    Text(
                        text = context.getString(R.string.iptv_settings_tip_long_press_a_channel_in_the_guide),
                        style = MaterialTheme.typography.bodySmall,
                        color = NuvioTheme.colors.TextSecondary,
                        modifier = Modifier.padding(horizontal = NuvioTheme.spacing.lg, vertical = NuvioTheme.spacing.sm)
                    )
                    SubHeading(context.getString(R.string.iptv_settings_channel_names))
                    SettingsActionRow(
                        title = context.getString(R.string.iptv_settings_channel_name_cleanup),
                        subtitle = context.getString(R.string.iptv_settings_words_to_take_off_the_start_or_end),
                        value = com.nuvio.tv.livetv.model.ChannelNameEditor.terms(s.nameRemovals).size.let { if (it == 0) context.getString(R.string.playback_afr_off) else context.resources.getQuantityString(R.plurals.iptv_settings_removed_count, it, it) },
                        onClick = { dialog = LiveDialog.NameEditor }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_auto_clean_channel_names),
                        context.getString(R.string.iptv_settings_auto_clean_channel_names_summary),
                        s.cleanChannelNames,
                        { update { it.copy(cleanChannelNames = !it.cleanChannelNames) } }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_also_clean_group_names),
                        context.getString(R.string.iptv_settings_take_the_same_words_off_group_names_too),
                        s.cleanGroupNames,
                        { update { it.copy(cleanGroupNames = !it.cleanGroupNames) } }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_clean_vod_group_names),
                        context.getString(R.string.iptv_settings_clean_vod_group_names_description),
                        s.cleanVodGroupNames,
                        { update { it.copy(cleanVodGroupNames = !it.cleanVodGroupNames) } }
                    )
                    if (s.nameRemovals.isBlank()) {
                        SettingsActionRow(
                            context.getString(R.string.iptv_settings_add_common_prefixes_suffixes),
                            context.getString(R.string.iptv_settings_fills_in_1_s, com.nuvio.tv.livetv.model.ChannelNameEditor.COMMON),
                            onClick = { update { it.copy(nameRemovals = com.nuvio.tv.livetv.model.ChannelNameEditor.COMMON) } }
                        )
                    }
                    SubHeading(context.getString(R.string.iptv_settings_hidden_your_groups))
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_hide_stray_entries),
                        context.getString(R.string.iptv_settings_hide_stray_entries_desc),
                        s.hideStrayEntries,
                        { viewModel.toggleHideStrayEntries() }
                    )
                    SettingsActionRow(context.getString(R.string.iptv_settings_hidden_channels), context.getString(R.string.iptv_settings_channels_you_hid_select_one_to_show_it), "${user.hiddenChannels.size}", leadingIcon = Icons.Default.VisibilityOff, onClick = { dialog = LiveDialog.HiddenChannels })
                    SettingsActionRow(context.getString(R.string.iptv_settings_hidden_groups), context.getString(R.string.iptv_settings_groups_you_hid_select_one_to_show_it), "${user.hiddenGroups.size}", leadingIcon = Icons.Default.VisibilityOff, onClick = { dialog = LiveDialog.HiddenGroups })
                    SettingsActionRow(context.getString(R.string.iptv_settings_my_groups), context.getString(R.string.iptv_settings_groups_you_created_select_one_to_delete_it), "${user.customGroups.size}", onClick = { dialog = LiveDialog.CustomGroups })
                    SettingsActionRow(stringResource(R.string.live_tv_list_channels_title), stringResource(R.string.live_tv_list_channels_desc), "${com.nuvio.tv.livetv.lists.ListChannels.channels.value.size}", onClick = { dialog = LiveDialog.ListChannels })
                    SubHeading(context.getString(R.string.iptv_settings_clear_reset))
                    SettingsActionRow(context.getString(R.string.iptv_settings_clear_favorites), context.getString(R.string.iptv_settings_removes_every_channel_from_favorites), "${user.favorites.size}", onClick = {
                        confirm(context.getString(R.string.iptv_settings_clear_favorites_2), context.getString(R.string.iptv_settings_every_channel_is_taken_out_of_favorites), context.getString(R.string.action_clear)) { viewModel.clearFavorites() }
                    })
                    SettingsActionRow(context.getString(R.string.iptv_settings_clear_recently_watched), context.getString(R.string.iptv_settings_empties_the_recently_watched_group), "${user.recent.size}", onClick = {
                        confirm(context.getString(R.string.iptv_settings_clear_recently_watched_2), context.getString(R.string.iptv_settings_the_recently_watched_group_is_emptied), context.getString(R.string.action_clear)) { viewModel.clearRecent() }
                    })
                    SettingsActionRow(
                        context.getString(R.string.iptv_settings_reset_channel_names_numbers), context.getString(R.string.iptv_settings_puts_back_the_names_and_numbers_from_your),
                        "${(user.channelNames.keys + user.channelNumbers.keys).size}",
                        onClick = {
                            confirm(context.getString(R.string.iptv_settings_reset_channel_names_and_numbers), context.getString(R.string.iptv_settings_every_channel_you_renamed_or_renumbered_goes_back), context.getString(R.string.iptv_settings_reset)) { viewModel.resetChannelEdits() }
                        }
                    )
                    SettingsActionRow(context.getString(R.string.iptv_settings_reset_group_names_order), context.getString(R.string.iptv_settings_puts_back_the_group_names_and_order_from), onClick = {
                        confirm(context.getString(R.string.iptv_settings_reset_group_names_and_order), context.getString(R.string.iptv_settings_renamed_groups_get_their_playlist_names_back_and), context.getString(R.string.iptv_settings_reset)) { viewModel.resetGroupEdits() }
                    })
                    SettingsActionRow(
                        context.getString(R.string.iptv_settings_reset_channel_order), context.getString(R.string.iptv_settings_undoes_reorder_channels_in_every_group),
                        "${user.channelOrder.size}", onClick = {
                            confirm(context.getString(R.string.iptv_settings_reset_channel_order_2), context.getString(R.string.iptv_settings_every_group_goes_back_to_its_normal_channel), context.getString(R.string.iptv_settings_reset)) { viewModel.resetChannelOrder() }
                        }
                    )
                    SettingsActionRow(
                        context.getString(R.string.iptv_settings_remove_copied_channels), context.getString(R.string.iptv_settings_takes_out_every_channel_you_copied_into_another),
                        "${user.channelCopies.values.sumOf { it.size }}", onClick = {
                            confirm(context.getString(R.string.iptv_settings_remove_copied_channels_2), context.getString(R.string.iptv_settings_every_channel_you_copied_into_another_group_is), context.getString(R.string.iptv_settings_remove)) { viewModel.clearChannelCopies() }
                        }
                    )
                    SettingsActionRow(
                        context.getString(R.string.iptv_settings_reset_epg_assignments),
                        context.getString(R.string.iptv_settings_channels_you_assigned_a_guide_to_go_back),
                        "${user.epgOverrides.size}",
                        onClick = {
                            confirm(context.getString(R.string.iptv_settings_reset_epg_assignments_2), context.getString(R.string.iptv_settings_every_channel_you_assigned_a_guide_to_or), context.getString(R.string.iptv_settings_reset)) { viewModel.resetEpgAssignments() }
                        }
                    )
                }
            }

            // ------------------------------------------------------------ Groups
            if (show(LiveTvPage.MAIN)) item(key = "groups") {
                LiveSection(
                    title = context.getString(R.string.iptv_settings_groups),
                    summary = context.getString(R.string.iptv_settings_the_group_list_on_the_left_of_the),
                    icon = Icons.Default.Folder,
                    open = "groups" in open,
                    onToggle = { toggle("groups") }
                ) {
                    SubHeading(context.getString(R.string.iptv_settings_built_in_groups))
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_show_favorites),
                        context.getString(R.string.iptv_settings_the_group_of_channels_you_ve_marked_as),
                        s.showFavoritesGroup,
                        { update { it.copy(showFavoritesGroup = !it.showFavoritesGroup) } }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_show_recently_watched),
                        context.getString(R.string.iptv_settings_the_group_of_channels_you_watched_last),
                        s.showRecentGroup,
                        { update { it.copy(showRecentGroup = !it.showRecentGroup) } }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_show_all_channels),
                        context.getString(R.string.iptv_settings_the_group_with_every_channel_in_it),
                        s.showAllChannelsGroup,
                        { update { it.copy(showAllChannelsGroup = !it.showAllChannelsGroup) } }
                    )
                    SubHeading(context.getString(R.string.iptv_settings_the_list))
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_group_by_playlist),
                        context.getString(R.string.iptv_settings_with_more_than_one_playlist_each_playlist_s),
                        s.groupPlaylistHeadings,
                        { update { it.copy(groupPlaylistHeadings = !it.groupPlaylistHeadings) } }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_show_channel_counts),
                        context.getString(R.string.iptv_settings_the_number_of_channels_next_to_each_group),
                        s.showGroupCounts,
                        { update { it.copy(showGroupCounts = !it.showGroupCounts) } }
                    )
                    // The flag or icon in front of each group.
                    SettingsToggleRow(
                        context.getString(R.string.mui_set_group_icons),
                        context.getString(R.string.mui_set_group_icons_summary),
                        s.groupIcons,
                        { update { it.copy(groupIcons = !it.groupIcons) } }
                    )
                    SettingsActionRow(
                        title = context.getString(R.string.iptv_settings_group_order),
                        subtitle = context.getString(R.string.iptv_settings_how_the_group_list_is_sorted_your_order),
                        value = when (s.groupSort) { "playlist" -> context.getString(R.string.iptv_settings_playlist_order); "name" -> context.getString(R.string.iptv_settings_name_a_z); else -> context.getString(R.string.iptv_settings_your_order) },
                        onClick = {
                            update { st -> st.copy(groupSort = when (st.groupSort) { "custom" -> "playlist"; "playlist" -> "name"; else -> "custom" }) }
                        }
                    )
                    SubHeading(context.getString(R.string.iptv_settings_channels_in_a_group))
                    SettingsToggleRow(
                        context.getString(R.string.iptv_group_duplicate_channels),
                        context.getString(R.string.iptv_group_duplicate_channels_hint),
                        s.groupDuplicateChannels,
                        { update { it.copy(groupDuplicateChannels = !it.groupDuplicateChannels) } }
                    )
                    if (s.groupDuplicateChannels) ChannelChecksSetting(viewModel.channelChecksRepository)
                    SettingsActionRow(
                        title = context.getString(R.string.iptv_settings_channel_order),
                        subtitle = context.getString(R.string.iptv_settings_how_channels_are_sorted_in_every_group_favorites),
                        value = when (s.channelSort) {
                            ChannelSort.PLAYLIST -> context.getString(R.string.iptv_settings_playlist_order)
                            ChannelSort.NUMBER -> context.getString(R.string.iptv_settings_channel_number)
                            ChannelSort.NAME -> context.getString(R.string.iptv_settings_name)
                        },
                        onClick = { dialog = LiveDialog.SortChoice }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_number_channels_1_2_3_in_each_group),
                        context.getString(R.string.iptv_settings_replaces_the_playlist_s_numbers_with_each_channel),
                        s.sequentialNumbers,
                        { update { it.copy(sequentialNumbers = !it.sequentialNumbers) } }
                    )
                }
            }

            // ------------------------------------------------------------ On Demand
            if (show(LiveTvPage.ON_DEMAND)) item(key = "on_demand") {
                LiveSection(
                    title = context.getString(R.string.iptv_settings_on_demand),
                    summary = when {
                        onDemandStatus.loading -> context.getString(R.string.iptv_settings_importing_movies_and_series)
                        !onDemandHas -> context.getString(R.string.iptv_settings_nothing_imported_yet)
                        else -> context.getString(R.string.iptv_settings_movies_series_imported) + when {
                            !s.onDemandEnabled -> context.getString(R.string.iptv_settings_switched_off)
                            s.onDemandInSidebar && !com.nuvio.tv.mobile.rememberIsMobileView() -> context.getString(R.string.iptv_settings_in_the_side_menu)
                            else -> ""
                        }
                    },
                    icon = Icons.Default.Movie,
                    open = "on_demand" in open,
                    onToggle = { toggle("on_demand") },
                    focusFirst = firstFocus(LiveTvPage.ON_DEMAND)
                ) {
                    Text(
                        text = context.getString(R.string.iptv_settings_movies_and_series_from_xtream_logins_with_movies),
                        style = MaterialTheme.typography.bodySmall,
                        color = NuvioTheme.colors.TextSecondary,
                        modifier = Modifier.padding(horizontal = NuvioTheme.spacing.lg, vertical = NuvioTheme.spacing.sm)
                    )
                    if (onDemandStatus.loading) LoadingLine(onDemandStatus.message ?: context.getString(R.string.iptv_settings_importing_movies_and_series))
                    SubHeading(context.getString(R.string.iptv_settings_providers))
                    SettingsActionRow(
                        context.getString(R.string.iptv_settings_update_movies_series_now),
                        onDemandStatus.message?.takeIf { !onDemandStatus.loading } ?: if (onDemandHas) context.getString(R.string.iptv_settings_imported_updates_once_a_day_by_itself) else context.getString(R.string.iptv_settings_nothing_imported_yet),
                        onClick = { viewModel.onDemand.refreshNow() }
                    )
                    // One switch per Xtream login (logins added before On Demand start switched off).
                    playlists.filter { it.hasVod }.forEach { pl ->
                        SettingsToggleRow(
                            context.getString(R.string.iptv_settings_movies_series_from_1_s, pl.name),
                            if (pl.importVod) context.getString(R.string.iptv_settings_included) else context.getString(R.string.iptv_settings_not_included_switch_on_to_import_this_provider),
                            pl.importVod,
                            { viewModel.savePlaylist(pl.copy(importVod = !pl.importVod, vodSwitchSet = true)) }
                        )
                    }
                    SubHeading(context.getString(R.string.iptv_settings_browsing))
                    var pickingSort by remember { mutableStateOf(false) }
                    val defaultSort = com.nuvio.tv.livetv.ondemand.VodSort.parse(s.vodDefaultSort)?.first
                        ?: com.nuvio.tv.livetv.ondemand.VodSort.DEFAULT
                    SettingsActionRow(
                        title = context.getString(R.string.iptv_settings_default_sort_order),
                        subtitle = context.getString(R.string.iptv_settings_how_each_group_is_sorted_unless_you_pick),
                        value = stringResource(com.nuvio.tv.livetv.ondemand.vodSortLabelResource(defaultSort)),
                        onClick = { pickingSort = true }
                    )
                    if (pickingSort) com.nuvio.tv.livetv.ondemand.VodSortPicker(
                        title = context.getString(R.string.iptv_settings_default_sort_order),
                        current = defaultSort,
                        onPick = { picked ->
                            pickingSort = false
                            val p = picked ?: com.nuvio.tv.livetv.ondemand.VodSort.DEFAULT
                            update { it.copy(vodDefaultSort = com.nuvio.tv.livetv.ondemand.VodSort.encode(p)) }
                        },
                        onDismiss = { pickingSort = false }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_merge_duplicates),
                        context.getString(R.string.iptv_settings_shows_each_movie_or_series_once_even_when),
                        s.vodMergeDuplicates,
                        { update { it.copy(vodMergeDuplicates = !it.vodMergeDuplicates) } }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_hide_non_english_titles),
                        context.getString(R.string.iptv_settings_hide_non_english_titles_sub),
                        s.vodHideNonEnglish,
                        { update { it.copy(vodHideNonEnglish = !it.vodHideNonEnglish) } }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_play_straight_from_my_provider),
                        context.getString(R.string.iptv_settings_play_on_a_title_opened_from_on_demand),
                        s.onDemandPlayDirect,
                        { update { it.copy(onDemandPlayDirect = !it.onDemandPlayDirect) } }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_use_posters_from_my_addons),
                        context.getString(R.string.iptv_settings_your_addons_posters_where_they_have_the_title),
                        s.onDemandAddonPosters,
                        { update { it.copy(onDemandAddonPosters = !it.onDemandAddonPosters) } }
                    )
                    SettingsActionRow(
                        context.getString(R.string.iptv_settings_show_hidden_categories), context.getString(R.string.iptv_settings_brings_back_every_on_demand_category_you_hid),
                        "${user.vodHiddenCategories.size}", onClick = {
                            confirm(context.getString(R.string.iptv_settings_show_hidden_categories_2), context.getString(R.string.iptv_settings_every_on_demand_category_you_hid_comes_back), context.getString(R.string.iptv_settings_show)) { viewModel.clearVodHidden() }
                        }
                    )
                }
            }

            // ------------------------------------------------------------ Watching
            if (show(LiveTvPage.PLAYBACK)) item(key = "watching") {
                LiveSection(
                    title = context.getString(R.string.iptv_settings_opening_channel_surfing),
                    summary = context.getString(R.string.iptv_settings_opening_live_tv_changing_channels_the_info_bar),
                    icon = Icons.Default.PlayCircleFilled,
                    open = "watching" in open,
                    onToggle = { toggle("watching") },
                    focusFirst = firstFocus(LiveTvPage.PLAYBACK),
                ) {
                    SubHeading(context.getString(R.string.iptv_settings_opening_live_tv))
                    SettingsActionRow(
                        title = context.getString(R.string.iptv_settings_open_live_tv_on),
                        subtitle = context.getString(R.string.iptv_settings_open_live_tv_on_summary),
                        value = openGroupLabel(context, s.openGroup),
                        onClick = { dialog = LiveDialog.OpenGroupChoice }
                    )
                    // Which tab (Guide or Channels) Live TV opens on.
                    SettingsActionRow(
                        title = context.getString(R.string.mui_set_open_tab),
                        subtitle = context.getString(R.string.mui_set_open_tab_summary),
                        value = context.getString(when (s.openLiveTvTab) { "channels" -> R.string.mui_channels; "last" -> R.string.mui_set_open_tab_last; else -> R.string.mui_guide }),
                        onClick = { update { it.copy(openLiveTvTab = com.nuvio.tv.livetv.modern.modernNext(it.openLiveTvTab, listOf("guide", "channels", "last"))) } }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_play_last_channel_in_the_preview),
                        context.getString(R.string.iptv_settings_opening_live_tv_starts_the_channel_you_watched),
                        s.resumeLastInPreview,
                        { update { it.copy(resumeLastInPreview = !it.resumeLastInPreview) } }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_start_in_full_screen),
                        context.getString(R.string.iptv_settings_the_first_time_you_open_live_tv_after),
                        s.autoPlayLastChannel,
                        { update { it.copy(autoPlayLastChannel = !it.autoPlayLastChannel) } }
                    )
                    SubHeading(context.getString(R.string.home_live_heading))
                    SettingsToggleRow(
                        context.getString(R.string.home_live_keep),
                        context.getString(R.string.home_live_keep_hint),
                        s.keepLiveOnHome,
                        { update { it.copy(keepLiveOnHome = !it.keepLiveOnHome) } }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.home_live_rows),
                        context.getString(R.string.home_live_rows_hint),
                        s.previewHomeChannels,
                        { update { it.copy(previewHomeChannels = !it.previewHomeChannels) } }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.home_live_mute),
                        context.getString(R.string.home_live_mute_hint),
                        s.muteHomePreview,
                        { update { it.copy(muteHomePreview = !it.muteHomePreview) } }
                    )
                    SettingsActionRow(
                        title = context.getString(R.string.home_live_timeout),
                        subtitle = context.getString(R.string.home_live_timeout_hint),
                        value = if (s.homePreviewMinutes > 0) context.getString(R.string.iptv_gear_sleep_minutes, s.homePreviewMinutes)
                            else context.getString(R.string.home_live_never),
                        onClick = { update { it.copy(homePreviewMinutes = when (it.homePreviewMinutes) {
                            0 -> 5
                            5 -> 15
                            15 -> 30
                            30 -> 60
                            else -> 0
                        }) } }
                    )
                    SubHeading(context.getString(R.string.iptv_settings_moving_around))
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_simple_live_tv),
                        context.getString(R.string.iptv_settings_simple_live_tv_description),
                        s.simpleLiveTv,
                        { update { it.copy(simpleLiveTv = !it.simpleLiveTv) } }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_ok_opens_full_screen),
                        context.getString(R.string.iptv_settings_ok_on_a_show_goes_straight_to_full),
                        s.openFullscreenOnSelect,
                        { update { it.copy(openFullscreenOnSelect = !it.openFullscreenOnSelect) } }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_land_on_channel_names_like_a_cable_box),
                        context.getString(R.string.iptv_settings_picking_a_group_lands_on_the_channel_names),
                        s.browseByChannelName,
                        { update { it.copy(browseByChannelName = !it.browseByChannelName) } }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_groups_on_hold_left),
                        context.getString(R.string.iptv_settings_groups_on_hold_left_hint),
                        s.groupsOnHoldLeft,
                        { update { it.copy(groupsOnHoldLeft = !it.groupsOnHoldLeft) } }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_overlay_mode),
                        context.getString(R.string.iptv_settings_left_while_watching_shows_channels_and_schedules_over),
                        s.overlayMode,
                        { update { it.copy(overlayMode = !it.overlayMode) } }
                    )
                    // Shown either way: it also covers the Backups lists and the Multiview picker.
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_overlay_keep_list_open_when_changing_channel),
                        context.getString(R.string.iptv_settings_ok_on_another_channel_switches_to_it_and),
                        s.overlayKeepOpen,
                        { update { it.copy(overlayKeepOpen = !it.overlayKeepOpen) } }
                    )
                    if (s.overlayMode) {
                        SettingsToggleRow(
                            context.getString(R.string.iptv_settings_overlay_show_schedule_and_details_beside_the_list),
                            context.getString(R.string.iptv_settings_the_highlighted_channel_s_upcoming_shows_and_what),
                            s.overlayShowDetails,
                            { update { it.copy(overlayShowDetails = !it.overlayShowDetails) } }
                        )
                    }
                    SettingsActionRow(
                        title = context.getString(R.string.iptv_settings_channel_up_down_moves_within),
                        subtitle = context.getString(R.string.iptv_settings_which_channels_up_and_down_or_ch_and),
                        value = if (s.zapMode == ZapMode.GROUP) context.getString(R.string.iptv_settings_current_group) else context.getString(R.string.iptv_settings_all_channels),
                        onClick = { dialog = LiveDialog.ZapModeChoice }
                    )
                    SettingsActionRow(
                        title = context.getString(R.string.live_tv_channels_ahead),
                        subtitle = context.getString(R.string.live_tv_channels_ahead_sub, context.getString(R.string.iptv_settings_rewind_anytime)),
                        value = if (s.channelsAhead == 0) context.getString(R.string.iptv_settings_off) else "${s.channelsAhead}",
                        onClick = { update { it.copy(channelsAhead = (it.channelsAhead + 1) % 3) } }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_channel_surfing_browse_before_switching),
                        context.getString(R.string.iptv_settings_up_down_and_ch_ch_show_what_s),
                        s.channelSurf,
                        { update { it.copy(channelSurf = !it.channelSurf) } }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_reverse_channel_up_down),
                        context.getString(R.string.iptv_settings_up_goes_to_the_previous_channel_instead_of),
                        s.reverseZap,
                        { update { it.copy(reverseZap = !it.reverseZap) } }
                    )
                    SettingsActionRow(
                        title = context.getString(R.string.iptv_settings_quick_channels),
                        subtitle = context.getString(R.string.iptv_settings_shortcuts_under_the_play_bar_press_ok_while),
                        value = if (!com.nuvio.tv.livetv.model.PanelRowLists.shown(s)) context.getString(R.string.playback_afr_off) else {
                            val n = com.nuvio.tv.livetv.model.PanelRowLists.parse(s).count { it.on }
                            if (n == 1) context.getString(R.string.iptv_settings_1_list) else context.getString(R.string.iptv_settings_1_s_lists, n)
                        },
                        onClick = { dialog = LiveDialog.ChannelRow }
                    )
                    SettingsActionRow(
                        title = context.getString(R.string.iptv_backup_order_title),
                        subtitle = context.getString(R.string.iptv_backup_order_row_subtitle),
                        value = backupGroupByLabel(s),
                        onClick = { dialog = LiveDialog.BackupOrder }
                    )
                    SettingsActionRow(
                        title = context.getString(R.string.iptv_settings_info_bar_stays_for),
                        subtitle = context.getString(R.string.iptv_settings_how_long_the_show_info_stays_on_screen),
                        value = context.getString(R.string.iptv_settings_1_s_seconds, s.infoBannerSeconds),
                        onClick = { dialog = LiveDialog.BannerTime }
                    )
                }
            }

            // ------------------------------------------------------------ Picture, Sound & Clock
            if (show(LiveTvPage.PLAYBACK)) item(key = "picture") {
                LiveSection(
                    title = context.getString(R.string.iptv_settings_picture_sound_clock),
                    summary = context.getString(R.string.iptv_settings_the_clock_frame_rate_pausing_and_catch_up),
                    icon = Icons.Default.PlayCircleFilled,
                    open = "picture" in open,
                    onToggle = { toggle("picture") }
                ) {
                    SubHeading(context.getString(R.string.iptv_settings_on_screen_clock))
                    SettingsActionRow(
                        title = context.getString(R.string.iptv_settings_show_clock),
                        subtitle = context.getString(R.string.iptv_settings_a_clock_in_the_corner_while_you_watch),
                        value = clockModes(context).firstOrNull { it.first == s.clockMode }?.second ?: context.getString(R.string.iptv_settings_with_player_controls),
                        onClick = { dialog = LiveDialog.ClockMode }
                    )
                    if (s.clockMode == "always") {
                        SettingsActionRow(
                            title = context.getString(R.string.iptv_settings_clock_position),
                            subtitle = context.getString(R.string.iptv_settings_which_corner_of_the_screen),
                            value = clockPositions(context).firstOrNull { it.first == s.clockPosition }?.second ?: context.getString(R.string.iptv_settings_top_right),
                            onClick = { dialog = LiveDialog.ClockPosition }
                        )
                        SettingsActionRow(
                            title = context.getString(R.string.iptv_settings_clock_size),
                            subtitle = context.getString(R.string.iptv_settings_how_big_the_time_is),
                            value = clockSizes(context).firstOrNull { it.first == s.clockSize }?.second ?: context.getString(R.string.iptv_settings_medium),
                            onClick = { dialog = LiveDialog.ClockSize }
                        )
                        SettingsActionRow(
                            title = context.getString(R.string.iptv_settings_clock_opacity),
                            subtitle = context.getString(R.string.iptv_settings_lower_is_more_see_through_so_it_doesn),
                            value = "${s.clockOpacity}%",
                            onClick = { dialog = LiveDialog.ClockOpacity }
                        )
                        SettingsToggleRow(
                            context.getString(R.string.iptv_settings_clock_background),
                            context.getString(R.string.iptv_settings_a_soft_dark_box_behind_the_time_so),
                            s.clockBackground,
                            { update { it.copy(clockBackground = !it.clockBackground) } }
                        )
                    }
                    SubHeading(context.getString(R.string.iptv_settings_picture_sound))
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_captions_on_by_default),
                        context.getString(R.string.iptv_settings_turns_captions_on_when_a_channel_has_them),
                        s.captionsByDefault,
                        { update { it.copy(captionsByDefault = !it.captionsByDefault) } }
                    )
                    val appearance = s.subtitleAppearance
                    SliderSettingsItem(
                        title = context.getString(R.string.live_tv_subtitle_size),
                        value = appearance.sizePercent,
                        valueText = context.getString(R.string.live_tv_subtitle_size_percent, appearance.sizePercent),
                        minValue = LiveSubtitleAppearance.SIZE_RANGE.first,
                        maxValue = LiveSubtitleAppearance.SIZE_RANGE.last,
                        step = LiveSubtitleAppearance.SIZE_STEP,
                        onValueChange = { size ->
                            update { it.copy(subtitleAppearance = it.subtitleAppearance.copy(sizePercent = size)) }
                        }
                    )
                    val position = appearance.verticalOffsetPercent
                    SliderSettingsItem(
                        title = context.getString(R.string.live_tv_subtitle_position),
                        value = position,
                        valueText = when {
                            position > 0 -> context.getString(R.string.live_tv_subtitle_position_higher, position)
                            position < 0 -> context.getString(R.string.live_tv_subtitle_position_lower, -position)
                            else -> context.getString(R.string.live_tv_subtitle_position_default)
                        },
                        minValue = LiveSubtitleAppearance.VERTICAL_OFFSET_RANGE.first,
                        maxValue = LiveSubtitleAppearance.VERTICAL_OFFSET_RANGE.last,
                        step = LiveSubtitleAppearance.VERTICAL_OFFSET_STEP,
                        onValueChange = { offset ->
                            update {
                                it.copy(subtitleAppearance = it.subtitleAppearance.copy(verticalOffsetPercent = offset))
                            }
                        }
                    )
                    // Audio sync is set per channel from the play bar's Audio page; here it can be cleared everywhere.
                    com.nuvio.tv.livetv.player.ChannelAudioSync.init(context)
                    val audioSynced = com.nuvio.tv.livetv.player.ChannelAudioSync.values.collectAsState().value.size
                    SettingsActionRow(
                        title = context.getString(R.string.iptv_audio_sync_settings),
                        subtitle = context.getString(R.string.iptv_audio_sync_settings_hint),
                        value = if (audioSynced == 0) context.getString(R.string.iptv_audio_sync_none)
                            else context.getString(R.string.iptv_audio_sync_reset_all, audioSynced),
                        onClick = { if (audioSynced > 0) com.nuvio.tv.livetv.player.ChannelAudioSync.clearAll() }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_audio_passthrough),
                        context.getString(R.string.iptv_settings_sends_dolby_audio_untouched_to_your_tv_or),
                        s.audioPassthrough,
                        { update { it.copy(audioPassthrough = !it.audioPassthrough) } }
                    )
                    if (!com.nuvio.tv.mobile.rememberIsPhoneDevice()) SettingsActionRow(
                        title = context.getString(R.string.iptv_settings_match_frame_rate),
                        subtitle = context.getString(R.string.iptv_settings_switches_the_tv_to_the_video_s_frame),
                        value = frameRateModes(context).firstOrNull { it.first == s.frameRateMode }?.second ?: context.getString(R.string.playback_afr_off),
                        onClick = { dialog = LiveDialog.FrameRate }
                    )
                    if (s.frameRateMode != "OFF" && !com.nuvio.tv.mobile.rememberIsPhoneDevice()) SettingsToggleRow(
                        context.getString(R.string.playback_resolution_matching),
                        context.getString(R.string.playback_resolution_matching_sub),
                        s.matchResolution,
                        { update { it.copy(matchResolution = !it.matchResolution) } }
                    )
                    SubHeading(context.getString(R.string.iptv_settings_pause_catch_up))
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_pause_and_rewind_live_tv),
                        context.getString(R.string.iptv_settings_on_channels_without_catch_up_pausing_records_the),
                        s.timeshiftEnabled,
                        { update { it.copy(timeshiftEnabled = !it.timeshiftEnabled) } }
                    )
                    if (s.timeshiftEnabled) SettingsToggleRow(
                        context.getString(R.string.iptv_settings_rewind_anytime),
                        context.getString(R.string.iptv_settings_full_screen_channels_keep_a_rolling_recording_so),
                        s.rewindAlways,
                        { update { it.copy(rewindAlways = !it.rewindAlways) } }
                    )
                    if (s.timeshiftEnabled) {
                        // Longer buffers when recordings go to a USB drive (far more room).
                        val onDrive = s.recordingStorage.isNotEmpty()
                        // 10 minutes by default: Fire TV Sticks and similar have little free space.
                        val lengths = if (onDrive) listOf(10, 15, 30, 60, 120, 240) else listOf(10, 15, 30, 60, 120)
                        SettingsActionRow(
                            title = context.getString(R.string.iptv_settings_keep_up_to),
                            subtitle = context.getString(R.string.iptv_settings_how_far_back_you_can_go_saved_to),
                            value = context.getString(R.string.iptv_settings_buffer_estimate, context.resources.getQuantityString(R.plurals.iptv_settings_minutes_short, s.timeshiftMinutes, s.timeshiftMinutes), (s.timeshiftMinutes * 35).let { mb -> if (mb >= 1000) context.getString(R.string.iptv_settings_1f_gb, mb / 1024f) else context.getString(R.string.iptv_settings_1_s_mb, mb) }),
                            onClick = {
                                update { st ->
                                    val i = lengths.indexOf(st.timeshiftMinutes)
                                    st.copy(timeshiftMinutes = lengths[if (i < 0) 1 else (i + 1) % lengths.size])
                                }
                            }
                        )
                    }
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_faster_catch_up_skipping),
                        context.getString(R.string.iptv_settings_saves_a_replay_to_the_device_while_you),
                        s.catchupCache,
                        { update { it.copy(catchupCache = !it.catchupCache) } }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_prefer_hls_for_catch_up),
                        context.getString(R.string.iptv_settings_asks_xtream_providers_for_replays_in_hls_m3u8),
                        s.catchupPreferHls,
                        { viewModel.setCatchupPreferHls(!s.catchupPreferHls) }
                    )
                    SettingsNote(context.getString(R.string.iptv_settings_catch_up_time_shift_is_set_for_each))
                    SubHeading(context.getString(R.string.iptv_settings_connection))
                    SettingsActionRow(
                        title = context.getString(R.string.iptv_settings_buffer_size),
                        subtitle = context.getString(R.string.iptv_settings_larger_rides_out_a_slow_connection_or_provider),
                        value = when (s.bufferSize) { "none" -> context.getString(R.string.iptv_settings_none); "small" -> context.getString(R.string.iptv_settings_small); "large" -> context.getString(R.string.iptv_settings_large); "xlarge" -> context.getString(R.string.iptv_settings_extra_large_2); else -> context.getString(R.string.iptv_settings_normal) },
                        onClick = {
                            update { st -> st.copy(bufferSize = when (st.bufferSize) { "none" -> "small"; "small" -> "normal"; "normal" -> "large"; "large" -> "xlarge"; else -> "none" }) }
                        }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_adaptive_live_buffer),
                        context.getString(R.string.iptv_settings_adaptive_live_buffer_description),
                        s.adaptiveLiveBufferEnabled,
                        { update { it.copy(adaptiveLiveBufferEnabled = !it.adaptiveLiveBufferEnabled) } }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_reconnect_automatically),
                        context.getString(R.string.iptv_settings_tries_the_stream_again_by_itself_if_it),
                        s.autoReconnect,
                        { update { it.copy(autoReconnect = !it.autoReconnect) } }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_switch_to_a_backup_channel),
                        context.getString(R.string.iptv_settings_backup_channel_description),
                        s.autoBackupChannel,
                        { update { it.copy(autoBackupChannel = !it.autoBackupChannel) } }
                    )
                }
            }

            // ------------------------------------------------------------ Guide Listings
            if (show(LiveTvPage.GUIDE)) item(key = "listings") {
                LiveSection(
                    title = context.getString(R.string.iptv_settings_guide_listings),
                    summary = context.getString(R.string.iptv_settings_how_far_the_guide_reaches),
                    icon = Icons.Default.Schedule,
                    open = "listings" in open,
                    onToggle = { toggle("listings") },
                    focusFirst = firstFocus(LiveTvPage.GUIDE)
                ) {
                    SettingsActionRow(
                        context.getString(R.string.iptv_settings_days_ahead), context.getString(R.string.iptv_settings_how_far_into_the_future_the_guide_keeps),
                        if (s.epgFutureDays == 1) context.getString(R.string.iptv_settings_1_day) else context.getString(R.string.iptv_settings_1_s_days, s.epgFutureDays), onClick = { dialog = LiveDialog.FutureDays }
                    )
                    SettingsActionRow(
                        context.getString(R.string.iptv_settings_past_shows_kept), context.getString(R.string.iptv_settings_how_far_back_the_guide_keeps_shows_for),
                        hoursLabel(context, s.epgPastHours), onClick = { dialog = LiveDialog.PastHours }
                    )
                    SettingsNote(context.getString(R.string.iptv_settings_guide_time_shift_is_set_for_each_guide))
                    val clearContext = androidx.compose.ui.platform.LocalContext.current
                    SettingsActionRow(
                        context.getString(R.string.iptv_settings_clear_posters_and_show_info),
                        context.getString(R.string.iptv_settings_forgets_the_posters_and_show_info_found_for),
                        onClick = {
                            confirm(
                                context.getString(R.string.iptv_settings_clear_posters_and_show_info_2),
                                context.getString(R.string.iptv_settings_live_tv_forgets_every_poster_and_show_description),
                                context.getString(R.string.action_clear)
                            ) {
                                viewModel.clearPosterData()
                                android.widget.Toast.makeText(clearContext, context.getString(R.string.iptv_settings_posters_and_show_info_cleared), android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }

            // ------------------------------------------------------------ Home Screen & Nuvio
            if (show(LiveTvPage.INTEGRATION)) item(key = "nuvio") {
                LiveSection(
                    title = context.getString(R.string.iptv_settings_home_screen_nuvio),
                    summary = context.getString(R.string.iptv_settings_the_live_tv_row_inside_nuvio_s_home),
                    icon = Icons.Default.Home,
                    open = "nuvio" in open,
                    onToggle = { toggle("nuvio") },
                    focusFirst = firstFocus(LiveTvPage.INTEGRATION)
                ) {
                    // ---- Live TV row on the home screen
                    // On or off for the Nuvio profile in use (each profile has its own choice).
                    val homeProfileContext = androidx.compose.ui.platform.LocalContext.current
                    val homeProfileId by remember {
                        dagger.hilt.android.EntryPointAccessors.fromApplication(
                            homeProfileContext.applicationContext, com.nuvio.tv.livetv.startup.LiveTvStartupEntryPoint::class.java
                        ).profileManager()
                    }.activeProfileId.collectAsStateWithLifecycle()
                    val homeRowOn = homeProfileId !in s.homeRowHiddenProfiles
                    // Options with several choices open a list to pick from (they used to change
                    // to the next choice on every press, like a switch).
                    var picking by remember { mutableStateOf<String?>(null) }
                    val orderChoices = listOf(
                        "yours" to context.getString(R.string.iptv_settings_your_order),
                        "number" to context.getString(R.string.iptv_settings_channel_number),
                        "ending" to context.getString(R.string.iptv_settings_ending_soonest)
                    )
                    when (picking) {
                        "row_order" -> SettingsSingleChoiceDialog(
                            title = context.getString(R.string.iptv_settings_row_order),
                            options = orderChoices.map { (v, t) -> SettingsPickerOption(v, t) },
                            selectedValue = s.homeRowSort.ifBlank { "yours" },
                            onOptionSelected = { v -> picking = null; update { st -> st.copy(homeRowSort = v) } },
                            onDismiss = { picking = null }
                        )
                    }
                    SubHeading(context.getString(R.string.iptv_settings_row_inside_nuvio_s_home_page))
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_live_tv_row_on_the_home_screen),
                        context.getString(R.string.iptv_settings_for_this_profile_tucked_above_your_top_row),
                        homeRowOn,
                        {
                            update { st ->
                                st.copy(
                                    homeRowHiddenProfiles = if (homeProfileId in st.homeRowHiddenProfiles) st.homeRowHiddenProfiles - homeProfileId
                                    else st.homeRowHiddenProfiles + homeProfileId
                                )
                            }
                        }
                    )
                    if (homeRowOn) {
                        SettingsActionRow(
                            title = context.getString(R.string.iptv_settings_channels_in_the_row),
                            subtitle = context.getString(R.string.iptv_settings_which_channels_appear_favorites_recently_watched_or_one),
                            value = when (s.homeRowSource) {
                                "favorites", "" -> context.getString(R.string.iptv_settings_favorites)
                                "recent" -> context.getString(R.string.iptv_settings_recently_watched)
                                else -> user.customGroups.firstOrNull { it.id == s.homeRowSource }?.name ?: context.getString(R.string.iptv_settings_favorites)
                            },
                            onClick = { dialog = LiveDialog.HomeRowSource }
                        )
                        SettingsActionRow(
                            title = context.getString(R.string.iptv_settings_row_title),
                            subtitle = context.getString(R.string.iptv_settings_the_name_shown_above_the_row),
                            value = s.homeRowTitle.ifBlank { context.getString(R.string.iptv_settings_live_tv) },
                            onClick = { dialog = LiveDialog.HomeRowTitle }
                        )
                        SettingsActionRow(
                            title = context.getString(R.string.iptv_settings_row_order),
                            subtitle = context.getString(R.string.iptv_settings_your_order_channel_number_or_the_shows_ending),
                            value = when (s.homeRowSort) { "number" -> context.getString(R.string.iptv_settings_channel_number); "ending" -> context.getString(R.string.iptv_settings_ending_soonest); else -> context.getString(R.string.iptv_settings_your_order) },
                            onClick = { picking = "row_order" }
                        )
                        SettingsToggleRow(
                            context.getString(R.string.iptv_settings_hide_channels_with_no_listings),
                            context.getString(R.string.iptv_settings_leaves_out_channels_showing_only_programming_or_no),
                            s.homeRowHidePlaceholders,
                            { update { it.copy(homeRowHidePlaceholders = !it.homeRowHidePlaceholders) } }
                        )
                        SettingsToggleRow(
                            context.getString(R.string.iptv_settings_ok_opens_the_guide),
                            context.getString(R.string.iptv_settings_off_ok_plays_the_channel_full_screen_on),
                            s.homeRowOpensGuide,
                            { update { it.copy(homeRowOpensGuide = !it.homeRowOpensGuide) } }
                        )
                        SettingsToggleRow(
                            context.getString(R.string.iptv_settings_show_what_s_next),
                            context.getString(R.string.iptv_settings_a_next_9_00_the_news_line_on),
                            s.homeRowShowNext,
                            { update { it.copy(homeRowShowNext = !it.homeRowShowNext) } }
                        )
                        SettingsToggleRow(
                            context.getString(R.string.iptv_settings_compact_cards),
                            context.getString(R.string.iptv_settings_just_the_logo_and_the_show_name),
                            s.homeRowCompact,
                            { update { it.copy(homeRowCompact = !it.homeRowCompact) } }
                        )
                    }
                }
            }

            // ------------------------------------------------------------ Search & Streams
            if (show(LiveTvPage.INTEGRATION)) item(key = "search_streams") {
                var pickingStreamsPosition by remember { mutableStateOf(false) }
                LiveSection(
                    title = context.getString(R.string.iptv_settings_search_streams),
                    summary = context.getString(R.string.iptv_settings_search_order_on_demand_in_streams),
                    icon = Icons.Default.Search,
                    open = "search_streams" in open,
                    onToggle = { toggle("search_streams") }
                ) {
                    SubHeading(context.getString(R.string.iptv_settings_search_results_order))
                    SearchOrderList(
                        order = com.nuvio.tv.livetv.ui.parseSearchOrder(s.searchOrder),
                        onChange = { newOrder -> update { it.copy(searchOrder = newOrder.joinToString(",")) } }
                    )
                    SettingsToggleRow(
                        context.getString(R.string.iptv_settings_preview_channels_behind_search),
                        context.getString(R.string.iptv_settings_ok_on_a_channel_plays_it_behind_the),
                        s.searchPreview,
                        { update { it.copy(searchPreview = !it.searchPreview) } }
                    )
                    SubHeading(context.getString(R.string.iptv_settings_streams_list))
                    OnDemandFirstRow(s.onDemandFirst) { on -> update { it.copy(onDemandFirst = on) } }
                    if (!s.onDemandFirst) { // It stands for these three
                        SettingsToggleRow(
                            context.getString(R.string.iptv_settings_on_demand_in_streams),
                            context.getString(R.string.iptv_settings_your_provider_s_copy_offered_with_your_addon),
                            s.onDemandInStreams,
                            { update { it.copy(onDemandInStreams = !it.onDemandInStreams) } }
                        )
                        SettingsActionRow(
                            title = context.getString(R.string.iptv_settings_on_demand_tab_position),
                            subtitle = context.getString(R.string.iptv_settings_where_its_tab_goes_in_the_stream_list),
                            value = streamsPositionLabel(context, s.onDemandStreamsPosition),
                            onClick = { pickingStreamsPosition = true }
                        )
                        SettingsToggleRow(
                            context.getString(R.string.iptv_settings_let_auto_play_pick_on_demand),
                            context.getString(R.string.iptv_settings_only_when_its_tab_is_first_and_auto),
                            s.onDemandAutoPlay,
                            { update { it.copy(onDemandAutoPlay = !it.onDemandAutoPlay) } }
                        )
                    }
                    if (pickingStreamsPosition) SettingsSingleChoiceDialog(
                        title = context.getString(R.string.iptv_settings_on_demand_tab_position_2),
                        options = listOf("FIRST", "AFTER_FIRST", "LAST").map { SettingsPickerOption(it, streamsPositionLabel(context, it)) },
                        selectedValue = s.onDemandStreamsPosition,
                        onOptionSelected = { v -> update { it.copy(onDemandStreamsPosition = v) }; pickingStreamsPosition = false },
                        onDismiss = { pickingStreamsPosition = false }
                    )
                }
            }

            // ------------------------------------------------------------ Parental Controls
            if (show(LiveTvPage.MAIN)) item(key = "parental") {
                LiveSection(
                    title = context.getString(R.string.iptv_settings_parental_controls),
                    summary = if (hasPin) context.getString(R.string.iptv_settings_on_1_s_locked, user.lockedGroups.size) else context.getString(R.string.playback_afr_off),
                    icon = Icons.Default.Lock,
                    open = "parental" in open,
                    onToggle = { toggle("parental") }
                ) {
                    Text(
                        text = context.getString(R.string.iptv_settings_locked_groups_and_categories_need_the_pin_to),
                        style = MaterialTheme.typography.bodySmall,
                        color = NuvioTheme.colors.TextSecondary,
                        modifier = Modifier.padding(horizontal = NuvioTheme.spacing.lg, vertical = NuvioTheme.spacing.sm)
                    )
                    SettingsActionRow(
                        if (hasPin) context.getString(R.string.iptv_settings_change_pin) else context.getString(R.string.iptv_settings_set_a_pin),
                        if (hasPin) context.getString(R.string.iptv_settings_parental_controls_are_on) else context.getString(R.string.iptv_settings_turns_parental_controls_on),
                        onClick = { pinWrong = false; dialog = if (hasPin) LiveDialog.PinCheck else LiveDialog.PinNew }
                    )
                    if (hasPin) {
                        SettingsToggleRow(
                            context.getString(R.string.iptv_settings_lock_adult_content_automatically),
                            context.getString(R.string.iptv_settings_locks_groups_and_categories_with_names_like_adult),
                            s.lockAdultContent,
                            {
                                if (!s.lockAdultContent) update { it.copy(lockAdultContent = true) }
                                else { pinWrong = false; dialog = LiveDialog.AdultLockOff }
                            }
                        )
                        // Turning it on is free; turning it off needs the PIN (unless already entered).
                        SettingsToggleRow(
                            context.getString(R.string.iptv_settings_lock_playlist_logins),
                            context.getString(R.string.iptv_settings_lock_playlist_logins_description),
                            s.lockLogins,
                            {
                                if (!s.lockLogins) update { it.copy(lockLogins = true) }
                                else withLogins { update { it.copy(lockLogins = false) } }
                            }
                        )
                        SettingsActionRow(
                            context.getString(R.string.iptv_settings_turn_off_parental_controls), context.getString(R.string.iptv_settings_removes_the_pin_your_locked_groups_are_remembered),
                            context.getString(R.string.iptv_settings_1_s_locked, user.lockedGroups.size),
                            onClick = { pinWrong = false; dialog = LiveDialog.PinRemove }
                        )
                    }
                }
            }

            // ------------------------------------------------------------ Reminders
            if (show(LiveTvPage.GUIDE)) item(key = "reminders") {
                LiveSection(
                    title = context.getString(R.string.iptv_settings_reminders),
                    summary = if (user.reminders.isEmpty()) context.getString(R.string.iptv_settings_none_set) else context.getString(R.string.iptv_settings_1_s_upcoming, user.reminders.size),
                    icon = Icons.Default.Notifications,
                    open = "reminders" in open,
                    onToggle = { toggle("reminders") }
                ) {
                    SettingsActionRow(
                        context.getString(R.string.iptv_settings_upcoming_reminders),
                        context.getString(R.string.iptv_settings_set_from_a_show_s_info_in_the),
                        "${user.reminders.size}",
                        onClick = { dialog = LiveDialog.Reminders }
                    )
                }
            }

            // ------------------------------------------------------------ Recordings
            if (show(LiveTvPage.RECORDINGS)) item(key = "recordings") {
                RecordingsSettingsSection(
                    viewModel = viewModel,
                    s = s,
                    open = "recordings" in open,
                    onToggle = { toggle("recordings") },
                    focusFirst = firstFocus(LiveTvPage.RECORDINGS),
                    onRecordPre = { dialog = LiveDialog.RecordPre },
                    onRecordPost = { dialog = LiveDialog.RecordPost },
                    withLogins = ::withLogins,
                    confirm = ::confirm,
                )
            }

            // Downloads (where they save, quality): Settings › Playback › Downloads.

            // ------------------------------------------------------------ Help
            if (show(LiveTvPage.MAIN)) item(key = "help") {
                val crashContext = androidx.compose.ui.platform.LocalContext.current
                LiveSection(
                    title = context.getString(R.string.iptv_settings_help),
                    summary = context.getString(R.string.iptv_settings_crash_report_start_up_report),
                    icon = Icons.AutoMirrored.Filled.Help,
                    open = "help" in open,
                    onToggle = { toggle("help") }
                ) {
                    SettingsActionRow(
                        context.getString(R.string.iptv_settings_crash_report),
                        context.getString(R.string.iptv_settings_the_last_time_the_app_crashed_froze_or),
                        onClick = { com.nuvio.tv.livetv.crash.CrashCatcher.openLastReport(crashContext) }
                    )
                    SettingsActionRow(
                        context.getString(R.string.iptv_settings_start_up_report),
                        context.getString(R.string.iptv_settings_what_live_tv_did_while_loading_this_time),
                        onClick = { dialog = LiveDialog.LoadReport }
                    )
                    // Hidden developer tools: only shown after typing the secret word into the
                    // channel name cleanup (see NameEditor below).
                    if (developerToolsOn) {
                        SubHeading(context.getString(R.string.iptv_settings_developer_tools))
                        SettingsActionRow(
                            context.getString(R.string.iptv_settings_test_poster_lookup),
                            context.getString(R.string.iptv_settings_what_your_addons_return_for_a_title),
                            onClick = { dialog = LiveDialog.PosterTest }
                        )
                        SettingsActionRow(
                            context.getString(R.string.iptv_settings_remote_button_tester),
                            context.getString(R.string.iptv_settings_shows_every_button_the_remote_sends),
                            onClick = { dialog = LiveDialog.ButtonTester }
                        )
                    }
                }
            }
        }
        } // LocalLiveFlat
        } // key(page)
    }

    // ---------------------------------------------------------------- dialogs
    val close = { dialog = null }
    when (val d = dialog) {
        null -> Unit
        LiveDialog.AddM3u -> SourceFormDialog(
            title = context.getString(R.string.iptv_settings_add_m3u_playlist_2),
            fields = listOf(
                FormField(context.getString(R.string.iptv_settings_name), context.getString(R.string.iptv_settings_my_provider)),
                FormField(context.getString(R.string.iptv_settings_playlist_url), "…/playlist.m3u", defaultHttp = true),
                FormField(context.getString(R.string.iptv_settings_guide_link_optional), "http://…/epg.xml.gz"),
                FormField(context.getString(R.string.iptv_settings_user_agent_optional), context.getString(R.string.iptv_settings_leave_empty_for_default))
            ),
            onDismiss = close,
            onSave = { _, _ -> },
            toggle2 = context.getString(R.string.iptv_settings_include_movies_series_on_demand) to true,
            onSaveAll = { v, _, vod, _, sports ->
                if (v[1].isNotBlank()) viewModel.addPlaylist(v[0], v[1], v[3], epgUrl = v[2], importVod = vod, sportsOnly = sports)
                close()
            }
        )
        LiveDialog.AddXtream -> SourceFormDialog(
            title = context.getString(R.string.iptv_settings_add_xtream_codes_login_2),
            fields = listOf(
                FormField(context.getString(R.string.iptv_settings_name), context.getString(R.string.iptv_settings_my_provider)),
                FormField(context.getString(R.string.iptv_settings_server), "host:port", defaultHttp = true),
                FormField(context.getString(R.string.iptv_settings_username), ""),
                FormField(context.getString(R.string.iptv_settings_password), ""),
                FormField(context.getString(R.string.iptv_settings_guide_link_optional), "http://…/epg.xml.gz"),
                FormField(context.getString(R.string.iptv_xtream_backup_hosts), "https://backup.example, http://backup2.example:8080")
            ),
            validate = { values ->
                context.getString(R.string.iptv_xtream_backup_hosts_error)
                    .takeIf { com.nuvio.tv.livetv.model.XtreamBackupHosts.parse(values[5], values[1]) == null }
            },
            onDismiss = close,
            onSave = { _, _ -> },
            toggleLive = context.getString(R.string.iptv_settings_include_tv_channels) to true,
            toggle2 = context.getString(R.string.iptv_settings_include_movies_series_on_demand) to true,
            onSaveAll = { v, _, vod, live, sports ->
                if (v[1].isNotBlank()) viewModel.addXtream(v[0], v[1], v[2], v[3], importVod = vod, importLive = live, epgUrl = v[4], sportsOnly = sports,
                    backupHosts = checkNotNull(com.nuvio.tv.livetv.model.XtreamBackupHosts.parse(v[5], v[1])))
                close()
            }
        )
        LiveDialog.AddStalker -> StalkerSourceDialog(
            onDismiss = close,
            onSave = { name, config, guide, vod, live, epgUrl, sports ->
                viewModel.addStalker(name, config, vod, live, guide, epgUrl, sports)
                close()
            }
        )
        LiveDialog.AddFromPhone -> AddFromPhoneDialog(viewModel = viewModel, onDismiss = close)
        LiveDialog.AddFromAddon -> AddFromAddonDialog(viewModel = viewModel, playlists = playlists, onDismiss = close)
        LiveDialog.AddEpg -> SourceFormDialog(
            title = context.getString(R.string.iptv_settings_add_epg_source_2),
            fields = listOf(
                FormField(context.getString(R.string.iptv_settings_name), context.getString(R.string.iptv_settings_guide)),
                FormField(context.getString(R.string.iptv_settings_xmltv_url), "http://…/epg.xml.gz"),
                FormField(context.getString(R.string.iptv_settings_user_agent_optional), "")
            ),
            onDismiss = close,
            onSave = { v, _ -> if (v[1].isNotBlank()) viewModel.addEpg(v[0], v[1], v[2]); close() }
        )
        is LiveDialog.PlaylistActions -> ActionListDialog(
            title = d.source.name,
            // The account, as the provider last reported it: a line under the name (it can wrap),
            // not a button, since there's nothing to do with it.
            subtitle = accounts[d.source.id]?.let { a ->
                val parts = listOfNotNull(
                    a.status.takeIf { it.isNotBlank() },
                    expiryLabel(context, a)?.let { context.getString(R.string.iptv_settings_expires_1_s_2, it) } ?: context.getString(R.string.iptv_settings_no_expiry_date),
                    a.maxConnections.takeIf { it > 0 }?.let { context.getString(R.string.iptv_settings_1_s_of_2_s_connections_in_use, a.activeConnections, it) }
                )
                context.getString(R.string.iptv_settings_account_details, parts.joinToString(" · "))
            },
            actions = listOfNotNull(
                context.getString(R.string.iptv_settings_edit) to { withLogins { dialog = LiveDialog.EditPlaylist(d.source) } },
                if (d.source.isXtream) context.getString(
                    if (d.source.lineupM3uUrl.isNullOrBlank()) R.string.iptv_settings_xtream_lineup_provider else R.string.iptv_settings_xtream_lineup_m3u
                ) to { withLogins { dialog = LiveDialog.XtreamLineup(d.source) } } else null,
                context.getString(R.string.iptv_settings_update_now) to { viewModel.updatePlaylistNow(playlists.latest(d.source)); close() },
                if (d.source.liveEnabled) context.getString(
                    R.string.iptv_settings_sports_only_value,
                    context.getString(if (d.source.sportsOnly) R.string.iptv_settings_on else R.string.iptv_settings_off)
                ) to {
                    viewModel.setSportsOnly(d.source.id, !d.source.sportsOnly)
                    close()
                } else null,
                (if (d.source.enabled) context.getString(R.string.iptv_settings_disable) else context.getString(R.string.iptv_settings_enable)) to { viewModel.setPlaylistEnabled(d.source.id, !d.source.enabled); close() },
                context.getString(R.string.iptv_settings_delete_playlist) to { dialog = LiveDialog.ConfirmDeletePlaylist(d.source) },
                // Add-on lists: their channels get listings by channel name; off when the matches are wrong.
                if (d.source.isAddon) context.getString(if (d.source.guideNameMatch) R.string.iptv_addon_guide_matching_on else R.string.iptv_addon_guide_matching_off) to {
                    viewModel.setGuideNameMatch(d.source.id, !d.source.guideNameMatch)
                    close()
                } else null,
                // Whose channel logos to show: the playlist's own or the guide's (each falls back
                // to the other when it has none).
                (if (d.source.logoSource == "epg") context.getString(R.string.iptv_settings_logos_prefer_logos_from_epg) else context.getString(R.string.iptv_settings_logos_prefer_logos_from_playlist)) to {
                    viewModel.setPlaylistLogoSource(d.source.id, if (d.source.logoSource == "epg") "playlist" else "epg")
                    close()
                },
                // Which stream format to ask for. Xtream: Auto follows what the account allows.
                // M3U links: Auto keeps the playlist's own links; TS / HLS switch links that can
                // be switched (Xtream-style links, Dispatcharr).
                if (!d.source.isStalker && !d.source.isAddon) (context.getString(R.string.iptv_settings_stream_format) + when (d.source.streamFormat) {
                    "ts" -> "TS"; "m3u8" -> "HLS (m3u8)"; else -> if (d.source.isXtream) context.getString(R.string.iptv_settings_auto) else context.getString(R.string.iptv_settings_as_in_playlist)
                }) to {
                    val next = when (d.source.streamFormat) { "auto" -> "ts"; "ts" -> "m3u8"; else -> "auto" }
                    viewModel.savePlaylist(playlists.latest(d.source).copy(streamFormat = next))
                    close()
                } else null,
                // Which clock replay links are written in. Automatic: the one the provider's
                // server reports (or that the app worked out); pick one when that's wrong.
                if (!d.source.isStalker && !d.source.isAddon) (context.getString(R.string.iptv_settings_catchup_zone_value, catchupZoneLabel(context, d.source))) to { dialog = LiveDialog.CatchupZone(d.source) } else null,
                // Which kind of replay link to ask for: Automatic (the app works it out), or HLS / TS
                // always, for when the app gets it wrong. Picking one starts it fresh.
                if (!d.source.isStalker && !d.source.isAddon) context.getString(
                    R.string.iptv_settings_catchup_format_value,
                    when (d.source.catchupFormat) {
                        "hls" -> context.getString(R.string.iptv_settings_catchup_format_always, "HLS")
                        "ts" -> context.getString(R.string.iptv_settings_catchup_format_always, "TS")
                        else -> context.getString(R.string.iptv_settings_automatic)
                    }
                ) to {
                    viewModel.setPlaylistCatchupFormat(d.source.id, when (d.source.catchupFormat) { "" -> "hls"; "hls" -> "ts"; else -> "" })
                    close()
                } else null,
                // Time shifts for this playlist: its built-in guide, and its catch-up.
                // Which guides this playlist's channels get their listings from.
                guidesValue(context, d.source, playlists, epgs, viewModel.playlistsWithOwnGuide(playlists))?.let {
                    context.getString(R.string.iptv_settings_guides_value, it) to { dialog = LiveDialog.PlaylistGuides(d.source.id) }
                },
                (context.getString(R.string.iptv_settings_guide_shift_value, offsetLabel(context, d.source.guideShiftMinutes))).takeIf { d.source.liveEnabled }?.let {
                    it to { dialog = LiveDialog.PlaylistGuideShift(d.source) }
                },
                (context.getString(R.string.iptv_settings_catchup_shift_value, offsetLabel(context, d.source.catchupShiftMinutes))).takeIf { d.source.liveEnabled && !d.source.isStalker && !d.source.isAddon }?.let {
                    it to { dialog = LiveDialog.PlaylistCatchupShift(d.source) }
                },
                // Which Nuvio profiles see this playlist (with more than one profile, or when it's
                // still hidden on a profile, e.g. set when there were more or from sync, so it can
                // be shown again).
                // A profile's own playlist is only ever on that profile.
                if (d.source.ownerProfileId == 0 && (profiles.size > 1 || profiles.any { d.source.id in hiddenPlaylistsByProfile[it.id].orEmpty() })) {
                    val shownOn = profiles.count { d.source.id !in hiddenPlaylistsByProfile[it.id].orEmpty() }
                    context.getString(
                        R.string.iptv_settings_show_on_profiles_value,
                        if (shownOn == profiles.size) context.getString(R.string.iptv_settings_show_on_profiles_all)
                        else context.getString(R.string.iptv_settings_show_on_profiles_count, shownOn, profiles.size)
                    ) to { dialog = LiveDialog.PlaylistProfiles(d.source.id) }
                } else null,
                context.getString(R.string.iptv_settings_move_up) to { viewModel.movePlaylist(d.source.id, -1); close() },
                context.getString(R.string.iptv_settings_move_down) to { viewModel.movePlaylist(d.source.id, 1); close() }
            ),
            onDismiss = close
        )
        is LiveDialog.CatchupZone -> SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_settings_catch_up_time_zone_2),
            subtitle = context.getString(R.string.iptv_settings_catchup_zone_description, d.source.name),
            options = listOf(
                SettingsPickerOption(
                    "", context.getString(R.string.iptv_settings_automatic),
                    description = d.source.serverTimezone.takeIf { it.isNotBlank() }?.let { context.getString(R.string.iptv_settings_found_1_s, zoneName(context, it)) } ?: context.getString(R.string.iptv_settings_not_found_yet)
                )
            ) + catchupZones(context).map { (id, name) -> SettingsPickerOption(id, name, trailing = zoneClock(context, id)) },
            selectedValue = d.source.catchupTimezone,
            onOptionSelected = { v -> viewModel.setPlaylistCatchupZone(d.source.id, v); close() },
            onDismiss = close,
            maxHeight = 420.dp
        )
        is LiveDialog.XtreamLineup -> SourceFormDialog(
            title = context.getString(R.string.iptv_settings_xtream_lineup_title),
            subtitle = context.getString(R.string.iptv_settings_xtream_lineup_description),
            fields = listOf(FormField(context.getString(R.string.iptv_settings_xtream_lineup_url),
                "https://…/playlist.m3u", d.source.lineupM3uUrl.orEmpty(), defaultHttp = true)),
            onDismiss = close,
            validate = { values ->
                val url = values.single()
                if (url.isBlank() || url.toHttpUrlOrNull() != null) null
                else context.getString(R.string.iptv_settings_xtream_lineup_invalid_url)
            },
            onSave = { values, _ ->
                viewModel.setXtreamLineup(d.source.id, values.single())
                close()
            }
        )
        is LiveDialog.EditPlaylist -> {
            val src = d.source
            if (src.isAddon) {
                // An add-on list: only its name can be changed (the rest comes from the add-on).
                SourceFormDialog(
                    title = context.getString(R.string.iptv_settings_edit_playlist),
                    fields = listOf(FormField(context.getString(R.string.iptv_settings_name), "", src.name)),
                    onDismiss = close,
                    onSave = { v, _ ->
                        if (v[0].isNotBlank() && v[0] != src.name) viewModel.savePlaylist(playlists.latest(src).copy(name = v[0].trim()))
                        close()
                    }
                )
            } else if (src.isStalker) {
                StalkerSourceDialog(src, hidePassword = com.nuvio.tv.livetv.parental.ParentalControls.hideLogins(s), onDismiss = close, onSave = { name, config, guide, vod, live, _, sports ->
                    viewModel.savePlaylist(playlists.latest(src).copy(name = name, sourceType = "stalker", stalkerConfig = config,
                        useEmbeddedEpg = guide, importVod = vod, importLive = live, sportsOnly = sports))
                    close()
                })
            } else if (src.isXtream) {
                SourceFormDialog(
                    title = context.getString(R.string.iptv_settings_edit_xtream_login),
                    fields = listOf(
                        FormField(context.getString(R.string.iptv_settings_name), "", src.name),
                        FormField(context.getString(R.string.iptv_settings_server), "", src.xtreamServer, defaultHttp = true),
                        FormField(context.getString(R.string.iptv_settings_username), "", src.xtreamUsername),
                        FormField(context.getString(R.string.iptv_settings_password), "", src.xtreamPassword, secret = com.nuvio.tv.livetv.parental.ParentalControls.hideLogins(s)),
                        FormField(context.getString(R.string.iptv_settings_user_agent_optional), "", src.userAgent),
                        FormField(context.getString(R.string.iptv_xtream_backup_hosts), "https://backup.example, http://backup2.example:8080",
                            src.xtreamBackupHosts.joinToString())
                    ),
                    validate = { values ->
                        context.getString(R.string.iptv_xtream_backup_hosts_error)
                            .takeIf { com.nuvio.tv.livetv.model.XtreamBackupHosts.parse(values[5], values[1]) == null }
                    },
                    toggle = context.getString(R.string.iptv_settings_load_built_in_guide) to src.useEmbeddedEpg,
                    toggleLive = context.getString(R.string.iptv_settings_include_tv_channels) to src.importLive,
                    toggle2 = context.getString(R.string.iptv_settings_include_movies_series_on_demand) to src.importVod,
                    onDismiss = close,
                    onSave = { _, _ -> },
                    sportsOnly = src.sportsOnly,
                    onSaveAll = { v, t, vod, live, sports ->
                        viewModel.savePlaylist(
                            playlists.latest(src).copy(
                                name = v[0], xtreamServer = v[1], xtreamUsername = v[2], xtreamPassword = v[3],
                                userAgent = v[4], useEmbeddedEpg = t, importVod = vod, importLive = live, sportsOnly = sports,
                                xtreamBackupHosts = checkNotNull(com.nuvio.tv.livetv.model.XtreamBackupHosts.parse(v[5], v[1]))
                            )
                        )
                        close()
                    }
                )
            } else {
                SourceFormDialog(
                    title = context.getString(R.string.iptv_settings_edit_playlist),
                    fields = listOf(
                        FormField(context.getString(R.string.iptv_settings_name), "", src.name),
                        FormField(context.getString(R.string.iptv_settings_playlist_url), "", src.url, defaultHttp = true),
                        FormField(context.getString(R.string.iptv_settings_user_agent_optional), "", src.userAgent)
                    ),
                    toggle = context.getString(R.string.iptv_settings_load_guide_linked_in_playlist) to src.useEmbeddedEpg,
                    toggle2 = context.getString(R.string.iptv_settings_include_movies_series_on_demand) to src.importVod,
                    onDismiss = close,
                    onSave = { _, _ -> },
                    sportsOnly = src.sportsOnly,
                    onSaveAll = { v, t, vod, _, sports ->
                        viewModel.savePlaylist(
                            playlists.latest(src).copy(
                                name = v[0], url = v[1], userAgent = v[2], useEmbeddedEpg = t, importVod = vod,
                                sportsOnly = sports, vodSwitchSet = playlists.latest(src).vodSwitchSet || vod != src.importVod
                            )
                        )
                        close()
                    }
                )
            }
        }
        is LiveDialog.EpgActions -> ActionListDialog(
            title = d.source.name,
            actions = listOf(
                context.getString(R.string.iptv_settings_edit) to { withLogins { dialog = LiveDialog.EditEpg(d.source) } },
                context.getString(R.string.iptv_settings_update_now) to { viewModel.saveEpg(epgs.latest(d.source)); close() },
                (context.getString(R.string.iptv_settings_time_shift_value, offsetLabel(context, d.source.shiftMinutes))) to { dialog = LiveDialog.EpgSourceShift(d.source) },
                (if (d.source.enabled) context.getString(R.string.iptv_settings_disable) else context.getString(R.string.iptv_settings_enable)) to { viewModel.setEpgEnabled(d.source.id, !d.source.enabled); close() },
                context.getString(R.string.iptv_settings_delete_epg_source) to { dialog = LiveDialog.ConfirmDeleteEpg(d.source) }
            ),
            onDismiss = close
        )
        LiveDialog.PinCheck -> ParentalPinDialog(R.string.iptv_settings_enter_your_current_pin, R.string.iptv_settings_next, s, pinWrong, close, R.string.iptv_settings_current_pin) {
            if (it.trim() == s.parentalPin) { pinWrong = false; dialog = LiveDialog.PinNew } else pinWrong = true
        }
        LiveDialog.PinNew -> com.nuvio.tv.ui.screens.profile.NewPinDialog(onDismiss = close) { pin -> update { it.copy(parentalPin = pin) }; close() }
        LiveDialog.AdultLockOff -> ParentalPinDialog(R.string.iptv_settings_enter_your_current_pin, R.string.iptv_settings_turn_off, s, pinWrong, close) {
            if (com.nuvio.tv.livetv.parental.ParentalControls.checkPin(it, s)) { update { st -> st.copy(lockAdultContent = false) }; close() } else pinWrong = true
        }
        LiveDialog.PinRemove -> ParentalPinDialog(R.string.iptv_settings_enter_your_pin_to_turn_parental_controls_off, R.string.iptv_settings_turn_off, s, pinWrong, close) {
            if (it.trim() == s.parentalPin) { update { st -> st.copy(parentalPin = "") }; close() } else pinWrong = true
        }
        is LiveDialog.LoginPin -> ParentalPinDialog(R.string.iptv_settings_enter_pin_for_logins, R.string.iptv_settings_next, s, pinWrong, close) {
            if (com.nuvio.tv.livetv.parental.ParentalControls.unlockLogins(it, s)) { pinWrong = false; close(); d.then() } else pinWrong = true
        }
        LiveDialog.HomeRowSource -> SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_settings_channels_in_the_row_2),
            options = buildList {
                add(SettingsPickerOption("favorites", context.getString(R.string.iptv_settings_favorites)))
                add(SettingsPickerOption("recent", context.getString(R.string.iptv_settings_recently_watched)))
                user.customGroups.forEach { add(SettingsPickerOption(it.id, it.name)) }
            },
            selectedValue = s.homeRowSource.ifBlank { "favorites" },
            onOptionSelected = { v -> update { it.copy(homeRowSource = v) }; close() },
            onDismiss = close
        )
        LiveDialog.HomeRowTitle -> TextInputDialog(
            title = context.getString(R.string.iptv_settings_home_row_title), initial = s.homeRowTitle, hint = context.getString(R.string.iptv_settings_live_tv), confirmLabel = context.getString(R.string.action_save),
            onDismiss = close,
            onConfirm = { t -> update { it.copy(homeRowTitle = t.trim()) }; close() }
        )
        LiveDialog.ButtonTester -> com.nuvio.tv.livetv.ui.RemoteButtonTester(onClose = close)
        LiveDialog.LoadReport -> com.nuvio.tv.livetv.ui.LoadReportDialog(onDismiss = close)
        LiveDialog.PosterTest -> {
            val result by viewModel.posterTest.collectAsStateWithLifecycle()
            if (result == null) {
                TextInputDialog(
                    title = context.getString(R.string.iptv_settings_test_poster_lookup_2),
                    initial = "",
                    hint = context.getString(R.string.iptv_settings_e_g_family_guy),
                    confirmLabel = context.getString(R.string.iptv_settings_test),
                    onDismiss = close,
                    onConfirm = { viewModel.testPoster(it) }
                )
            } else {
                NuvioDialog(onDismiss = { viewModel.posterTest.value = null; close() }, title = context.getString(R.string.iptv_settings_poster_lookup), width = 720.dp) {
                    Text(
                        text = result.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = NuvioTheme.colors.TextSecondary,
                        modifier = Modifier.heightIn(max = 320.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())
                    )
                    SettingsDialogActionRow {
                        SettingsDialogActionButton(text = context.getString(R.string.action_close), onClick = { viewModel.posterTest.value = null; close() }, primary = true)
                    }
                }
            }
        }
        LiveDialog.NameEditor -> TextInputDialog(
            title = context.getString(R.string.iptv_settings_prefixes_and_suffixes_to_remove),
            initial = s.nameRemovals,
            hint = context.getString(R.string.iptv_settings_e_g_usa_us_uk_24_7_fhd),
            confirmLabel = context.getString(R.string.action_save),
            onDismiss = close,
            onConfirm = { text ->
                // Secret word: turns the hidden developer tools on or off instead of saving.
                if (text.trim().equals(DEVELOPER_WORD, ignoreCase = true)) {
                    com.nuvio.tv.livetv.model.DeveloperTools.toggle() // until the app next starts
                } else {
                    update { it.copy(nameRemovals = text.trim()) }
                }
                close()
            }
        )
        LiveDialog.StartPage -> SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_settings_open_the_app_on),
            // Live TV while it's in the menu; On Demand once something has been imported.
            options = buildList {
                add(SettingsPickerOption("HOME", context.getString(R.string.nav_home)))
                if (s.showInSidebar) add(SettingsPickerOption("LIVE_TV", context.getString(R.string.iptv_settings_live_tv)))
                if (onDemandHas) add(SettingsPickerOption("ON_DEMAND", context.getString(R.string.iptv_settings_on_demand)))
                add(SettingsPickerOption("SPORTS", context.getString(R.string.iptv_settings_sports)))
            },
            selectedValue = s.openOn,
            onOptionSelected = { v -> update { it.copy(openOn = v) }; close() },
            onDismiss = close
        )
        LiveDialog.Reminders -> ActionListDialog(
            title = if (user.reminders.isEmpty()) context.getString(R.string.iptv_settings_no_reminders) else context.getString(R.string.iptv_settings_reminders_select_to_remove),
            actions = user.reminders.map { r ->
                val whenText = java.text.SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(context.settingsLocale, "EEEjm"), context.settingsLocale).format(java.util.Date(r.startMs))
                "$whenText · ${r.title} · ${r.channelName}" to { viewModel.removeReminder(r.channelKey, r.startMs); Unit }
            }.ifEmpty { listOf(context.getString(R.string.action_close) to close) },
            onDismiss = close
        )
        is LiveDialog.Confirm -> ConfirmDeleteDialog(
            title = d.title,
            message = d.message,
            onDismiss = close,
            onConfirm = { d.action(); close() },
            confirmLabel = d.label
        )
        is LiveDialog.ConfirmDeletePlaylist -> ConfirmDeleteDialog(
            title = context.getString(R.string.iptv_settings_delete_1_s, d.source.name),
            message = context.getString(R.string.iptv_settings_its_1_s_channels_leave_the_guide_favorites, d.source.channelCount),
            onDismiss = close,
            onConfirm = { viewModel.removePlaylist(d.source.id); close() }
        )
        is LiveDialog.ConfirmDeleteEpg -> ConfirmDeleteDialog(
            title = context.getString(R.string.iptv_settings_delete_1_s, d.source.name),
            message = context.getString(R.string.iptv_settings_channels_using_this_guide_go_back_to_other),
            onDismiss = close,
            onConfirm = { viewModel.removeEpg(d.source.id); close() }
        )
        is LiveDialog.EditEpg -> SourceFormDialog(
            title = context.getString(R.string.iptv_settings_edit_epg_source),
            fields = listOf(
                FormField(context.getString(R.string.iptv_settings_name), "", d.source.name),
                FormField(context.getString(R.string.iptv_settings_xmltv_url), "", d.source.url),
                FormField(context.getString(R.string.iptv_settings_user_agent_optional), "", d.source.userAgent)
            ),
            onDismiss = close,
            onSave = { v, _ -> viewModel.saveEpg(epgs.latest(d.source).copy(name = v[0], url = v[1], userAgent = v[2])); close() }
        )
        LiveDialog.HiddenChannels -> UnhideDialog(
            title = context.getString(R.string.iptv_settings_hidden_channels_2),
            entries = user.hiddenChannels.sorted().map { it to viewModel.channelLabel(it) },
            onUnhide = { viewModel.unhideChannel(it) },
            onUnhideAll = { viewModel.unhideAllChannels(); close() },
            onDismiss = close
        )
        LiveDialog.HiddenGroups -> UnhideDialog(
            title = context.getString(R.string.iptv_settings_hidden_groups_2),
            entries = user.hiddenGroups.sorted().map { it to viewModel.groupLabel(it) },
            onUnhide = { viewModel.unhideGroup(it) },
            onUnhideAll = { viewModel.unhideAllGroups(); close() },
            onDismiss = close
        )
        LiveDialog.BackupPhone -> BackupPhoneDialog(
            viewModel = viewModel,
            onBackup = { b -> dialog = LiveDialog.ConfirmRestoreBackup(b) },
            onDismiss = close
        )
        LiveDialog.BackupsOnTv -> BackupsOnTvDialog(
            viewModel = viewModel,
            onPick = { b -> dialog = LiveDialog.ConfirmRestoreBackup(b) },
            onDismiss = close
        )
        is LiveDialog.ConfirmRestoreBackup -> {
            val b = d.backup
            val whenText = if (b.createdAt > 0) DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, context.settingsLocale).format(Date(b.createdAt)) else ""
            ConfirmDeleteDialog(
                title = context.getString(R.string.iptv_backup_restore_confirm_title),
                message = context.getString(R.string.iptv_backup_restore_confirm_message, whenText, b.device.ifBlank { "?" }),
                confirmLabel = context.getString(R.string.iptv_backup_restore_confirm_button),
                onConfirm = {
                    close()
                    backupMessage = context.getString(R.string.iptv_backup_restoring)
                    viewModel.restoreBackup(b) { ok ->
                        backupMessage = context.getString(if (ok) R.string.iptv_backup_restored else R.string.iptv_backup_restore_failed)
                    }
                },
                onDismiss = close
            )
        }
        is LiveDialog.PlaylistProfiles -> {
            val src = playlists.firstOrNull { it.id == d.playlistId }
            if (src == null) LaunchedEffect(Unit) { close() } else PlaylistProfilesDialog(
                source = src,
                profiles = profiles,
                hidden = hiddenPlaylistsByProfile,
                onToggle = { profileId, shown -> viewModel.setPlaylistShownOn(src.id, profileId, shown) },
                onDismiss = close
            )
        }
        is LiveDialog.PlaylistGuides -> {
            val src = playlists.firstOrNull { it.id == d.playlistId }
            if (src == null) LaunchedEffect(Unit) { close() } else PlaylistGuidesDialog(
                source = src,
                rows = guideRows(context, src, playlists, epgs, viewModel.playlistsWithOwnGuide(playlists)),
                onOwnGuide = { on -> viewModel.savePlaylist(src.copy(useEmbeddedEpg = on)) },
                onGuide = { key, on -> viewModel.setPlaylistGuide(src.id, key, on) },
                onDismiss = close
            )
        }
        is LiveDialog.PlaylistGuideShift -> SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_settings_guide_time_shift_1_s, d.source.name),
            subtitle = context.getString(R.string.iptv_settings_moves_this_playlist_s_built_in_guide_earlier),
            options = EPG_OFFSETS.map { SettingsPickerOption(it, offsetLabel(context, it)) },
            selectedValue = d.source.guideShiftMinutes,
            onOptionSelected = { v -> viewModel.setPlaylistGuideShift(d.source.id, v); close() },
            onDismiss = close
        )
        is LiveDialog.EpgSourceShift -> SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_settings_time_shift_1_s, d.source.name),
            subtitle = context.getString(R.string.iptv_settings_moves_this_guide_s_listings_earlier_or_later),
            options = EPG_OFFSETS.map { SettingsPickerOption(it, offsetLabel(context, it)) },
            selectedValue = d.source.shiftMinutes,
            onOptionSelected = { v -> viewModel.setEpgShift(d.source.id, v); close() },
            onDismiss = close
        )
        LiveDialog.RecordPre -> RecordEarlyPicker(s, ::update, close)
        LiveDialog.RecordPost -> RecordLatePicker(s, ::update, close)
        LiveDialog.FrameRate -> SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_settings_match_frame_rate),
            options = frameRateModes(context).map { (v, t, d) -> SettingsPickerOption(v, t, description = d) },
            selectedValue = s.frameRateMode,
            onOptionSelected = { v -> update { it.copy(frameRateMode = v) }; close() },
            onDismiss = close
        )
        LiveDialog.ClockMode -> SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_settings_show_clock_2),
            options = clockModes(context).map { SettingsPickerOption(it.first, it.second) },
            selectedValue = s.clockMode,
            onOptionSelected = { v -> update { it.copy(clockMode = v) }; close() },
            onDismiss = close
        )
        LiveDialog.ClockPosition -> SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_settings_clock_position_2),
            options = clockPositions(context).map { SettingsPickerOption(it.first, it.second) },
            selectedValue = s.clockPosition,
            onOptionSelected = { v -> update { it.copy(clockPosition = v) }; close() },
            onDismiss = close
        )
        LiveDialog.ClockSize -> SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_settings_clock_size_2),
            options = clockSizes(context).map { SettingsPickerOption(it.first, it.second) },
            selectedValue = s.clockSize,
            onOptionSelected = { v -> update { it.copy(clockSize = v) }; close() },
            onDismiss = close
        )
        LiveDialog.ClockOpacity -> SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_settings_clock_opacity_2),
            options = listOf(30, 50, 70, 100).map { SettingsPickerOption(it, "$it%") },
            selectedValue = s.clockOpacity,
            onOptionSelected = { v -> update { it.copy(clockOpacity = v) }; close() },
            onDismiss = close
        )
        is LiveDialog.PlaylistCatchupShift -> SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_settings_catch_up_time_shift_1_s, d.source.name),
            subtitle = context.getString(R.string.iptv_settings_if_replays_start_the_show_before_or_after),
            options = EPG_OFFSETS.map { SettingsPickerOption(it, offsetLabel(context, it)) },
            selectedValue = d.source.catchupShiftMinutes,
            onOptionSelected = { v -> viewModel.setPlaylistCatchupShift(d.source.id, v); close() },
            onDismiss = close
        )
        LiveDialog.OpenGroupChoice -> SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_settings_open_live_tv_on),
            options = listOf(
                SettingsPickerOption(OpenGroup.LAST, openGroupLabel(context, OpenGroup.LAST), context.getString(R.string.iptv_settings_open_group_last_desc)),
                SettingsPickerOption(OpenGroup.FAVORITES, openGroupLabel(context, OpenGroup.FAVORITES), context.getString(R.string.iptv_settings_open_group_favorites_desc)),
                SettingsPickerOption(OpenGroup.DEFAULT, openGroupLabel(context, OpenGroup.DEFAULT), context.getString(R.string.iptv_settings_open_group_default_desc))
            ),
            selectedValue = s.openGroup,
            onOptionSelected = { v -> update { it.copy(openGroup = v, rememberLastGroup = v == OpenGroup.LAST) }; close() },
            onDismiss = close
        )
        LiveDialog.ZapModeChoice -> SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_settings_channel_up_down_switches_within),
            options = listOf(
                SettingsPickerOption(ZapMode.GROUP, context.getString(R.string.iptv_settings_current_group)),
                SettingsPickerOption(ZapMode.ALL, context.getString(R.string.iptv_settings_all_channels))
            ),
            selectedValue = s.zapMode,
            onOptionSelected = { v -> update { it.copy(zapMode = v) }; close() },
            onDismiss = close
        )
        LiveDialog.BannerTime -> SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_settings_info_banner_duration),
            options = BANNER_SECONDS.map { SettingsPickerOption(it, context.resources.getQuantityString(R.plurals.iptv_settings_seconds, it, it)) },
            selectedValue = s.infoBannerSeconds,
            onOptionSelected = { v -> update { it.copy(infoBannerSeconds = v) }; close() },
            onDismiss = close
        )
        LiveDialog.PlaylistRefresh -> SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_settings_update_playlists_every),
            options = REFRESH_HOURS.map { SettingsPickerOption(it, hoursLabel(context, it)) },
            selectedValue = s.playlistRefreshHours,
            onOptionSelected = { v -> update { it.copy(playlistRefreshHours = v) }; close() },
            onDismiss = close
        )
        LiveDialog.Dns -> SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_settings_dns),
            subtitle = context.getString(R.string.iptv_settings_dns_dialog_subtitle),
            options = com.nuvio.tv.livetv.data.DnsChoice.entries.map { SettingsPickerOption(it, dnsLabel(context, it), description = dnsDescription(context, it)) },
            selectedValue = dnsChoice,
            onOptionSelected = { v -> com.nuvio.tv.livetv.data.ForkDns.set(context, v); dnsChoice = v; close() },
            onDismiss = close
        )
        LiveDialog.EpgRefresh -> SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_settings_update_guides_every),
            options = REFRESH_HOURS.map { SettingsPickerOption(it, hoursLabel(context, it)) },
            selectedValue = s.epgRefreshHours,
            onOptionSelected = { v -> update { it.copy(epgRefreshHours = v) }; close() },
            onDismiss = close
        )
        LiveDialog.FutureDays -> SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_settings_guide_days_ahead),
            options = FUTURE_DAYS.map { SettingsPickerOption(it, context.resources.getQuantityString(R.plurals.iptv_settings_days, it, it)) },
            selectedValue = s.epgFutureDays,
            onOptionSelected = { v -> viewModel.updateAndReloadEpg { it.copy(epgFutureDays = v) }; close() },
            onDismiss = close
        )
        LiveDialog.SortChoice -> SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_settings_channel_order_2),
            options = listOf(
                SettingsPickerOption(ChannelSort.PLAYLIST, context.getString(R.string.iptv_settings_playlist_order)),
                SettingsPickerOption(ChannelSort.NUMBER, context.getString(R.string.iptv_settings_channel_number)),
                SettingsPickerOption(ChannelSort.NAME, context.getString(R.string.iptv_settings_name_a_z))
            ),
            selectedValue = s.channelSort,
            onOptionSelected = { v -> viewModel.setChannelSort(v); close() },
            onDismiss = close
        )
        LiveDialog.ListChannels -> ListChannelsDialog(onDismiss = close)
        LiveDialog.CustomGroups -> UnhideDialog(
            title = context.getString(R.string.iptv_settings_my_groups_2),
            entries = user.customGroups.map { it.id to "${it.name} (${it.channelKeys.size})" },
            onUnhide = { viewModel.deleteCustomGroup(it) },
            onUnhideAll = { user.customGroups.forEach { g -> viewModel.deleteCustomGroup(g.id) }; close() },
            onDismiss = close,
            itemAction = context.getString(R.string.action_delete),
            allLabel = context.getString(R.string.iptv_settings_delete_all),
            emptyText = context.getString(R.string.iptv_settings_you_haven_t_made_any_groups_yet_long),
            hintText = context.getString(R.string.iptv_settings_select_a_group_to_delete_it_the_channels)
        )
        LiveDialog.ChannelRow -> ChannelRowDialog(
            settings = s,
            groups = remember(playlists, user.customGroups, user.groupNames) { viewModel.rowGroupOptions() },
            onUpdate = { t -> update(t) },
            onDismiss = close
        )
        LiveDialog.BackupOrder -> BackupOrderDialog(
            settings = s,
            playlists = playlists,
            addonNames = { viewModel.liveStreamAddonNames() },
            groupNames = { id -> viewModel.groupNames(id) },
            onUpdate = { t -> update(t) },
            onDismiss = close
        )
        LiveDialog.PastHours -> SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_settings_past_guide_kept),
            options = PAST_HOURS.map { SettingsPickerOption(it, hoursLabel(context, it)) },
            selectedValue = s.epgPastHours,
            onOptionSelected = { v -> viewModel.updateAndReloadEpg { it.copy(epgPastHours = v) }; close() },
            onDismiss = close
        )
    }
}

// ==================================================================== loading line

/** A small label inside an open section ("Top of the Guide"), like Nuvio's group titles. */
@Composable
private fun SettingsNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = NuvioTheme.colors.TextSecondary,
        modifier = Modifier.padding(horizontal = NuvioTheme.spacing.lg, vertical = NuvioTheme.spacing.sm)
    )
}
