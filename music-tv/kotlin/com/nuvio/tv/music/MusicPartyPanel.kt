package com.nuvio.tv.music

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.Text
import com.music.bitchord.data.model.Song
import com.nuvio.tv.R
import com.nuvio.tv.livetv.mui.MuiItem
import com.nuvio.tv.livetv.mui.MuiMenu
import com.nuvio.tv.ui.components.MenuButton
import com.nuvio.tv.ui.screens.party.PartyAvatar
import com.nuvio.tv.ui.screens.party.partyColorOf
import com.nuvio.tv.ui.theme.NuvioTheme

/** Songs of the queue in view at once while a party is on, so that it isn't crowded (John). */
internal const val PARTY_SONGS = 4

/** How wide the code beside the songs is at most, and at least. */
private val CODE_ROOM_MOST = 300.dp
private val CODE_ROOM_SMALL = 112.dp

/**
 * Now Playing's Listening Party tab, in the Queue tab's place: the queue with who added what, the code to join beside it,
 * and under them Add Songs level with who is there. [songsHeight]: the songs and the code end with the cover; without it
 * (a phone on its side) there is little room.
 */
@Composable
internal fun PartyPanel(
    state: MusicPlayerStore.State,
    party: MusicPartyState,
    below: FocusRequester,
    addFocus: FocusRequester,
    songsHeight: Dp?,
    onAdd: () -> Unit
) {
    // It holds the party so that it is a new one with every addition, and the rows ask again.
    val by: (Song) -> String? = remember(party) { { song -> if (party.running) MusicPartyManager.addedBy(song.videoId) else null } }
    // Before the first song the code is large, where the cover will be.
    val code = state.song != null
    val join = stringResource(R.string.music_party_scan_join)
    val line = partyLine(party)
    val joinStyle = LocalTextStyle.current.copy(fontSize = MusicType.Body, lineHeight = MusicType.HeadingLine, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    val lineStyle = joinStyle.copy(fontSize = MusicType.Small, fontWeight = FontWeight.Normal)
    // The code is as large as its words, which take two rows or more in some languages, leave it.
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val room = if (songsHeight == null) CODE_ROOM_SMALL else remember(songsHeight, join, line, density, lineStyle) {
        with(density) {
            generateSequence(minOf(songsHeight, CODE_ROOM_MOST)) { it - 2.dp }.takeWhile { it > CODE_ROOM_SMALL }.firstOrNull { wide ->
                val width = Constraints(maxWidth = wide.roundToPx())
                wide + 8.dp + (measurer.measure(join, joinStyle, constraints = width).size.height + measurer.measure(line, lineStyle, constraints = width).size.height).toDp() <= songsHeight
            } ?: CODE_ROOM_SMALL
        }
    }
    QueuePanel(
        state, below, addFocus, onAdd, most = PARTY_SONGS, songsHeight = songsHeight, by = by,
        empty = if (state.song == null) stringResource(R.string.music_party_queue_starts) else stringResource(R.string.music_party_nothing_queued),
        emptyTitle = if (state.song == null) stringResource(R.string.music_party_waiting_first) else null,
        beside = if (!code) null else ({
            Column(Modifier.width(room).fillMaxHeight(), if (songsHeight == null) Arrangement.spacedBy(8.dp) else Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
                PartyCode(party.url, room)
                Column {
                    Text(join, Modifier.fillMaxWidth(), color = MusicPalette.text, style = joinStyle)
                    if (songsHeight != null) Text(line, Modifier.fillMaxWidth(), color = MusicPalette.textSecondary, style = lineStyle)
                }
            }
        }),
        besideAdd = {
            PartyOptions(party.locked)
            if (code && songsHeight != null) Row(Modifier.padding(start = 10.dp).width(room), Arrangement.spacedBy((-6).dp, Alignment.CenterHorizontally)) {
                party.guests.takeLast(PARTY_SONGS).reversed().forEach { Box(Modifier.background(NuvioTheme.colors.Background, CircleShape).padding(2.dp)) { PartyAvatar(it, null, partyColorOf(it), size = 28.dp) } }
            }
        }
    )
}

/** Who can add songs now, or why nobody can. */
@Composable
internal fun partyLine(party: MusicPartyState): String = stringResource(
    if (party.url == null) R.string.music_party_connect_wifi else if (party.locked) R.string.music_party_locked_status else R.string.music_party_everyone
)

/** The code guests scan to join the party, on paper as a camera needs it. */
@Composable
internal fun PartyCode(url: String?, size: Dp) {
    val code = rememberMusicQr(url) ?: return
    val spoken = stringResource(R.string.music_party_qr)
    Box(Modifier.size(size).semantics { contentDescription = spoken }.clip(RoundedCornerShape(NuvioTheme.radii.lg)).background(MusicLook.QrPaper).padding(size / 16)) {
        Image(code, null, Modifier.fillMaxSize())
    }
}

/** The code in the clean view, at the right of the song's name. */
@Composable
internal fun PartyCorner(url: String?) {
    if (url != null) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PartyCode(url, 96.dp)
        Text(stringResource(R.string.music_party_scan_join), Modifier.widthIn(max = 130.dp), color = MusicPalette.text, fontSize = MusicType.Small, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

/** A song's artist, and then who added it, by their picture and name. A long artist is cut before the name is. */
@Composable
internal fun PartyByLine(artist: String?, by: String?, color: Color, fontSize: TextUnit) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
    if (artist != null) Text(artist, Modifier.weight(1f, fill = false), color = color, fontSize = fontSize, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (!by.isNullOrBlank()) {
        PartyAvatar(by, null, partyColorOf(by), size = 16.dp)
        Text(by, Modifier.widthIn(max = 120.dp), color = color, fontSize = fontSize, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** What the host can do with the party, beside Add Songs. */
@Composable
private fun PartyOptions(locked: Boolean) {
    var open by remember { mutableStateOf(false) }
    MenuButton({ open = true }) { place, press ->
        Box(place) { MusicRoundButton(Icons.Default.MoreVert, stringResource(R.string.music_party_options), press) }
    }
    if (open) MuiMenu(
        title = stringResource(R.string.music_sidebar_party),
        items = listOf(
            MuiItem(stringResource(R.string.tv_link_party_open), selected = !locked) { MusicPartyManager.setLocked(!locked) },
            MuiItem(stringResource(R.string.music_party_clear_up_next)) { open = false; MusicPlayer.clearUpcoming(); MusicPartyManager.clearAdditions() },
            MuiItem(stringResource(R.string.music_party_end)) { open = false; MusicPartyManager.stop() }
        ),
        onClose = { open = false }
    )
}
