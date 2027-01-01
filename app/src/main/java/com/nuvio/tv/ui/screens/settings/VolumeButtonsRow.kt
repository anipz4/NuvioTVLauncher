package com.nuvio.tv.ui.screens.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R
import com.nuvio.tv.core.launcher.VolumeButtons
import com.nuvio.tv.ui.components.NuvioChoice
import com.nuvio.tv.ui.components.NuvioChoiceMenu

/** Settings -> Launcher: what holding volume does while the Home Button Override is on (see [VolumeButtons]). */
@Composable
internal fun VolumeButtonsRow() {
    val context = LocalContext.current
    var choice by remember { mutableStateOf(VolumeButtons.get(context)) }
    var choosing by remember { mutableStateOf(false) }
    SettingsActionRow(
        title = stringResource(R.string.launcher_settings_volume_buttons),
        subtitle = stringResource(R.string.launcher_settings_volume_buttons_desc),
        value = stringResource(choice.label),
        onClick = { choosing = true },
        leadingIcon = Icons.Default.VolumeUp
    )
    if (choosing) NuvioChoiceMenu(
        title = stringResource(R.string.launcher_settings_volume_buttons),
        choices = VolumeButtons.entries.map { NuvioChoice(it, stringResource(it.label), stringResource(it.note)) },
        selected = choice,
        onPick = {
            VolumeButtons.set(context, it)
            choice = it
            choosing = false
        },
        onDismiss = { choosing = false },
        subtitle = stringResource(R.string.launcher_settings_volume_menu_note)
    )
}

private val VolumeButtons.label: Int
    get() = when (this) {
        VolumeButtons.SMOOTH -> R.string.launcher_settings_volume_smooth
        VolumeButtons.ONE_STEP -> R.string.launcher_settings_volume_one_step
        VolumeButtons.LEFT_TO_TV -> R.string.launcher_settings_volume_left_to_tv
    }

private val VolumeButtons.note: Int
    get() = when (this) {
        VolumeButtons.SMOOTH -> R.string.launcher_settings_volume_smooth_desc
        VolumeButtons.ONE_STEP -> R.string.launcher_settings_volume_one_step_desc
        VolumeButtons.LEFT_TO_TV -> R.string.launcher_settings_volume_left_to_tv_desc
    }
