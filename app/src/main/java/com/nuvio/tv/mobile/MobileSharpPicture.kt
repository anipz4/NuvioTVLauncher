package com.nuvio.tv.mobile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.nuvio.tv.core.performance.PerformanceMode
import com.nuvio.tv.ui.screens.detail.upgradeTmdbImageUrl
import kotlinx.coroutines.delay

private const val TMDB_PICTURES = "https://image.tmdb.org/t/p/"

/** How long a title stays before its sharp picture is fetched, so leafing through titles costs no large downloads. */
private const val SETTLED_MS = 500L

/** The tallest it is decoded, in pixels: enough for a phone, and well under a 4K picture's memory. */
private const val SHARP_HEIGHT = 1600

/** The full-size copy of a smaller TMDB picture, or null when there is none to get. */
internal fun fullPictureUrl(url: String?): String? =
    url?.takeIf { it.startsWith(TMDB_PICTURES) }?.let { small -> upgradeTmdbImageUrl(small, "original").takeIf { it != small } }

/**
 * The full-size copy of [url], over the smaller one that was up at once: an upright phone shows a narrow part of a wide
 * picture, tall, which enlarges TMDB's 1280 pixels more than twice. Not in Performance Mode.
 */
@Composable
internal fun MobileSharpPicture(url: String?, alignment: Alignment, modifier: Modifier) {
    val light by PerformanceMode.active.collectAsStateWithLifecycle()
    val full = fullPictureUrl(url)?.takeUnless { light } ?: return
    var settled by remember(full) { mutableStateOf(false) }
    LaunchedEffect(full) { delay(SETTLED_MS); settled = true }
    if (!settled) return
    val context = LocalContext.current
    AsyncImage(
        model = remember(context, full) { ImageRequest.Builder(context).data(full).size(SHARP_HEIGHT * 16 / 9, SHARP_HEIGHT).crossfade(true).build() },
        contentDescription = null,
        contentScale = ContentScale.Crop,
        alignment = alignment,
        modifier = modifier
    )
}
