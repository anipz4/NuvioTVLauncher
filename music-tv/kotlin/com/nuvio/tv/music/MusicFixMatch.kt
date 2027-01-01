package com.nuvio.tv.music

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.music.bitchord.data.model.Song
import com.nuvio.tv.R
import com.nuvio.tv.music.MusicFilters.isYouTubeTrack
import com.nuvio.tv.ui.components.NuvioMenuRow
import com.nuvio.tv.ui.screens.collection.NuvioTextField
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.youtube.NuTubeSheet
import com.nuvio.tv.youtube.NuTubeSheetRow
import com.nuvio.tv.youtube.focusSoon
import kotlinx.coroutines.delay

/** Whether [song] can have the wrong match: it is Spotify's, or in Liked Songs or a playlist here. */
@Composable
internal fun rememberFixable(song: Song): Boolean {
    val liked by MusicLibrary.liked.collectAsState()
    val playlists by MusicLibrary.playlists.collectAsState()
    return remember(song, liked, playlists) {
        song.isYouTubeTrack() && (MusicSpotify.isSpotifys(song) || (playlists.map { it.songs } + listOf(liked)).any { songs -> songs.any { it.videoId == song.videoId } })
    }
}

/** Fix Song Match in a song's menu: YouTube Music's songs that [song] could be, to pick the right one from, or a search for it. */
@Composable
internal fun MusicFixMatch(song: Song, onClose: () -> Unit) {
    // Null until Search for Another is picked.
    var words by remember { mutableStateOf<String?>(null) }
    var tries by remember { mutableIntStateOf(0) }
    // Null while they are looked up.
    var found by remember { mutableStateOf<Result<List<Song>>?>(null) }
    val asked = words?.trim()?.ifEmpty { null }
    val box = remember { FocusRequester() }
    val top = remember { FocusRequester() }
    LaunchedEffect(asked, tries) {
        found = null
        if (asked != null) delay(TYPING_MS)
        found = try { Result.success(MusicSpotify.choices(song, asked)) } catch (e: SearchFailed) { Result.failure(e) }
    }
    val searching = words != null
    LaunchedEffect(searching) { if (searching) focusSoon(box) }
    LaunchedEffect(found) { if (!searching && found != null) focusSoon(top) }

    NuTubeSheet(
        title = stringResource(R.string.music_fix_match_pick),
        subtitle = listOf(song.title, song.artist).filter { it.isNotBlank() }.joinToString(" · "),
        onClose = onClose
    ) { first ->
        words?.let { typed ->
            NuvioTextField(typed, { words = it }, Modifier.fillMaxWidth(), placeholder = stringResource(R.string.nutube_search), focusRequester = box)
        }
        val choices = found?.getOrNull()
        when {
            found == null -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { MusicLoading() }
            choices == null -> {
                Note(stringResource(R.string.music_error_search))
                NuTubeSheetRow(stringResource(R.string.music_error_try_again), requester = top, onClick = { tries++ })
            }
            choices.isEmpty() -> Note(stringResource(R.string.music_p2_no_results))
        }
        choices?.forEachIndexed { index, choice ->
            key(choice.videoId) {
                val used = choice.videoId == song.videoId
                NuvioMenuRow(
                    label = choice.title,
                    description = choice.artist.ifBlank { null },
                    value = if (used) stringResource(R.string.music_fix_match_used) + " \u2713" else choice.durationText,
                    leading = { MusicArtwork(choice.thumbnailUrl, Modifier.size(40.dp), cornerRadius = 6.dp, iconSize = 16.dp, name = choice.title) },
                    modifier = if (index == 0) Modifier.focusRequester(top) else Modifier,
                    onClick = {
                        onClose()
                        if (!used) MusicSpotify.fix(song, choice)
                    }
                )
            }
        }
        if (!searching) NuTubeSheetRow(stringResource(R.string.music_fix_match_search), requester = first, onClick = { words = "" })
        Note(stringResource(R.string.music_fix_match_note))
    }
}

@Composable
private fun Note(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = NuvioTheme.colors.TextSecondary)

/** How long typing rests before the search is asked, so that not every letter is. */
private const val TYPING_MS = 500L
