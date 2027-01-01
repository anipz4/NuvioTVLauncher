package com.nuvio.tv.youtube

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel

/** The comments of the video [YouTubeViewModel.commentsOf], over the list. */
@Composable
internal fun NuTubeFeedComments(feed: YouTubeViewModel, onPlay: (YtItem) -> Unit) {
    val item = feed.commentsOf.collectAsState().value ?: return
    val id = item.videoId ?: return
    val details: YouTubePlayerViewModel = hiltViewModel(key = "feed comments")
    LaunchedEffect(id) { details.load(id) }
    val state by details.state.collectAsState()
    Box(Modifier.fillMaxSize()) {
        NuTubeCommentsSheet(
            details,
            // Until they are in, not those of the video before.
            if (state.info == null || state.info?.videoId == id) state else YtPlayerState(loading = true),
            onClose = { feed.commentsOf.value = null },
            onSeekTo = { feed.commentsOf.value = null; feed.openCard(item, listOf(item), onPlay) }
        )
    }
}
