/*
 * Nuvio One by zoga2o3-ops and contributors. Original source and history
 * https://github.com/zoga2o3-ops/Nuvio-One/blob/54951ad0aca957299fea1d38f13b76e08097ff60/app/src/main/java/com/nuvio/tv/music/MusicNowPlayingScreen.kt
 * Adapted for Nuvio + IPTV on 2026-12-16. See MEDIA_CREDITS.md.
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.nuvio.tv.music

import com.nuvio.tv.ui.screens.home.rememberRowEndEase
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.music.bitchord.data.model.Song
import com.nuvio.tv.R
import com.nuvio.tv.mobile.mobileHold
import com.nuvio.tv.mobile.rememberIsMobileView
import com.nuvio.tv.mobile.rememberIsPhoneDevice
import com.nuvio.tv.ui.components.listEdgeFade
import com.nuvio.tv.ui.util.tryRequestFocus
import kotlin.math.floor

/**
 * What plays after this song. OK jumps to one. On a TV, holding OK takes it out of the queue, and Add Songs stays under
 * the list ([onAdd]), where holding Down jumps to.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun QueuePanel(
    state: MusicPlayerStore.State,
    /** Where Down goes from the last song. */
    below: FocusRequester,
    addFocus: FocusRequester? = null,
    onAdd: (() -> Unit)? = null,
    /** Exactly this many songs in view, sharing the height. */
    most: Int? = null,
    /** How tall the songs are together, instead of as tall as fits. */
    songsHeight: Dp? = null,
    /** Who added a song, while a party is on. */
    by: ((Song) -> String?)? = null,
    /** What it says without songs, and a heading over it. */
    empty: String? = null,
    emptyTitle: String? = null,
    /** At the right of the songs, and of Add Songs. */
    beside: (@Composable () -> Unit)? = null,
    besideAdd: (@Composable () -> Unit)? = null
) {
    val tv = !rememberIsPhoneDevice()
    val songs = state.upNext
    // A song keeps its row, and the highlight, when one before it goes.
    val keys = remember(songs) { songKeys(songs) }
    val focus = remember { mutableMapOf<String, FocusRequester>() }
    // The hold that removed a song goes on over the next one, which it must not press.
    var holding by remember { mutableStateOf(false) }

    // Down held in the list went to Add Songs; until it is let go it goes no further.
    var jumped by remember { mutableStateOf(false) }
    fun heldDown(event: KeyEvent) = event.key == Key.DirectionDown && event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount > 0

    fun remove(at: Int) {
        holding = true
        val next = keys.getOrNull(at + 1) ?: keys.getOrNull(at - 1)
        if (next == null || focus[next]?.tryRequestFocus() != true) addFocus?.tryRequestFocus()
        MusicPlayer.removeFromQueue(state.index + 1 + at)
        if (by != null) MusicPartyManager.forgetAddition(songs[at].videoId)
    }

    Column(
        Modifier.fillMaxSize().onPreviewKeyEvent { event ->
            if (jumped && heldDown(event)) return@onPreviewKeyEvent true
            jumped = false
            val swallow = holding && (event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter)
            if (swallow && (event.type == KeyEventType.KeyUp || event.nativeKeyEvent.repeatCount == 0)) holding = false
            swallow && (event.type == KeyEventType.KeyUp || event.nativeKeyEvent.repeatCount > 0)
        }
    ) {
        Row(if (songsHeight != null) Modifier.height(songsHeight) else Modifier.weight(1f), Arrangement.spacedBy(20.dp)) {
        if (songs.isEmpty()) Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopStart) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (emptyTitle != null) Text(emptyTitle, color = MusicPalette.text, fontSize = MusicType.Title, fontWeight = FontWeight.SemiBold)
            Text(
                text = empty ?: stringResource(if (state.repeatMode == RepeatMode.ALL) R.string.music_p2_the_queue_starts_over_when else R.string.music_p2_this_is_the_last_track),
                color = MusicPalette.textMuted,
                fontSize = if (emptyTitle == null) MusicType.Small else MusicType.Body
            )
            }
        } else {
            val listState = rememberLazyListState()
            val upright = rememberIsMobileView()
            BoxWithConstraints(
                Modifier.weight(1f).fillMaxHeight().onPreviewKeyEvent { event ->
                    if (addFocus != null && heldDown(event)) jumped = addFocus.tryRequestFocus()
                    jumped
                }
            ) {
            // The remote sees whole songs only: as many as fit, and it scrolls by one.
            val rowHeight = if (most == null) QUEUE_ROW else ((maxHeight + QUEUE_GAP) / most - QUEUE_GAP).coerceAtLeast(QUEUE_ROW_LEAST).let { with(LocalDensity.current) { floor(it.toPx()).toDp() } } // Rounded up, the last would not fit.
            val row = with(LocalDensity.current) { rowHeight.roundToPx() + QUEUE_GAP.roundToPx() }
            val gap = with(LocalDensity.current) { QUEUE_GAP.roundToPx() }
            val whole = with(LocalDensity.current) { (((constraints.maxHeight + gap) / row).coerceIn(1, most ?: Int.MAX_VALUE) * row - gap).toDp() }
            CompositionLocalProvider(LocalBringIntoViewSpec provides if (upright) LocalBringIntoViewSpec.current else rememberRowEndEase(remember(row) { SecondRow(row) }, listState)) { LazyColumn(
                state = listState,
                modifier = if (upright) Modifier.fillMaxSize().listEdgeFade(listState) else Modifier.fillMaxWidth().height(whole).then(if (tv) Modifier else Modifier.listEdgeFade(listState)),
                contentPadding = PaddingValues(bottom = if (upright) 8.dp else 0.dp),
                verticalArrangement = Arrangement.spacedBy(QUEUE_GAP)
            ) {
                itemsIndexed(items = songs, key = { index, _ -> keys[index] }) { index, item ->
                    var menu by remember { mutableStateOf(false) }
                    val play = { MusicPlayer.jumpTo(state.index + 1 + index) }
                    if (menu) MusicSongMenu(item, onPlay = play, onClose = { menu = false })
                    QueueSongRow(
                        song = item,
                        modifier = Modifier.focusRequester(focus.getOrPut(keys[index]) { FocusRequester() }),
                        number = index + 1,
                        height = rowHeight,
                        by = by?.invoke(item),
                        onDown = if (index == songs.lastIndex && onAdd == null) ({ below.tryRequestFocus() }) else null,
                        onHold = { if (tv) remove(index) else menu = true },
                        onClick = play
                    )
                }
            } }
            }
        }
        beside?.invoke()
        }
        if (onAdd != null) GlassButtons {
            Row(Modifier.padding(top = if (songsHeight == null) 8.dp else 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    MusicButton(
                        stringResource(R.string.tv_link_add_songs), onAdd,
                        Modifier.fillMaxWidth().then(if (addFocus != null) Modifier.focusRequester(addFocus) else Modifier),
                        icon = Icons.Default.Add, lift = false
                    )
                }
                besideAdd?.invoke()
            }
        }
    }
}

/** A queue's row, and the room between two. */
private val QUEUE_ROW = 58.dp
private val QUEUE_GAP = 2.dp
/** A queue's row at its usual height, to see how many fit. */
internal val QUEUE_ROW_ROOM = QUEUE_ROW + QUEUE_GAP
private val QUEUE_ROW_LEAST = 44.dp

/** Keeps the highlighted song second from the top, so the ones before and after it show. [row]: a row and the room under it. */
@OptIn(ExperimentalFoundationApi::class)
private class SecondRow(private val row: Int) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        if (containerSize < 2 * row + size) super.calculateScrollDistance(offset, size, containerSize) else offset - row
}

/** A key for each song that stays its own when others come and go, also for one that is in the list twice. */
internal fun songKeys(songs: List<Song>): List<String> {
    val seen = mutableMapOf<String, Int>()
    return songs.map { song -> "${song.videoId}#${seen.merge(song.videoId, 1, Int::plus)}" }
}

/** A song beside the cover: in the queue with its place in it ([number]), and among the songs to add with what OK does ([trailing]). */
@Composable
internal fun QueueSongRow(
    song: Song,
    modifier: Modifier = Modifier,
    number: Int? = null,
    height: Dp = QUEUE_ROW,
    /** Who added it, while a party is on. */
    by: String? = null,
    onDown: (() -> Boolean)? = null,
    onHold: (() -> Unit)? = null,
    trailing: (@Composable (ink: Color) -> Unit)? = null,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val holdScope = rememberCoroutineScope()
    val hold = remember { MusicHold() }
    val ink = musicInk(focused)
    Row(
        modifier
            .fillMaxWidth()
            .height(height)
            .onFocusChanged { focused = it.isFocused }
            .then(if (onHold == null) Modifier else Modifier.onPreviewKeyEvent { e -> hold.onKey(e, holdScope, onHold) }.mobileHold(onHold))
            .musicFrosted(focused)
            .onPreviewKeyEvent { event ->
                event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown && onDown != null && onDown()
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (number != null) Text(
            text = number.toString(),
            color = ink.copy(alpha = 0.6f),
            fontSize = MusicType.Small,
            modifier = Modifier.width(18.dp)
        )
        MusicArtwork(
            url = song.thumbnailUrl,
            name = song.title,
            modifier = Modifier.size(minOf(40.dp, height - 12.dp)),
            cornerRadius = 6.dp,
            iconSize = 16.dp
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = song.title,
                color = ink,
                fontSize = MusicType.Body,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            PartyByLine(song.artist, by, ink.copy(alpha = 0.78f), MusicType.Small)
        }
        if (by == null) song.durationText?.let {
            Text(text = it, color = ink.copy(alpha = 0.6f), fontSize = MusicType.Small)
        }
        trailing?.invoke(ink)
    }
}
