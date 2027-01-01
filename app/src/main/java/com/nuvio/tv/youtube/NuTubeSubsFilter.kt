package com.nuvio.tv.youtube

/*
 * Subscriptions on an upright phone: a tap on a channel at the top leaves only that channel's videos on the page, and
 * a second tap opens the channel. All, or Back, has every channel again. (The TV's list does this as the highlight
 * moves: NuTubeSubscriptions.kt.)
 */

/** The page's channels: those YouTube lists first, then the rest. */
internal fun YtSubsPage.allChannels(): List<YtItem> = (topChannels + channels).distinctBy { it.uniqueKey() }

/** The channel called [name] while the page is Subscriptions and still has it. */
internal fun YtUiState.subsPicked(name: String?): YtItem? = if (name == null) null else subs?.allChannels()?.firstOrNull { it.title == name }

/** The first tap shows only [channel]'s videos, the next opens its page. */
internal fun YouTubeViewModel.tapSubsChannel(channel: YtItem) {
    if (subsChannel.value == channel.title) openSubscribedChannel(channel) else subsChannel.value = channel.title
}

/** The picked channel's videos asked for again, with the page (NuTubePullRefresh.kt); the old ones stay if none come. */
internal suspend fun YouTubeViewModel.refreshSubsChannel(page: YtUiState) {
    previews.clear()
    val channel = page.subsPicked(subsChannel.value) ?: return
    val fresh = channelVideos(channel)
    if (fresh.failed) return
    previews[channel.title] = fresh
    if (_preview.value.title == channel.title) _preview.value = fresh
}
