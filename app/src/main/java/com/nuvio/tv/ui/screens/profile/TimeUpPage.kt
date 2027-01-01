package com.nuvio.tv.ui.screens.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.timelimit.TimeState
import com.nuvio.tv.ui.components.NuvioActionButton
import com.nuvio.tv.ui.components.ProfileAvatarCircle
import com.nuvio.tv.ui.screens.detail.requestFocusAfterFrames
import com.nuvio.tv.ui.screens.home.HomeProfile
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.util.spokenHeading

/** Stands over the whole app while [profile] may not watch: [state] is a used-up day or locked hours. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TimeUpPage(profile: HomeProfile, state: TimeState, primaryName: String, onAddTime: () -> Unit, onSwitch: () -> Unit) {
    val context = LocalContext.current
    val add = remember { FocusRequester() }
    LaunchedEffect(Unit) { add.requestFocusAfterFrames() }
    val (title, text) = when (state) {
        is TimeState.UsedUp -> stringResource(R.string.time_limits_up_title) to
            stringResource(R.string.time_limits_up_text, profile.name, lengthLabel(state.minutes))
        is TimeState.Locked -> stringResource(R.string.time_limits_locked_title, clockLabel(context, state.until)) to
            stringResource(R.string.time_limits_locked_text, profile.name)
        is TimeState.Open -> return
    }
    // A phone held sideways is too low for the full size: the last line would start off the screen.
    val low = LocalConfiguration.current.screenHeightDp < 480
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        ProfileSelectionBackground(parseProfileColor(profile.colorHex), null)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = NuvioTheme.spacing.xxl, vertical = if (low) NuvioTheme.spacing.md else NuvioTheme.spacing.xxl).widthIn(max = 640.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)
        ) {
            ProfileAvatarCircle(profile.name, profile.colorHex, Modifier.padding(bottom = NuvioTheme.spacing.sm), size = if (low) 64.dp else 104.dp, avatarImageUrl = profile.avatarImageUrl)
            Text(title, Modifier.spokenHeading(), style = MaterialTheme.typography.displaySmall, color = NuvioTheme.colors.TextPrimary, textAlign = TextAlign.Center)
            Text(text, style = MaterialTheme.typography.titleMedium, color = NuvioTheme.colors.TextSecondary, textAlign = TextAlign.Center)
            FlowRow(
                Modifier.padding(vertical = NuvioTheme.spacing.lg),
                horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.lg, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)
            ) {
                NuvioActionButton(stringResource(R.string.time_limits_add), onAddTime, Modifier.focusRequester(add))
                NuvioActionButton(stringResource(R.string.time_limits_switch), onSwitch)
            }
            Text(
                stringResource(R.string.time_limits_up_hint, primaryName),
                style = MaterialTheme.typography.bodyMedium, color = NuvioTheme.colors.TextTertiary, textAlign = TextAlign.Center
            )
        }
    }
}
