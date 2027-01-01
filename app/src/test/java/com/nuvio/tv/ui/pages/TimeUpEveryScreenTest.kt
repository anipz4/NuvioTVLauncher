package com.nuvio.tv.ui.pages

import androidx.compose.runtime.Composable
import com.nuvio.tv.core.timelimit.TimeState
import com.nuvio.tv.ui.screens.home.HomeProfile
import com.nuvio.tv.ui.screens.profile.TimeUpPage
import com.nuvio.tv.ui.testing.EveryScreen
import com.nuvio.tv.ui.testing.LONG_NAME

/** The page over the app when a child's time is up. */
class TimeUpEveryScreenTest : EveryScreen("time up") {
    @Composable override fun Page() = TimeUpPage(HomeProfile(LONG_NAME, "#8E24AA", null) {}, TimeState.UsedUp(90), "John", {}, {})
}
