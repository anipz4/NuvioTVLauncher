package com.nuvio.tv.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.outlined.Share
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.tvlink.OnTvParty
import com.nuvio.tv.core.tvlink.PartyChange
import com.nuvio.tv.core.tvlink.PhoneSays
import com.nuvio.tv.core.util.knownText
import com.nuvio.tv.music.MusicArtwork
import com.nuvio.tv.music.MusicLook
import com.nuvio.tv.music.rememberMusicQr
import com.nuvio.tv.ui.components.NuvioActionButton
import com.nuvio.tv.ui.screens.party.PartyAvatar
import com.nuvio.tv.ui.screens.party.partyColorOf
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.util.spokenHeading
import com.nuvio.tv.youtube.shareLink

private enum class PartyPart { ADD_SONGS, INVITE }

/** The remote's Listening Party tab: starting the party in the TV's Music, and its queue with who added what once it is on. */
@Composable
internal fun ColumnScope.TvListeningPartyPage(state: PhoneTvState, party: OnTvParty, send: (PhoneSays) -> Unit) {
    var part by remember { mutableStateOf<PartyPart?>(null) }
    var options by remember { mutableStateOf(false) }
    val now = state.now
    fun change(what: PartyChange) = send(PhoneSays.Party(what))
    if (!party.running) return StartParty(party, now.title, ::change)
    when (part) {
        PartyPart.ADD_SONGS -> return TvAddSongsPage(now, send) { part = null }
        PartyPart.INVITE -> return InvitePage(party) { part = null }
        null -> Unit
    }
    TvPageParts(
        head = {
            Row(Modifier.fillMaxWidth().padding(horizontal = NuvioTheme.spacing.lg, vertical = NuvioTheme.spacing.xs), Arrangement.spacedBy(NuvioTheme.spacing.sm), Alignment.CenterVertically) {
                if (now.title.isEmpty()) TvTitle(stringResource(R.string.music_party_waiting_first), stringResource(R.string.music_party_everyone), Modifier.weight(1f), underLines = 2)
                else {
                    MusicArtwork(now.picture, Modifier.size(52.dp), cornerRadius = NuvioTheme.radii.sm, iconSize = 16.dp, name = now.title)
                    TvTitle(now.title, now.detail, Modifier.weight(1f))
                    PlayPause(now, 48.dp, filled = true, send = send)
                    SkipButton(now, forward = true, send)
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = NuvioTheme.spacing.lg, end = NuvioTheme.spacing.sm), Arrangement.spacedBy(NuvioTheme.spacing.md), Alignment.CenterVertically) {
                if (party.guests.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(-NuvioTheme.spacing.sm)) {
                    party.guests.forEach { Box(Modifier.background(NuvioTheme.colors.Background, CircleShape).padding(2.dp)) { PartyAvatar(it, null, partyColorOf(it), size = 28.dp) } }
                }
                Text(
                    stringResource(if (party.locked) R.string.music_party_locked_status else R.string.music_party_added_count, party.added), Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge, color = NuvioTheme.colors.TextSecondary, maxLines = 1
                )
                TapButton(Icons.Default.MoreVert, stringResource(R.string.music_party_options)) { options = true }
            }
            Line()
        }
    ) {
        // Nobody can add anything before they have the code.
        if (now.title.isEmpty()) Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = NuvioTheme.spacing.lg), Arrangement.spacedBy(NuvioTheme.spacing.md), Alignment.CenterHorizontally) { Invite(party) }
        else TvSongQueue(now, send) { part = PartyPart.ADD_SONGS }
    }
    if (options) MobileSheet({ options = false }) { close ->
        Text(
            stringResource(R.string.music_sidebar_party), Modifier.fillMaxWidth().padding(bottom = NuvioTheme.spacing.sm).spokenHeading(), style = MaterialTheme.typography.titleLarge,
            color = NuvioTheme.colors.TextPrimary, textAlign = TextAlign.Center
        )
        PartyOption(Icons.Default.QrCode2, stringResource(R.string.party_open_seat), stringResource(R.string.party_chat_invite_help)) { close { part = PartyPart.INVITE } }
        PartyOption(Icons.AutoMirrored.Filled.PlaylistAdd, stringResource(R.string.tv_link_party_open), on = !party.locked) { change(if (party.locked) PartyChange.UNLOCK else PartyChange.LOCK) }
        PartyOption(Icons.Default.ClearAll, stringResource(R.string.music_party_clear_up_next)) { close { change(PartyChange.CLEAR) } }
        PartyOption(Icons.Default.StopCircle, stringResource(R.string.music_party_end)) { close { change(PartyChange.END) } }
    }
}

@Composable
private fun ColumnScope.StartParty(party: OnTvParty, song: String, change: (PartyChange) -> Unit) = Column(
    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = NuvioTheme.spacing.md), Arrangement.spacedBy(NuvioTheme.spacing.md)
) {
    Column(Modifier.padding(horizontal = NuvioTheme.spacing.lg), Arrangement.spacedBy(NuvioTheme.spacing.md)) {
        Text(stringResource(R.string.music_sidebar_party), Modifier.spokenHeading(), style = MaterialTheme.typography.headlineSmall, color = NuvioTheme.colors.TextPrimary)
        PartyNote(stringResource(R.string.music_party_start_help))
        NuvioActionButton(
            stringResource(R.string.music_party_start_title), { change(PartyChange.START) }, Modifier.fillMaxWidth(), primary = true, lift = false,
            textModifier = Modifier.fillMaxWidth(), maxLines = 2 // In the middle
        )
        party.error?.let { Text(knownText(it), style = MaterialTheme.typography.bodyMedium, color = NuvioTheme.colors.Error) }
        if (song.isNotEmpty()) PartyNote(stringResource(R.string.music_party_starts_with, song))
        Line()
    }
    PartyOption(Icons.AutoMirrored.Filled.PlaylistAdd, stringResource(R.string.tv_link_party_open), on = !party.locked) { change(if (party.locked) PartyChange.UNLOCK else PartyChange.LOCK) }
}

@Composable
private fun ColumnScope.InvitePage(party: OnTvParty, onClose: () -> Unit) = PartyInvitePage(onClose) { Invite(party, it) }

/** The page to invite people to a party on the TV. [content] gets how large a code may be. */
@Composable
internal fun ColumnScope.PartyInvitePage(onClose: () -> Unit, content: @Composable ColumnScope.(Dp) -> Unit) {
    BackHandler(onBack = onClose)
    Row(Modifier.fillMaxWidth().padding(start = NuvioTheme.spacing.sm, end = NuvioTheme.spacing.lg), verticalAlignment = Alignment.CenterVertically) {
        TapButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back), onClick = onClose)
        TvTitle(stringResource(R.string.party_open_seat), "", Modifier.weight(1f), large = true)
    }
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        // All of the code is in view, on a phone held sideways too.
        val code = minOf(CODE, maxHeight - NuvioTheme.spacing.lg * 2)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = NuvioTheme.spacing.lg), Arrangement.spacedBy(NuvioTheme.spacing.md), Alignment.CenterHorizontally) { content(code) }
    }
}

private val CODE = 220.dp

/** The code guests scan, and its link to send. */
@Composable
private fun Invite(party: OnTvParty, size: Dp = CODE) {
    val url = party.url
    if (url == null) return Box(Modifier.padding(horizontal = NuvioTheme.spacing.xl)) { PartyNote(stringResource(R.string.music_party_connect_wifi)) }
    GuestCode(
        url, stringResource(R.string.music_party_qr), stringResource(R.string.music_party_scan_join), stringResource(R.string.music_party_everyone), stringResource(R.string.party_share_listening),
        stringResource(R.string.music_sidebar_party), size
    )
}

/** The code of a web page for guests on this Wi-Fi, and a button that sends its address with [words] before it. */
@Composable
internal fun GuestCode(url: String, spoken: String, title: String, help: String, words: String, party: String, size: Dp = CODE) {
    val context = LocalContext.current
    rememberMusicQr(url)?.let { code ->
        Box(Modifier.size(size).clip(RoundedCornerShape(NuvioTheme.radii.lg)).background(MusicLook.QrPaper).padding(NuvioTheme.spacing.md)) {
            Image(code, spoken, Modifier.fillMaxSize())
        }
    }
    TvTitle(title, help, Modifier.padding(horizontal = NuvioTheme.spacing.xl), centered = true, underLines = 3)
    NuvioActionButton(stringResource(R.string.nutube_share), { context.shareLink("$words\n$url", party) }, icon = Icons.Outlined.Share, compact = true, lift = false)
}

@Composable
private fun Line() = Spacer(Modifier.fillMaxWidth().height(1.dp).background(NuvioTheme.colors.Border))
