package com.nuvio.tv.youtube

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** Another account was picked, or you signed out: the pages are read again as that one's. */
@Composable
internal fun NuTubeAccountSwitched(account: YouTubeAccountState, viewModel: YouTubeViewModel) {
    var last by remember { mutableStateOf<Int?>(null) }
    val now = account.accounts.firstOrNull { it.selected }?.id
    LaunchedEffect(account.checked, account.signedIn, now) {
        if (!account.checked) return@LaunchedEffect
        val before = last
        if (now != null || !account.signedIn) last = now
        if (before != null && before != now && (now != null || !account.signedIn)) viewModel.accountSwitched()
    }
}

internal fun YouTubeViewModel.accountSwitched() {
    tabCache.clear()
    selectTab(_state.value.tab)
}
