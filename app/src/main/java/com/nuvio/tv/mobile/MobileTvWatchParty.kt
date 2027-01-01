@file:OptIn(ExperimentalLayoutApi::class)

package com.nuvio.tv.mobile

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import com.nuvio.tv.ui.util.spokenSlider
import com.nuvio.tv.ui.screens.party.PartyOnScreenChoices
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Tv
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.party.PARTY_CODE_LENGTH
import com.nuvio.tv.core.party.PartyChat
import com.nuvio.tv.core.party.PartyLook
import com.nuvio.tv.core.party.PartyMemberStatus
import com.nuvio.tv.core.party.formatPartyCode
import com.nuvio.tv.core.party.next
import com.nuvio.tv.core.party.normalizePartyCode
import com.nuvio.tv.core.tvlink.OnTvPartyMessage
import com.nuvio.tv.core.tvlink.OnTvPartyPerson
import com.nuvio.tv.core.tvlink.OnTvWatchParty
import com.nuvio.tv.core.tvlink.PhoneSays
import com.nuvio.tv.core.tvlink.WatchPartyChange
import com.nuvio.tv.livetv.ui.spokenSwitch
import com.nuvio.tv.ui.components.NuvioActionButton
import com.nuvio.tv.ui.components.NuvioSwitch
import com.nuvio.tv.ui.components.nuvioFieldLook
import com.nuvio.tv.ui.screens.party.PartyAvatar
import com.nuvio.tv.ui.screens.party.label
import com.nuvio.tv.ui.screens.party.messageRes
import com.nuvio.tv.ui.screens.party.partyColorOf
import com.nuvio.tv.ui.screens.party.partyInvitation
import com.nuvio.tv.ui.screens.party.partyName
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.util.spokenHeading
import com.nuvio.tv.ui.util.textBoxKeys
import com.nuvio.tv.youtube.shareLink
import com.nuvio.tv.ui.screens.player.formatTime

/** The remote's Watch Party tab: starting or joining one on the TV, and its chat once the TV is in one. */
@Composable
internal fun ColumnScope.TvWatchPartyPage(state: PhoneTvState, party: OnTvWatchParty, send: (PhoneSays) -> Unit) =
    if (party.running) PartyChatPage(state, party, send) else StartOrJoin(state, party, send)

@Composable
private fun ColumnScope.StartOrJoin(state: PhoneTvState, party: OnTvWatchParty, send: (PhoneSays) -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    /** Asked to start or join: a problem from before that is an old one. */
    var asked by remember { mutableStateOf(false) }
    val blocked = party.blocked
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = NuvioTheme.spacing.lg, vertical = NuvioTheme.spacing.md), Arrangement.spacedBy(NuvioTheme.spacing.md)
    ) {
        Text(stringResource(R.string.party_start_title), Modifier.spokenHeading(), style = MaterialTheme.typography.headlineSmall, color = NuvioTheme.colors.TextPrimary)
        PartyNote(stringResource(R.string.party_chat_start_help))
        if (blocked != null) {
            Text(stringResource(blocked.messageRes), style = MaterialTheme.typography.bodyLarge, color = NuvioTheme.colors.TextPrimary)
            return@Column
        }
        if (party.canStart) {
            NuvioActionButton(
                stringResource(R.string.party_start_action), { asked = true; code = ""; send(PhoneSays.WatchParty(WatchPartyChange.START)) }, Modifier.fillMaxWidth(),
                primary = true, enabled = !party.busy, lift = false, textModifier = Modifier.fillMaxWidth(), maxLines = 2 // In the middle
            )
            PartyNote(stringResource(R.string.party_chat_starts_with, state.now.title))
            Spacer(Modifier.fillMaxWidth().height(1.dp).background(NuvioTheme.colors.Border))
        }
        Text(stringResource(R.string.party_join_title), Modifier.spokenHeading(), style = MaterialTheme.typography.titleLarge, color = NuvioTheme.colors.TextPrimary)
        PartyNote(stringResource(R.string.party_chat_join_help))
        CodeBoxes(code, enabled = !party.busy) { typed ->
            code = typed
            asked = typed.length == PARTY_CODE_LENGTH
            if (asked) send(PhoneSays.WatchParty(WatchPartyChange.JOIN, typed))
        }
        val problem = party.problem
        when {
            party.busy -> PartyNote(stringResource(R.string.music_mx_connecting))
            asked && problem != null -> Text(stringResource(problem.messageRes), style = MaterialTheme.typography.bodyMedium, color = NuvioTheme.colors.Error)
        }
    }
}

/** A box for each letter of the party's code; a pasted code or link fills them all. */
@Composable
private fun CodeBoxes(code: String, enabled: Boolean, onCode: (String) -> Unit) = BasicTextField(
    code, { text -> normalizePartyCode(text.substringAfterLast('/')).take(PARTY_CODE_LENGTH).let { if (it != code) onCode(it) } }, enabled = enabled, singleLine = true, cursorBrush = SolidColor(androidx.compose.ui.graphics.Color.Transparent),
    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, KeyboardType.Password, ImeAction.Done),
    modifier = Modifier.fillMaxWidth().textBoxKeys(),
    decorationBox = {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(NuvioTheme.spacing.sm)) {
            repeat(PARTY_CODE_LENGTH) { place ->
                Box(Modifier.weight(1f).height(56.dp).nuvioFieldLook(place == code.length), Alignment.Center) {
                    Text(code.getOrNull(place)?.toString().orEmpty(), style = MaterialTheme.typography.headlineSmall, color = NuvioTheme.colors.TextPrimary)
                }
            }
        }
    }
)

@Composable
private fun ColumnScope.PartyChatPage(state: PhoneTvState, party: OnTvWatchParty, send: (PhoneSays) -> Unit) {
    var options by remember { mutableStateOf(false) }
    var inviting by remember { mutableStateOf(false) }
    if (inviting) return InvitePage(party) { inviting = false }
    // Over the keyboard there is only room for the messages.
    val typing = WindowInsets.isImeVisible
    TvPageParts(
        head = {
            if (!typing) {
                Row(Modifier.fillMaxWidth().padding(start = NuvioTheme.spacing.lg, end = NuvioTheme.spacing.lg), Arrangement.spacedBy(NuvioTheme.spacing.xs), Alignment.CenterVertically) {
                    val time = formatTime(rememberTvPosition(state)).takeIf { party.watching }
                    TvTitle(party.title, listOfNotNull(time, party.status()).joinToString(" • "), Modifier.weight(1f), underLines = 2)
                    if (party.watching) {
                        SkipButton(state.now, forward = false, send)
                        PlayPause(state.now, 48.dp, filled = true, send = send)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(start = NuvioTheme.spacing.lg, end = NuvioTheme.spacing.sm), Arrangement.spacedBy(NuvioTheme.spacing.md), Alignment.CenterVertically) {
                    Faces(party)
                    Text(formatPartyCode(party.code), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = NuvioTheme.colors.TextSecondary, maxLines = 1)
                    TapButton(Icons.Default.PersonAdd, stringResource(R.string.party_open_seat)) { inviting = true }
                    TapButton(Icons.Default.MoreVert, stringResource(R.string.party_chat_more)) { options = true }
                }
                Spacer(Modifier.fillMaxWidth().height(1.dp).background(NuvioTheme.colors.Border))
            }
        }
    ) {
        Messages(party, send) { inviting = true }
        if (!typing) Reactions(send)
        MessageField(send)
    }
    if (options) PartyOptions(party, send) { options = false }
}

/** Who is in the party: those with a seat, then the guests, with a small phone on them. */
@Composable
private fun Faces(party: OnTvWatchParty) {
    val people = party.people.take(MOST_FACES)
    val guests = party.guests.take(MOST_GUEST_FACES)
    val more = party.people.size + party.guests.size - people.size - guests.size
    val names = party.people.map { it.name } + party.guests.map { guest -> partyName(guest.name, party.people.firstOrNull { it.id == guest.of }?.name) }
    val ring = Modifier.background(NuvioTheme.colors.Background, CircleShape).padding(2.dp)
    Row(Modifier.clearAndSetSemantics { contentDescription = names.joinToString() }, Arrangement.spacedBy(-NuvioTheme.spacing.sm)) {
        people.forEach { Box(ring) { Face(it.name, it, 28.dp) } }
        guests.forEach { guest ->
            Box {
                Box(ring) { Face(guest.name, null, 28.dp) }
                Box(Modifier.align(Alignment.BottomStart).size(16.dp).background(NuvioTheme.colors.Background, CircleShape), Alignment.Center) {
                    Icon(Icons.Default.Smartphone, null, Modifier.size(11.dp), tint = NuvioTheme.colors.TextPrimary)
                }
            }
        }
        if (more > 0) Box(ring.size(28.dp).background(NuvioTheme.colors.BackgroundCard, CircleShape), Alignment.Center) {
            Text("+$more", style = MaterialTheme.typography.labelSmall, color = NuvioTheme.colors.TextPrimary, maxLines = 1)
        }
    }
}

/** What to say under the title: that everyone watches, or who doesn't yet. */
@Composable
private fun OnTvWatchParty.status(): String {
    if (!connected) return stringResource(R.string.party_reconnecting)
    if (!watching) return stringResource(R.string.party_chat_choose_source)
    if (people.size < 2) return stringResource(R.string.party_seats, people.size, mostPeople)
    val (person, does) = people.firstNotNullOfOrNull { person ->
        when (person.status) {
            null -> R.string.party_status_offline
            PartyMemberStatus.Buffering.name -> R.string.party_status_buffering
            PartyMemberStatus.Loading.name -> R.string.party_status_loading
            PartyMemberStatus.Browsing.name -> R.string.party_status_choosing
            else -> null
        }?.let { person to it }
    } ?: return stringResource(R.string.party_chat_all_watching)
    return stringResource(R.string.party_chat_person_status, person.name, stringResource(does))
}

@Composable
private fun ColumnScope.Messages(party: OnTvWatchParty, send: (PhoneSays) -> Unit, onInvite: () -> Unit) {
    val messages = party.messages
    val newestFirst = remember(messages) { messages.asReversed() }
    val list = rememberLazyListState()
    // Follows the newest one, unless someone scrolled back to read; a message of your own always shows.
    LaunchedEffect(messages.lastOrNull()?.key) { if (list.firstVisibleItemIndex <= 1 || messages.lastOrNull()?.mine == true) list.animateScrollToItem(0) }
    if (messages.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth().padding(NuvioTheme.spacing.lg), Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)) {
            PartyNote(stringResource(R.string.party_chat_empty), TextAlign.Center)
            if (party.people.size < 2 && party.guests.isEmpty()) NuvioActionButton(stringResource(R.string.party_open_seat), onInvite, icon = Icons.Default.PersonAdd, compact = true, lift = false)
        }
    }
    else LazyColumn(
        Modifier.weight(1f).fillMaxWidth(), list, reverseLayout = true, contentPadding = PaddingValues(horizontal = NuvioTheme.spacing.lg, vertical = NuvioTheme.spacing.md)
    ) {
        itemsIndexed(newestFirst, key = { _, it -> it.key }) { at, message ->
            val before = newestFirst.getOrNull(at + 1)
            Message(message, party.people.firstOrNull { it.id == message.from }, named = before == null || before.mine || before.name != message.name || before.from != message.from, send)
        }
    }
    if (party.waiting > 0) Text(
        stringResource(R.string.party_chat_waiting, party.waiting), Modifier.fillMaxWidth().padding(horizontal = NuvioTheme.spacing.lg, vertical = NuvioTheme.spacing.xs),
        style = MaterialTheme.typography.bodySmall, color = NuvioTheme.colors.TextSecondary, textAlign = TextAlign.Center
    )
}

@Composable
private fun Message(message: OnTvPartyMessage, person: OnTvPartyPerson?, named: Boolean, send: (PhoneSays) -> Unit) {
    val colors = NuvioTheme.colors
    val round = NuvioTheme.radii.xl
    if (message.mine) Column(Modifier.fillMaxWidth().padding(top = NuvioTheme.spacing.sm), horizontalAlignment = Alignment.End) {
        Bubble(message, colors.TextPrimary, colors.Background, RoundedCornerShape(round, round, NuvioTheme.radii.xs, round), if (message.failed) ({ send(PhoneSays.Say(message.key, again = true)) }) else null)
        if (message.failed) Text(stringResource(R.string.party_chat_again), Modifier.padding(top = NuvioTheme.spacing.xs), style = MaterialTheme.typography.bodySmall, color = colors.Error)
    } else Row(Modifier.fillMaxWidth().padding(top = NuvioTheme.spacing.sm), Arrangement.spacedBy(NuvioTheme.spacing.sm), Alignment.Bottom) {
        Face(message.name, person.takeUnless { message.guest }, 30.dp)
        Column(Modifier.weight(1f)) {
            if (named) Text(
                partyName(message.name, person?.name.takeIf { message.guest }), Modifier.padding(start = NuvioTheme.spacing.xs, bottom = NuvioTheme.spacing.xs),
                style = MaterialTheme.typography.bodySmall, color = colors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Bubble(message, colors.TextPrimary.copy(alpha = 0.12f), colors.TextPrimary, RoundedCornerShape(round, round, round, NuvioTheme.radii.xs), null)
        }
    }
}

@Composable
private fun Bubble(message: OnTvPartyMessage, fill: androidx.compose.ui.graphics.Color, words: androidx.compose.ui.graphics.Color, shape: RoundedCornerShape, onClick: (() -> Unit)?) = if (message.reaction) Text(message.words, Modifier.widthIn(max = 300.dp).padding(horizontal = NuvioTheme.spacing.xs), style = MaterialTheme.typography.headlineSmall) else Text(
    message.words,
    Modifier.widthIn(max = 300.dp).alpha(if (message.sent) 1f else 0.6f).clip(shape).background(fill).then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).wrapContentHeight())
        .padding(horizontal = NuvioTheme.spacing.md, vertical = NuvioTheme.spacing.sm),
    style = MaterialTheme.typography.bodyLarge, color = words
)

/** [person] is null for a guest: they have only their [name]. */
@Composable
private fun Face(name: String, person: OnTvPartyPerson?, size: androidx.compose.ui.unit.Dp) = PartyAvatar(name, person?.picture, person?.color ?: partyColorOf(name), size = size)

@Composable
private fun Reactions(send: (PhoneSays) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth().padding(start = NuvioTheme.spacing.xs, end = NuvioTheme.spacing.lg)) {
    val brb = stringResource(R.string.party_chat_brb)
    val style = MaterialTheme.typography.titleSmall
    val measurer = rememberTextMeasurer()
    val wide = with(LocalDensity.current) { measurer.measure(brb, style, maxLines = 1).size.width.toDp() }
    // The cup alone where its word, longer in some languages, would squeeze the reactions together.
    val named = maxWidth - wide - 18.dp - NuvioTheme.spacing.md * 2 - NuvioTheme.spacing.sm - NuvioTheme.spacing.xs >= 42.dp * PartyChat.REACTIONS.size
    ReactionsRow(brb.takeIf { named }, brb, send)
}

@Composable
private fun ReactionsRow(label: String?, brb: String, send: (PhoneSays) -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    val haptics = LocalHapticFeedback.current
    PartyChat.REACTIONS.forEach { emoji ->
        Box(
            Modifier.weight(1f).height(48.dp).clip(CircleShape).clickable(role = Role.Button) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); send(PhoneSays.React(emoji)) }, Alignment.Center
        ) { Text(emoji, style = MaterialTheme.typography.headlineSmall, maxLines = 1, softWrap = false) }
    }
    val ask = stringResource(R.string.party_chat_brb_message)
    Box(Modifier.padding(start = NuvioTheme.spacing.sm).height(48.dp).clip(CircleShape).clickable(onClickLabel = ask, role = Role.Button) { send(PhoneSays.Say(ask)) }, Alignment.Center) {
        Row(
            Modifier.background(NuvioTheme.colors.TextPrimary.copy(alpha = 0.12f), CircleShape).padding(horizontal = NuvioTheme.spacing.md, vertical = NuvioTheme.spacing.sm),
            Arrangement.spacedBy(NuvioTheme.spacing.xs), Alignment.CenterVertically
        ) {
            Icon(Icons.Default.LocalCafe, brb.takeIf { label == null }, Modifier.size(18.dp), tint = NuvioTheme.colors.TextPrimary)
            if (label != null) Text(label, style = MaterialTheme.typography.titleSmall, color = NuvioTheme.colors.TextPrimary, maxLines = 1)
        }
    }
}

@Composable
private fun MessageField(send: (PhoneSays) -> Unit) {
    var words by rememberSaveable { mutableStateOf("") }
    val hint = stringResource(R.string.party_chat_message)
    val go = { if (words.isNotBlank()) { send(PhoneSays.Say(words.trim())); words = "" } }
    Row(Modifier.fillMaxWidth().padding(horizontal = NuvioTheme.spacing.lg, vertical = NuvioTheme.spacing.sm), Arrangement.spacedBy(NuvioTheme.spacing.sm), Alignment.Bottom) {
        BasicTextField(
            words, { words = it.take(PartyChat.MAX_LENGTH) }, maxLines = 4,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = NuvioTheme.colors.TextPrimary), cursorBrush = SolidColor(NuvioTheme.colors.Secondary),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { go() }),
            modifier = Modifier.weight(1f).textBoxKeys(), decorationBox = { text -> TvTextBox(words.isEmpty(), hint, text) }
        )
        TapButton(Icons.Default.ArrowUpward, stringResource(R.string.party_chat_send), 48.dp, filled = true, onClick = go)
    }
}

/** Two ways in: friends with Nuvio watch along from anywhere, guests on this Wi-Fi chat from a web page. */
@Composable
private fun ColumnScope.InvitePage(party: OnTvWatchParty, onClose: () -> Unit) = PartyInvitePage(onClose) { size ->
    val context = LocalContext.current
    val title = stringResource(R.string.party_title)
    val invitation = partyInvitation(party.code, party.link)
    Text(formatPartyCode(party.code), style = MaterialTheme.typography.displaySmall, color = NuvioTheme.colors.TextPrimary, maxLines = 1)
    TvTitle(stringResource(R.string.party_code_label), stringResource(R.string.party_invite_friends_help), Modifier.padding(horizontal = NuvioTheme.spacing.xl), centered = true, underLines = 4)
    NuvioActionButton(stringResource(R.string.nutube_share), { context.shareLink(invitation, title) }, icon = Icons.Outlined.Share, compact = true, lift = false)
    val url = party.guestLink ?: return@PartyInvitePage
    Spacer(Modifier.fillMaxWidth().padding(vertical = NuvioTheme.spacing.sm).height(1.dp).background(NuvioTheme.colors.Border))
    val scan = stringResource(R.string.party_chat_scan)
    GuestCode(url, scan, scan, stringResource(R.string.party_chat_scan_help), stringResource(R.string.party_share_text), title, size)
}

/** The three dots: how the TV shows the messages, who controls playback, and leaving. */
@Composable
private fun PartyOptions(party: OnTvWatchParty, send: (PhoneSays) -> Unit, onDismiss: () -> Unit) = MobileSheet(onDismiss) { close ->
    val title = stringResource(R.string.party_title)
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { keyboard?.hide() }
    fun show(look: PartyLook) = send(PhoneSays.ShowParty(look))
    fun change(what: WatchPartyChange) = send(PhoneSays.WatchParty(what))
    val look = party.look
    Text(title, Modifier.fillMaxWidth().padding(bottom = NuvioTheme.spacing.sm).spokenHeading(), style = MaterialTheme.typography.titleLarge, color = NuvioTheme.colors.TextPrimary, textAlign = TextAlign.Center)
    PartyOption(Icons.Default.Tv, stringResource(R.string.party_chat_on_tv), value = stringResource(look.shown.label)) { show(look.copy(shown = look.shown.next())) }
    PartyOnScreenChoices(look.onScreen) {
        Column {
            PartyOption(Icons.Default.ChatBubble, stringResource(R.string.party_chat_corner), value = stringResource(look.corner.label)) { show(look.copy(corner = look.corner.next())) }
            PartyOption(Icons.Default.FormatSize, stringResource(R.string.party_chat_text_size), value = stringResource(look.size.label)) { show(look.copy(size = look.size.next())) }
            ChatOpacity(look.background) { show(look.copy(background = it)) }
        }
    }
    PartyOption(Icons.Default.Movie, stringResource(R.string.party_chat_no_spoilers), stringResource(R.string.party_chat_no_spoilers_help), on = look.noSpoilers) { show(look.copy(noSpoilers = !look.noSpoilers)) }
    if (party.host) PartyOption(Icons.Default.Pause, stringResource(R.string.party_host_only_title), on = party.hostOnly) { change(if (party.hostOnly) WatchPartyChange.EVERYONE else WatchPartyChange.ONLY_HOST) }
    val others = party.people.size > 1
    PartyOption(Icons.Default.Close, stringResource(R.string.party_leave), if (others) stringResource(R.string.party_leave_help) else "") { close { change(WatchPartyChange.LEAVE) } }
    if (party.host && others) PartyOption(Icons.Default.StopCircle, stringResource(R.string.party_end), stringResource(R.string.party_end_message)) { close { change(WatchPartyChange.END) } }
}

/** A row of the three dots' menu, with a [value] or a switch ([on]) at its end. */
@Composable
internal fun PartyOption(icon: ImageVector, label: String, help: String = "", value: String? = null, on: Boolean? = null, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = if (on == null) Role.Button else null, onClick = onClick).then(if (on == null) Modifier else Modifier.spokenSwitch(on)).heightIn(min = 56.dp)
        .padding(horizontal = NuvioTheme.spacing.xl, vertical = NuvioTheme.spacing.sm),
    Arrangement.spacedBy(NuvioTheme.spacing.lg), Alignment.CenterVertically
) {
    Icon(icon, null, Modifier.size(24.dp), tint = NuvioTheme.colors.TextSecondary)
    TvTitle(label, help, Modifier.weight(1f), underLines = 2)
    if (value != null) Text(value, style = MaterialTheme.typography.bodyMedium, color = NuvioTheme.colors.TextSecondary, maxLines = 1)
    if (on != null) NuvioSwitch(on)
}

/** Slides how solid the dark behind the messages is; the TV follows while the finger moves. */
@Composable
private fun ChatOpacity(onTv: Int, show: (Int) -> Unit) {
    val label = stringResource(R.string.party_chat_opacity)
    /** Under the finger, and after it lifts until the TV says the same. */
    var held by remember { mutableStateOf<Int?>(null) }
    var moving by remember { mutableStateOf(false) }
    LaunchedEffect(onTv, held, moving) {
        if (moving || held == null) return@LaunchedEffect
        if (held != onTv) delay(TV_SETTLES_MS)
        held = null
    }
    val shown = held ?: onTv
    val go by rememberUpdatedState { percent: Float ->
        val next = (percent / PartyLook.BACKGROUND_STEP).roundToInt().times(PartyLook.BACKGROUND_STEP).coerceIn(0, 100)
        if (next != shown) { held = next; show(next) }
    }
    val value = stringResource(R.string.party_chat_percent, shown)
    val touch = Modifier.spokenSlider(shown.toFloat(), 0f..100f, PartyLook.BACKGROUND_STEP.toFloat(), value) { go(it) }.semantics { contentDescription = label }
        .pointerInput(Unit) { detectTapGestures { go(100f * it.x / size.width) } }
        .pointerInput(Unit) {
            detectHorizontalDragGestures(onDragStart = { moving = true }, onDragEnd = { moving = false }, onDragCancel = { moving = false }) { change, _ ->
                change.consume()
                go(100f * change.position.x / size.width)
            }
        }
    Row(Modifier.fillMaxWidth().padding(horizontal = NuvioTheme.spacing.xl, vertical = NuvioTheme.spacing.sm), Arrangement.spacedBy(NuvioTheme.spacing.lg), Alignment.CenterVertically) {
        Icon(Icons.Default.Opacity, null, Modifier.size(24.dp), tint = NuvioTheme.colors.TextSecondary)
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, Arrangement.spacedBy(NuvioTheme.spacing.lg)) { // Spoken by the slider
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = NuvioTheme.colors.TextPrimary)
                Text(value, style = MaterialTheme.typography.bodyMedium, color = NuvioTheme.colors.TextSecondary, maxLines = 1)
            }
            TvSlideLine(shown / 100f, touch)
        }
    }
}

@Composable
internal fun PartyNote(text: String, align: TextAlign? = null) = Text(text, style = MaterialTheme.typography.bodyMedium, color = NuvioTheme.colors.TextSecondary, textAlign = align)

private const val MOST_FACES = 4
private const val MOST_GUEST_FACES = 2
