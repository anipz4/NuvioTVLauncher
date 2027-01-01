package com.nuvio.tv.livetv.mui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvio.tv.R
import com.nuvio.tv.livetv.sports.PreGameTeam
import com.nuvio.tv.livetv.sports.Side
import com.nuvio.tv.livetv.sports.Standings
import com.nuvio.tv.mobile.rememberIsMobileView
import com.nuvio.tv.ui.theme.NuvioTheme
import java.util.Locale

/** One side of the pre-kick-off band on a game's page: its crest, and beside it (under it on an upright phone) what is known of the team. */
@Composable
internal fun PreTeam(side: Side, t: PreGameTeam?, modifier: Modifier, end: Boolean = false) {
    if (rememberIsMobileView()) return Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MuiTeamLogo(side.team, 64.dp)
        PreTeamStats(t, Alignment.CenterHorizontally)
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (end) Arrangement.End else Arrangement.Start) {
        if (!end) { MuiTeamLogo(side.team, 72.dp); Spacer(Modifier.width(14.dp)) }
        PreTeamStats(t, Alignment.Start)
        if (end) { Spacer(Modifier.width(14.dp)); MuiTeamLogo(side.team, 72.dp) }
    }
}

/** TABLE and WIN side by side and FORM (last five) under them. */
@Composable
private fun PreTeamStats(t: PreGameTeam?, across: Alignment.Horizontal) {
    val ctx = LocalContext.current
    val ordinal = remember(ctx) { Standings.ordinalFormat(ctx) }
    if (t != null && !t.isEmpty) Column(horizontalAlignment = across, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            t.place?.let { Column { PreLabel(stringResource(R.string.iptv_sports_table_fallback)); MuiText(Standings.ordinal(it, ordinal), size = 17, weight = FontWeight.Black) } }
            t.win?.let { Column { PreLabel(stringResource(R.string.iptv_sports_win_label)); MuiText("${Math.round(it)}%", size = 17, weight = FontWeight.Black) } }
        }
        t.form?.takeIf { it.isNotEmpty() }?.let { f ->
            Column(horizontalAlignment = across) {
                PreLabel(stringResource(R.string.iptv_sports_stat_form))
                Spacer(Modifier.height(3.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    f.forEach { r ->
                        Box(Modifier.size(12.dp).clip(RoundedCornerShape(NuvioTheme.radii.xs)).background(
                            when (r) { 'W' -> NuvioTheme.colors.status.success; 'L' -> NuvioTheme.colors.status.error; else -> NuvioTheme.colors.status.unwatched }
                        ))
                    }
                }
            }
        }
    }
}

@Composable
private fun PreLabel(text: String) = MuiText(text.uppercase(Locale.getDefault()), size = 10, weight = FontWeight.Bold, color = NuvioTheme.colors.text.onOverlay.copy(alpha = 0.6f))
