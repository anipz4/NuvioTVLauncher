package com.nuvio.tv.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.nuvio.tv.ui.screens.setup.LauncherSetupWizardPrefs
import com.nuvio.tv.R
import com.nuvio.tv.core.apps.AppsRowVisibility
import com.nuvio.tv.core.launcher.AccessibilityWatchdog
import com.nuvio.tv.core.launcher.LocalAdbSetupFactory
import com.nuvio.tv.launcher.LauncherNowPlayingSettings
import com.nuvio.tv.launcher.NowPlayingControl
import com.nuvio.tv.launcher.NowPlayingControls
import com.nuvio.tv.ui.components.rememberLauncherSetupState
import com.nuvio.tv.ui.theme.NuvioTheme

/**
 * Settings → Launcher. Everything the launcher adds, in one place and in Nuvio's own settings look, each row with a
 * line saying what it does: whether the Home button opens Nuvio (selecting it runs the phone setup that makes it), then
 * folding sections: the app tiles' look, Now Playing, the Quick Settings Bar, and Advanced Launcher Options (navigation
 * sounds, going back to the profile picker and the Home-button tools, with the phone page's, LauncherDeviceTools). Settings → Appearance and Sidebar no longer carry launcher cards.
 */
@Composable
internal fun DefaultLauncherSettingsContent(initialFocusRequester: FocusRequester? = null) {
    val setup = rememberLauncherSetupState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Null on flavors without the on-device setup.
    val selfSetup = remember { LocalAdbSetupFactory.create(context) }
    val secureGranted = remember { AccessibilityWatchdog.canWriteSecureSettings(context) }
    var keepOverride by remember { mutableStateOf(AccessibilityWatchdog.isOptedIn(context)) }
    // Folding sections, as in Layout: all closed when the page opens. A list so it survives a dialog or rotation.
    var openSections by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(listOf<String>()) }

    var appsRowShown by remember { mutableStateOf(AppsRowVisibility.shown(context)) }
    val navigationSounds by remember { com.nuvio.tv.core.launcher.NavigationSounds.enabled(context) }.collectAsState()
    val nowPlayingCard by remember { LauncherNowPlayingSettings.cardOnHome(context) }.collectAsState()
    val resumeAfterVideo by remember { LauncherNowPlayingSettings.resumeAfterVideo(context) }.collectAsState()
    val cardControls by remember { NowPlayingControls.shown(context) }.collectAsState()
    var showControlsDialog by remember { mutableStateOf(false) }
    if (showControlsDialog) NowPlayingControlsDialog(onDismiss = { showControlsDialog = false })
    val sportsScores by remember { com.nuvio.tv.ui.screens.home.HomeSportsScores.enabled(context) }.collectAsState()
    val playingDots by remember { LauncherNowPlayingSettings.playingDots(context) }.collectAsState()
    val playingInMenu by remember { LauncherNowPlayingSettings.playingAppInMenu(context) }.collectAsState()

    val homeWorks = com.nuvio.tv.core.launcher.LauncherSetup.isDefaultHome(context) || setup.isAccessibilityActive
    // Shield and Google TV ignore the Home role: asking for it only bounces the user out to the TV's own launcher.
    val roleIgnored = remember { com.nuvio.tv.core.launcher.DebuggingStatus.homeRoleIgnored(context) }

    // The same frame as Nuvio's other settings pages: header, then one card holding the sections.
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsDetailHeader(
            title = stringResource(R.string.settings_default_launcher),
            subtitle = stringResource(R.string.launcher_settings_subtitle)
        )
        SettingsGroupCard(modifier = Modifier.fillMaxWidth().weight(1f)) {
        val scroll = rememberScrollState()
        Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().settingsArrowRoom(scroll).verticalScroll(scroll).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)
        ) {
        @Composable
        fun Section(key: String, title: Int, description: Int, icon: ImageVector, content: @Composable () -> Unit) {
            val expanded = key in openSections
            SettingsCollapsibleSection(
                title = stringResource(title),
                description = stringResource(description),
                icon = icon,
                expanded = expanded,
                onToggle = { openSections = if (expanded) openSections - key else openSections + key }
            ) { content() }
        }

        // One row: what Home does now, and selecting it (re)runs the setup that makes Home open Nuvio.
        PageRow(
            label = stringResource(R.string.launcher_settings_home_button),
            icon = Icons.Default.Home,
            value = stringResource(if (homeWorks) R.string.launcher_settings_home_works else R.string.launcher_settings_home_not_set),
            description = stringResource(
                when {
                    homeWorks -> R.string.launcher_settings_home_desc_works
                    else -> R.string.launcher_settings_home_desc_setup
                }
            ),
            chevron = true,
            // The whole first-run setup again, from its first screen.
            onClick = { LauncherSetupWizardPrefs.openFromStart(context) },
            modifier = if (initialFocusRequester != null) Modifier.focusRequester(initialFocusRequester) else Modifier
        )

        Section("apps", R.string.launcher_settings_section_apps, R.string.launcher_settings_section_apps_desc, Icons.Default.Apps) {
        // Per profile, unlike hiding the row in Home Content (shared by profiles that use the main add-ons).
        PageToggle(
            label = stringResource(R.string.launcher_settings_apps_row_shown),
            icon = Icons.Default.Apps,
            description = stringResource(R.string.launcher_settings_apps_row_shown_desc),
            checked = appsRowShown,
            onToggle = {
                appsRowShown = !appsRowShown
                AppsRowVisibility.set(context, appsRowShown)
            }
        )
        HiddenAppsSettingsRow() // Fork: apps hidden from Home, the Apps page or the gear panel
        }

        Section("playing", R.string.launcher_settings_section_now_playing, R.string.launcher_settings_section_now_playing_desc, Icons.Default.MusicNote) {
        PageToggle(
            label = stringResource(R.string.launcher_settings_now_playing_card),
            icon = Icons.Default.MusicNote,
            description = stringResource(R.string.launcher_settings_now_playing_card_desc),
            checked = nowPlayingCard,
            onToggle = { LauncherNowPlayingSettings.setCardOnHome(context, !nowPlayingCard) }
        )
        PageToggle(
            label = stringResource(R.string.launcher_settings_resume_after_video),
            icon = Icons.Default.PlayArrow,
            description = stringResource(R.string.launcher_settings_resume_after_video_desc),
            checked = resumeAfterVideo,
            onToggle = { LauncherNowPlayingSettings.setResumeAfterVideo(context, !resumeAfterVideo) }
        )
        PageRow(
            label = stringResource(R.string.launcher_settings_now_playing_controls),
            icon = Icons.Default.Tune,
            description = stringResource(R.string.launcher_settings_now_playing_controls_desc),
            value = NowPlayingControl.entries.filter { it in cardControls }.map { stringResource(it.labelRes) }.joinToString(", ")
                .ifEmpty { stringResource(R.string.launcher_settings_none) },
            onClick = { showControlsDialog = true }
        )
        PageToggle(
            label = stringResource(R.string.launcher_settings_sports_scores),
            icon = Icons.Default.SportsScore,
            description = stringResource(R.string.launcher_settings_sports_scores_desc),
            checked = sportsScores,
            onToggle = { com.nuvio.tv.ui.screens.home.HomeSportsScores.setEnabled(context, !sportsScores) }
        )
        PageToggle(
            label = stringResource(R.string.launcher_settings_playing_dots),
            icon = Icons.Default.FiberManualRecord,
            description = stringResource(R.string.launcher_settings_playing_dots_desc),
            checked = playingDots,
            onToggle = { LauncherNowPlayingSettings.setPlayingDots(context, !playingDots) }
        )
        PageToggle(
            label = stringResource(R.string.launcher_settings_playing_in_menu),
            icon = Icons.Default.Menu,
            description = stringResource(R.string.launcher_settings_playing_in_menu_desc),
            checked = playingInMenu,
            onToggle = { LauncherNowPlayingSettings.setPlayingAppInMenu(context, !playingInMenu) }
        )
        }

        Section("troubleshooting", R.string.launcher_settings_troubleshooting, R.string.launcher_settings_troubleshooting_desc, Icons.Default.Build) {
            PageToggle(
                label = stringResource(R.string.launcher_settings_navigation_sounds),
                icon = Icons.Default.VolumeUp,
                description = stringResource(R.string.launcher_settings_navigation_sounds_desc),
                checked = navigationSounds,
                onToggle = { com.nuvio.tv.core.launcher.NavigationSounds.setEnabled(context, !navigationSounds) }
            )
            if (!roleIgnored) PageRow(
                label = stringResource(R.string.launcher_settings_home_choice),
                icon = Icons.Default.Home,
                description = stringResource(R.string.launcher_settings_home_choice_desc),
                value = stringResource(if (setup.isDefaultHome) R.string.launcher_settings_nuvio else R.string.launcher_settings_other),
                chevron = true,
                onClick = setup.requestDefaultHome
            )
            PageRow(
                label = stringResource(R.string.settings_open_home_settings),
                icon = Icons.Default.Settings,
                description = stringResource(R.string.launcher_settings_open_home_settings_desc),
                chevron = true,
                enabled = !setup.settingsUnavailable,
                onClick = setup.openHomeSettings
            )
            PageRow(
                label = stringResource(R.string.launcher_settings_override),
                icon = Icons.Default.Accessibility,
                description = stringResource(R.string.launcher_settings_override_desc),
                value = stringResource(
                    when {
                        setup.isAccessibilityActive -> R.string.launcher_settings_on
                        setup.isAccessibilityEnabled -> R.string.launcher_settings_starting
                        else -> R.string.launcher_settings_off
                    }
                ),
                chevron = true,
                onClick = setup.openAccessibilitySettings
            )
            // Only the override's key filtering costs volume its repeats, so there is nothing to choose without it.
            if (setup.isAccessibilityEnabled) VolumeButtonsRow()
            if (secureGranted) {
                PageToggle(
                    label = stringResource(R.string.launcher_settings_keep_override),
                    icon = Icons.Default.Lock,
                    description = stringResource(R.string.launcher_settings_keep_override_desc),
                    checked = keepOverride,
                    onToggle = {
                        keepOverride = !keepOverride
                        AccessibilityWatchdog.setOptIn(context, keepOverride)
                    }
                )
            }
            WakeHomeRecoveryToggle() // Wake-up Recovery (TCL), WakeHomeRecovery.kt
            // The launcher tools that were on the phone page's More options.
            if (selfSetup != null) LauncherDeviceTools(selfSetup)
            if (selfSetup == null) {
                Text(
                    stringResource(R.string.self_setup_unavailable_build),
                    color = androidx.compose.ui.graphics.Color(0xFFF0B35A),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
        }
        SettingsVerticalScrollIndicators(state = scroll)
        }
        }
    }
}

// Rows in Nuvio's own settings style, keeping this page's simple call sites.

@Composable
internal fun PageRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    value: String? = null,
    description: String? = null,
    @Suppress("UNUSED_PARAMETER") chevron: Boolean = true,
    enabled: Boolean = true
) = SettingsActionRow(
    title = label,
    subtitle = description,
    value = value,
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    leadingIcon = icon
)

@Composable
private fun PageToggle(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
    @Suppress("UNUSED_PARAMETER") icon: ImageVector? = null,
    description: String? = null
) = SettingsToggleRow(title = label, subtitle = description, checked = checked, onToggle = onToggle)

/** A setting with a few choices: OK or Right steps forward, Left steps back. */
@Composable
internal fun <T> PageChoice(
    label: String,
    options: List<T>,
    selected: T,
    optionLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    icon: ImageVector? = null,
    description: String? = null
) {
    val index = options.indexOf(selected).coerceAtLeast(0)
    fun step(by: Int) {
        if (options.isNotEmpty()) onSelect(options[(index + by + options.size) % options.size])
    }
    SettingsActionRow(
        title = label,
        subtitle = description,
        value = "‹  ${optionLabel(selected)}  ›",
        onClick = { step(1) },
        leadingIcon = icon,
        // The ‹ › around the value are the arrows; the row's own › would be a third.
        trailingIcon = NoArrow,
        modifier = Modifier.onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (event.key) {
                Key.DirectionLeft -> { step(-1); true }
                Key.DirectionRight -> { step(1); true }
                else -> false
            }
        }
    )
}

/** Draws nothing: takes the place of the settings row's trailing arrow. */
private val NoArrow = ImageVector.Builder("NoArrow", 1.dp, 1.dp, 1f, 1f).build()
