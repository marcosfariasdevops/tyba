package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Arrival
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivalHold
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Accessibility
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class ArrivalStatusTest : UiTest() {
    private fun shows(arrival: Arrival, started: Boolean, vararg texts: String) = runComposeUiTest {
        setContent { TestHost(testGraph(), Accessibility(reduceMotion = true)) { ArrivalStatus(arrival, started) } }
        texts.forEach { onNodeWithText(it).assertExists() }
    }

    @Test fun withNobodyItLooksForPeople() = shows(Arrival(), false, "Looking for people who share this")

    @Test fun peopleAndTheirSpeedShow() = shows(Arrival(people = 24, speed = 3_100_000), false, "Starting", "24 people · 3.1 MB/s")

    @Test fun oneSlowPersonShows() = shows(Arrival(people = 1, speed = 40_000), true, "Waiting for more of the file", "1 person · 40 KB/s")

    @Test fun aFileThatNoPeopleSendShowsItsSpeedAlone() = shows(Arrival(people = null, speed = 3_100_000), false, "Starting", "3.1 MB/s")

    @Test fun aNetworkThatHoldsItUpComesFirst() = shows(Arrival(people = 3, hold = ArrivalHold.WIFI), true, "Waiting for Wi-Fi")
}
