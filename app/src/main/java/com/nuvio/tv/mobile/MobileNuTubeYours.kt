package com.nuvio.tv.mobile

import androidx.compose.ui.focus.FocusRequester
import androidx.compose.material.icons.filled.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.ui.components.NuvioSectionHeading
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.youtube.FOCUS_ROOM
import com.nuvio.tv.youtube.IconChip
import com.nuvio.tv.youtube.ItemCard
import com.nuvio.tv.youtube.YouTubeViewModel
import com.nuvio.tv.youtube.YtItem
import com.nuvio.tv.youtube.YtYours
import com.nuvio.tv.youtube.checkBell
import com.nuvio.tv.youtube.openMenu
import com.nuvio.tv.youtube.openYours
import com.nuvio.tv.youtube.rememberNuTubeHomeCardWidth

/** Your downloads, over the Library's lists. */
@Composable
internal fun NuTubeDownloadsRow(onDownloads: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onDownloads).padding(horizontal = NUTUBE_EDGE, vertical = NuvioTheme.spacing.lg),
    horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.lg), verticalAlignment = Alignment.CenterVertically
) {
    Icon(Icons.Default.Download, contentDescription = null, tint = NuvioTheme.colors.TextPrimary, modifier = Modifier.size(24.dp))
    Text(stringResource(R.string.nutube_dl_downloads), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = NuvioTheme.colors.TextPrimary)
    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = NuvioTheme.colors.TextSecondary)
}

/** A row's heading in the Library; See All opens the whole list. */
@Composable
internal fun LibraryHeading(title: String, all: YtYours, viewModel: YouTubeViewModel, modifier: Modifier) = Row(
    modifier.fillMaxWidth().padding(top = NuvioTheme.spacing.md), verticalAlignment = Alignment.CenterVertically
) {
    NuvioSectionHeading(title, Modifier.weight(1f))
    Text(
        stringResource(R.string.nutube_see_all), style = MaterialTheme.typography.labelLarge, color = NuvioTheme.colors.Secondary,
        modifier = Modifier.clip(CircleShape).clickable(role = Role.Button) { viewModel.openYours(all) }.padding(NuvioTheme.spacing.md)
    )
}

/** Small cards in a row that scrolls sideways. */
@Composable
internal fun LibraryCards(items: List<YtItem>, viewModel: YouTubeViewModel, onPlay: (YtItem) -> Unit) {
    val width = rememberNuTubeHomeCardWidth()
    LazyRow(contentPadding = PaddingValues(horizontal = FOCUS_ROOM)) {
        items(items, key = { it.videoId ?: it.title }) { item ->
            ItemCard(item, viewModel, Modifier.width(width), onFocused = {}, onLongClick = { viewModel.openMenu(item) }) { onPlay(item) }
        }
    }
}

/** The dot that says there is something new. */
@Composable
private fun BoxScope.NewDot() = Box(Modifier.align(Alignment.TopEnd).padding(NuvioTheme.spacing.sm).size(10.dp).clip(CircleShape).background(NuvioTheme.colors.Secondary))

/** Your picture at the right of nuTube's top line, which opens the settings, with a dot when your channels have something new since you last looked. The gear stands in for it when there is none. */
@Composable
internal fun NuTubePictureButton(viewModel: YouTubeViewModel, /** Signed in, and the account has been looked up. */ ready: Boolean, picture: String?, modifier: Modifier, downFocus: FocusRequester?, onClick: () -> Unit) {
    LaunchedEffect(ready) { if (ready) viewModel.checkBell() }
    val new by viewModel.bellNew.collectAsState()
    Box {
        IconChip(Icons.Default.Settings, stringResource(R.string.nutube_settings_title), downFocusRequester = downFocus, pictureUrl = picture, modifier = modifier, onClick = onClick)
        if (new && ready) NewDot()
    }
}
