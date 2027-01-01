package com.nuvio.tv.ui.screens.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.tv.R
import com.nuvio.tv.livetv.model.LiveTvSettings
import com.nuvio.tv.livetv.record.DriveFolders
import com.nuvio.tv.livetv.record.LiveTvNotice
import com.nuvio.tv.livetv.record.NetworkFolderStore
import com.nuvio.tv.livetv.record.RecordingStorage
import com.nuvio.tv.livetv.ui.LiveTvSettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Settings, Live TV, Recordings: where recordings are saved (for all profiles, or this one's own place) and how. */
@Composable
internal fun RecordingsSettingsSection(
    viewModel: LiveTvSettingsViewModel,
    s: LiveTvSettings,
    open: Boolean,
    onToggle: () -> Unit,
    focusFirst: FocusRequester?,
    onRecordPre: () -> Unit,
    onRecordPost: () -> Unit,
    /** Runs it now, or after the PIN when playlist logins are locked. */
    withLogins: (() -> Unit) -> Unit,
    confirm: (title: String, message: String, label: String, action: () -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val settleScope = rememberCoroutineScope()
    fun update(t: (LiveTvSettings) -> LiveTvSettings) = viewModel.update(t)
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val profile by viewModel.activeProfileId.collectAsStateWithLifecycle()
    val ownPlaces by viewModel.recordingPlaces.collectAsStateWithLifecycle()
    // With Own Recording Folder for This Profile on, the rows below are about this profile alone.
    val ownPlace = ownPlaces[profile]
    val owner = if (ownPlace != null) profile else NetworkFolderStore.SHARED
    val savePlace = ownPlace ?: s.recordingStorage
    fun save(id: String) { if (ownPlace != null) viewModel.setRecordingPlace(id) else update { it.copy(recordingStorage = id) } }
    /** [id] was removed from the app: nobody saves there any more. */
    fun leave(id: String) {
        if (s.recordingStorage == id) update { it.copy(recordingStorage = "") }
        viewModel.leaveRecordingPlace(id)
    }
    // Drives come and go: read again whenever the section is opened (or the network folder changes).
    var networkVersion by remember { mutableStateOf(0) }
    val drives = remember(open, networkVersion, profile, ownPlace != null) {
        RecordingStorage.choicesFor(if (ownPlace != null) profile else NetworkFolderStore.SHARED, RecordingStorage.choices(context))
    }
    val driveProblems = remember(open, networkVersion) { RecordingStorage.problems(context) }
    val chosen = drives.firstOrNull { it.id == savePlace }
    fun driveLabel(c: RecordingStorage.Choice) =
        // A network folder that hasn't said how big it is: no "0 MB free".
        if (c.isNetwork && c.totalBytes <= 0) c.label
        else c.label + " · " + RecordingStorage.sizeLabel(c.freeBytes, context.settingsLocale) + context.getString(R.string.iptv_settings_free)
    var pickingDrive by remember { mutableStateOf(false) }
    var pickingOptimization by remember { mutableStateOf(false) }
    var pickingFolder by remember { mutableStateOf(false) }
    // The drive open in "where on this drive" (its key), and the drive a folder is being picked on.
    var openPlace by remember { mutableStateOf<String?>(null) }
    var folderDrive by remember { mutableStateOf<String?>(null) }
    // The network folder's own menu (use / change / remove), from Save Recordings To.
    var openNetworkPlace by remember { mutableStateOf(false) }
    val places = remember(drives, savePlace) { RecordingStorage.places(context, savePlace, drives) }
    fun useStorage(placeKey: String, id: String) {
        DriveFolders.setLastUsed(context, placeKey, id)
        save(id)
    }
    // Waiting for "All files access" to be turned on in Android's settings: the folder
    // picker opens by itself once it is (checked every second for a few minutes).
    var waitingAccess by remember { mutableStateOf(false) }
    LaunchedEffect(waitingAccess) {
        var tries = 0
        while (waitingAccess && tries++ < 300) {
            delay(1_000)
            if (DriveFolders.hasAccess(context)) { waitingAccess = false; pickingFolder = true }
        }
        waitingAccess = false
    }
    fun chooseFolder(driveKey: String? = null) {
        folderDrive = driveKey
        val folders = DriveFolders
        when {
            !folders.supported() -> confirm(
                context.getString(R.string.iptv_drive_folder_title),
                context.getString(R.string.iptv_drive_folder_unsupported),
                context.getString(android.R.string.ok)
            ) { }
            folders.hasAccess(context) -> pickingFolder = true
            else -> confirm(
                context.getString(R.string.iptv_drive_folder_access_title),
                context.getString(
                    if (android.os.Build.VERSION.SDK_INT >= 30) R.string.iptv_drive_folder_access_message
                    else R.string.iptv_drive_folder_access_message_legacy
                ),
                context.getString(R.string.iptv_drive_folder_access_open)
            ) {
                if (folders.openAccessSettings(context)) waitingAccess = true
                else LiveTvNotice.show(
                    context.getString(
                        if (android.os.Build.VERSION.SDK_INT >= 30) R.string.iptv_drive_folder_access_missing
                        else R.string.iptv_drive_folder_access_missing_legacy
                    )
                )
            }
        }
    }
    var editingNetwork by remember { mutableStateOf(false) }
    var pickingNetworkLocation by remember { mutableStateOf(false) }
    var switchingNetworkLocation by remember { mutableStateOf(false) }
    val networkConfig = remember(networkVersion, owner) { NetworkFolderStore.config(context, owner) }
    val homeLabel = context.getString(R.string.iptv_network_location_home)
    val awayLabel = context.getString(R.string.iptv_network_location_away)
    var pickingNetworkSpace by remember { mutableStateOf(false) }
    var pickingKeepDays by remember { mutableStateOf(false) }
    fun keepDaysLabel(days: Int) =
        if (days <= 0) context.getString(R.string.iptv_settings_never)
        else context.getString(R.string.iptv_settings_recording_keep_days_n, days)
    var networkSpaceMb by remember { mutableStateOf(NetworkFolderStore.bufferMb(context)) }
    fun networkSpaceLabel(mb: Int) = RecordingStorage.sizeLabel(mb.toLong() * 1024 * 1024, context.settingsLocale)
    LiveSection(
        title = context.getString(R.string.iptv_settings_recordings),
        summary = context.getString(R.string.iptv_settings_saved_to) + (chosen?.label ?: if (savePlace.isEmpty()) context.getString(R.string.iptv_settings_this_device) else context.getString(R.string.iptv_settings_a_drive_that_isn_t_plugged_in)),
        icon = Icons.Default.FiberManualRecord,
        open = open,
        onToggle = onToggle,
        focusFirst = focusFirst
    ) {
        if (ownPlace != null || profiles.size > 1) SettingsToggleRow(
            context.getString(R.string.iptv_settings_own_recording_folder),
            context.getString(R.string.iptv_settings_own_recording_folder_note),
            ownPlace != null,
            {
                withLogins {
                    // Starts with the network folder it had before, else where all profiles save now.
                    if (ownPlace != null) viewModel.setRecordingPlace(null)
                    else viewModel.setRecordingPlace(NetworkFolderStore.storageId(profile).takeIf { NetworkFolderStore.config(context, profile) != null } ?: s.recordingStorage)
                }
            }
        )
        SettingsActionRow(
            title = context.getString(R.string.iptv_settings_save_recordings_to),
            subtitle = if (chosen == null && savePlace.isNotEmpty())
                context.getString(R.string.iptv_settings_the_chosen_drive_isn_t_plugged_in_recordings)
            else context.getString(R.string.iptv_settings_where_new_recordings_go_to_move_ones_already),
            value = chosen?.label ?: context.getString(R.string.iptv_settings_this_device),
            onClick = { pickingDrive = true }
        )
        // Saving to the network folder: which folder, and how much may wait on this device.
        if (networkConfig != null) {
            SettingsActionRow(
                title = context.getString(if (ownPlace == null) R.string.iptv_settings_network_folder else R.string.iptv_storage_network_folder_own),
                subtitle = context.getString(R.string.iptv_settings_network_folder_row_subtitle),
                value = networkConfig.activeLabel,
                enabled = !switchingNetworkLocation,
                onClick = { withLogins { editingNetwork = true } }
            )
            if (networkConfig.awayHost.isNotBlank()) {
                SettingsActionRow(
                    title = context.getString(R.string.iptv_network_location),
                    subtitle = context.getString(R.string.iptv_network_location_description),
                    value = if (networkConfig.awaySelected) awayLabel else homeLabel,
                    trailingIcon = Icons.Default.ExpandMore,
                    onClick = { if (!switchingNetworkLocation) withLogins { pickingNetworkLocation = true } }
                )
            }
        }
        if (chosen?.isNetwork == true) {
            SettingsActionRow(
                title = context.getString(R.string.iptv_settings_network_space),
                subtitle = context.getString(R.string.iptv_settings_network_space_subtitle),
                value = networkSpaceLabel(networkSpaceMb),
                onClick = { pickingNetworkSpace = true }
            )
        }
        SettingsToggleRow(
            context.getString(R.string.iptv_settings_skip_commercials),
            context.getString(R.string.iptv_settings_skip_commercials_summary),
            s.showCommercialSkip,
            { update { it.copy(showCommercialSkip = !it.showCommercialSkip) } }
        )
        SettingsToggleRow(
            context.getString(R.string.iptv_dvr_detect),
            context.getString(R.string.iptv_dvr_detect_summary),
            s.detectCommercials,
            { update { it.copy(detectCommercials = !it.detectCommercials,
                showCommercialSkip = it.showCommercialSkip || !it.detectCommercials) } }
        )
        SettingsToggleRow(
            context.getString(R.string.iptv_dvr_auto_skip),
            context.getString(R.string.iptv_dvr_auto_skip_summary),
            s.autoSkipCommercials,
            { update { it.copy(autoSkipCommercials = !it.autoSkipCommercials,
                detectCommercials = it.detectCommercials || !it.autoSkipCommercials) } }
        )
        SettingsActionRow(
            title = context.getString(R.string.iptv_settings_start_recording_early),
            subtitle = context.getString(R.string.iptv_settings_starts_this_long_before_the_show_in_case),
            value = padLabel(context, s.recordPreMinutes),
            onClick = onRecordPre
        )
        SettingsActionRow(
            title = context.getString(R.string.iptv_settings_keep_recording_after),
            subtitle = context.getString(R.string.iptv_settings_keeps_going_this_long_after_the_show_in),
            value = padLabel(context, s.recordPostMinutes),
            onClick = onRecordPost
        )
        SettingsActionRow(
            title = context.getString(R.string.iptv_settings_when_storage_runs_low),
            subtitle = if (s.recordingSpaceRule == "DELETE_OLDEST") context.getString(R.string.iptv_settings_the_oldest_recordings_on_that_drive_are_deleted)
            else context.getString(R.string.iptv_settings_recording_stops_nothing_is_deleted),
            value = if (s.recordingSpaceRule == "DELETE_OLDEST") context.getString(R.string.iptv_settings_delete_oldest) else context.getString(R.string.iptv_settings_stop_recording),
            onClick = {
                if (s.recordingSpaceRule == "DELETE_OLDEST") update { it.copy(recordingSpaceRule = "STOP") }
                else confirm(
                    context.getString(R.string.iptv_settings_delete_old_recordings),
                    context.getString(R.string.iptv_settings_when_space_runs_low_the_oldest_recordings_on),
                    context.getString(R.string.iptv_settings_turn_on)
                ) { update { it.copy(recordingSpaceRule = "DELETE_OLDEST") } }
            }
        )
        SettingsActionRow(
            title = context.getString(R.string.iptv_recording_optimization),
            subtitle = context.getString(R.string.iptv_recording_optimization_note),
            value = if (s.recordingOptimization == "HEVC") "HEVC" else context.getString(R.string.iptv_recording_optimization_off),
            onClick = { pickingOptimization = true }
        )
        if (pickingOptimization) SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_recording_optimization),
            options = listOf(SettingsPickerOption("OFF", context.getString(R.string.iptv_recording_optimization_off)), SettingsPickerOption("HEVC", "HEVC")),
            selectedValue = s.recordingOptimization,
            onOptionSelected = { mode -> pickingOptimization = false; update { it.copy(recordingOptimization = mode) } },
            onDismiss = { pickingOptimization = false },
            subtitle = context.getString(R.string.iptv_recording_optimization_note)
        )
        SettingsActionRow(
            title = context.getString(R.string.iptv_settings_delete_recordings_after),
            subtitle = if (s.recordingKeepDays > 0) context.getString(R.string.iptv_settings_delete_recordings_after_on)
            else context.getString(R.string.iptv_settings_delete_recordings_after_off),
            value = keepDaysLabel(s.recordingKeepDays),
            onClick = { pickingKeepDays = true }
        )
        if (pickingKeepDays) SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_settings_delete_recordings_after),
            options = listOf(0, 3, 5, 7, 10, 14, 30).map { SettingsPickerOption(it, keepDaysLabel(it)) },
            selectedValue = s.recordingKeepDays,
            onOptionSelected = { days ->
                pickingKeepDays = false
                update { it.copy(recordingKeepDays = days) }
            },
            onDismiss = { pickingKeepDays = false },
            subtitle = context.getString(R.string.iptv_settings_delete_recordings_after_note)
        )
        if (pickingDrive) SaveRecordingsToDialog(
            places = places,
            current = chosen?.id ?: savePlace,
            problems = driveProblems,
            networkId = NetworkFolderStore.storageId(owner),
            locale = context.settingsLocale,
            onPlace = { p ->
                val c = p.choice
                // The network folder opens use / change / remove; this device and a drive
                // open "where on it" (so a folder on the box can still be picked). Before
                // Android 11 folders can't be picked, so this device is used straight away.
                val direct = p.isDevice && p.folders.isEmpty() && !DriveFolders.supported()
                if (c != null && p.isNetwork && p.key != NetworkFolderStore.storageId(owner)) {
                    // The folder all profiles share, picked for this one: used as it is, changed only with this option off.
                    pickingDrive = false
                    useStorage(p.key, c.id)
                } else if (p.isNetwork) {
                    pickingDrive = false
                    openNetworkPlace = true
                } else if (c != null && direct) {
                    pickingDrive = false
                    useStorage(p.key, c.id)
                } else {
                    pickingDrive = false
                    openPlace = p.key
                }
            },
            onSetUpNetwork = {
                pickingDrive = false
                withLogins { editingNetwork = true }
            },
            onProblem = { p ->
                pickingDrive = false
                confirm(context.getString(R.string.iptv_settings_1_s_can_t_be_used_2, p.label), p.reason, context.getString(android.R.string.ok)) { }
            },
            onNotListed = {
                pickingDrive = false
                confirm(
                    context.getString(R.string.iptv_settings_drive_not_listed),
                    context.getString(R.string.iptv_settings_missing_drive_help),
                    context.getString(android.R.string.ok)
                ) { }
            },
            onDismiss = { pickingDrive = false }
        )
        if (openNetworkPlace) {
            val place = places.firstOrNull { it.key == NetworkFolderStore.storageId(owner) }
            if (place == null) openNetworkPlace = false
            else NetworkPlaceDialog(
                place = place,
                current = chosen?.id ?: savePlace,
                onUse = {
                    openNetworkPlace = false
                    place.choice?.let { useStorage(place.key, it.id) }
                },
                onChange = {
                    openNetworkPlace = false
                    withLogins { editingNetwork = true }
                },
                onRemove = {
                    openNetworkPlace = false
                    withLogins {
                        confirm(
                            context.getString(R.string.iptv_place_network_remove),
                            context.getString(R.string.iptv_place_network_remove_message, place.label),
                            context.getString(R.string.iptv_place_network_remove)
                        ) {
                            if (NetworkFolderStore.save(context, null, owner)) {
                                networkVersion++
                                leave(NetworkFolderStore.storageId(owner))
                            }
                        }
                    }
                },
                onDismiss = { openNetworkPlace = false; pickingDrive = true }
            )
        }
        openPlace?.let { key ->
            val place = places.firstOrNull { it.key == key }
            if (place == null) openPlace = null
            else DrivePlaceDialog(
                place = place,
                current = chosen?.id ?: savePlace,
                locale = context.settingsLocale,
                onUse = { c ->
                    openPlace = null
                    useStorage(place.key, c.id)
                },
                onChooseFolder = {
                    openPlace = null
                    chooseFolder(place.key)
                },
                onForget = { c ->
                    openPlace = null
                    val name = RecordingStorage.folderName(c) ?: context.getString(R.string.iptv_place_top_of_drive)
                    confirm(
                        context.getString(R.string.iptv_place_forget, name),
                        context.getString(R.string.iptv_drive_folder_forget_message, place.label + " › " + name),
                        context.getString(R.string.iptv_drive_folder_forget_button)
                    ) {
                        DriveFolders.parse(c.id)?.let { DriveFolders.remove(context, it) }
                        networkVersion++
                        leave(c.id)
                    }
                },
                onDismiss = { openPlace = null; pickingDrive = true }
            )
        }
        if (pickingFolder) DriveFolderDialog(
            locale = context.settingsLocale,
            startDrive = folderDrive,
            onDismiss = { pickingFolder = false },
            onChosen = { id ->
                pickingFolder = false
                networkVersion++
                useStorage(DriveFolders.parse(id)?.drive ?: folderDrive.orEmpty(), id)
            }
        )
        if (editingNetwork) NetworkFolderDialog(
            owner = owner,
            onDismiss = { editingNetwork = false },
            onSaved = {
                editingNetwork = false
                networkVersion++
                if (networkConfig == null) {
                    save(NetworkFolderStore.storageId(owner))
                }
            },
            onRemoved = {
                editingNetwork = false
                networkVersion++
                leave(NetworkFolderStore.storageId(owner))
            }
        )
        if (pickingNetworkLocation && networkConfig != null) SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_network_location),
            options = listOf(
                SettingsPickerOption(false, homeLabel, description = networkConfig.host),
                SettingsPickerOption(true, awayLabel, description = networkConfig.awayHost),
            ),
            selectedValue = networkConfig.awaySelected,
            onOptionSelected = { away ->
                pickingNetworkLocation = false
                switchingNetworkLocation = true
                settleScope.launch {
                    val saved = withContext(Dispatchers.IO) {
                        NetworkFolderStore.selectLocation(context, away, owner)
                    }
                    switchingNetworkLocation = false
                    if (saved) networkVersion++
                    else LiveTvNotice.show(context.getString(R.string.iptv_network_save_failed))
                }
            },
            onDismiss = { pickingNetworkLocation = false }
        )
        if (pickingNetworkSpace) SettingsSingleChoiceDialog(
            title = context.getString(R.string.iptv_settings_network_space),
            options = NetworkFolderStore.BUFFER_CHOICES_MB.map { mb ->
                SettingsPickerOption(
                    mb,
                    if (mb == NetworkFolderStore.BUFFER_CHOICES_MB.first())
                        context.getString(R.string.iptv_settings_network_space_smallest, networkSpaceLabel(mb))
                    else networkSpaceLabel(mb)
                )
            },
            selectedValue = networkSpaceMb,
            onOptionSelected = { mb ->
                NetworkFolderStore.setBufferMb(context, mb)
                networkSpaceMb = mb
                pickingNetworkSpace = false
            },
            onDismiss = { pickingNetworkSpace = false }
        )
    }
}
