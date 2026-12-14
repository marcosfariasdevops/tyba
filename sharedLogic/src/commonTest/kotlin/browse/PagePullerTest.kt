package io.gitlab.marcosfariasdev.tyba.sharedlogic.browse

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PagePuller
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private class PullFx(scope: TestScope, auto: Boolean = true, first: Boolean = false) {
    val autoload = MutableStateFlow(auto)
    var busy = false
    var pulls = 0
    val puller = PagePuller(scope.backgroundScope, autoload, { busy }, first) { pulls++ }
    val end get() = puller.end.value
}

class PagePullerTest {
    @Test fun autoPullsWhenNear() = runTest {
        val f = PullFx(this)
        f.puller.update(hasMore = true, loading = false, loaded = 10)
        assertEquals(ListEnd.AUTO, f.end)
        f.puller.nearEnd()
        assertEquals(1, f.pulls)
    }

    @Test fun autoOffShowsTheButton() = runTest {
        val f = PullFx(this, auto = false)
        runCurrent()
        f.puller.update(true, false, 10)
        assertEquals(ListEnd.BUTTON, f.end)
        f.puller.nearEnd()
        assertEquals(0, f.pulls)
        f.puller.loadMore()
        assertEquals(1, f.pulls)
    }

    @Test fun turningAutoloadOffSwitchesToTheButton() = runTest {
        val f = PullFx(this)
        f.puller.update(true, false, 10)
        runCurrent()
        f.autoload.value = false
        runCurrent()
        assertEquals(ListEnd.BUTTON, f.end)
    }

    @Test fun busyPausesAndTheNextPageResumes() = runTest {
        val f = PullFx(this)
        f.busy = true
        f.puller.update(true, false, 10)
        f.puller.nearEnd()
        assertEquals(0, f.pulls)
        assertEquals(ListEnd.BUSY, f.end)
        f.puller.nearEnd()
        assertEquals(0, f.pulls)
        f.busy = false
        f.puller.update(true, false, 20)
        assertEquals(ListEnd.AUTO, f.end)
        f.puller.nearEnd()
        assertEquals(1, f.pulls)
    }

    @Test fun busyPausesUntilTheButton() = runTest {
        val f = PullFx(this)
        f.busy = true
        f.puller.update(true, false, 10)
        f.puller.nearEnd()
        f.puller.loadMore()
        assertEquals(1, f.pulls)
        f.puller.update(true, true, 10)
        assertEquals(ListEnd.NONE, f.end)
        f.puller.update(true, false, 10)
        assertEquals(ListEnd.AUTO, f.end)
    }

    @Test fun aShortPagePullsAgain() = runTest {
        val f = PullFx(this)
        f.puller.update(true, false, 5)
        f.puller.nearEnd()
        f.puller.update(true, true, 5)
        f.puller.update(true, false, 8)
        f.puller.nearEnd()
        assertEquals(2, f.pulls)
    }

    @Test fun noPullWhileLoadingOrAtTheEnd() = runTest {
        val f = PullFx(this)
        f.puller.update(true, true, 5)
        f.puller.nearEnd()
        f.puller.update(false, false, 5)
        f.puller.nearEnd()
        assertEquals(0, f.pulls)
        assertEquals(ListEnd.NONE, f.end)
    }

    @Test fun moreFollowsHasMoreAndStaysTrueWhileLoading() = runTest {
        val f = PullFx(this)
        assertEquals(false, f.puller.more.value)
        f.puller.update(true, false, 10)
        assertEquals(true, f.puller.more.value)
        f.puller.update(true, true, 10)
        assertEquals(ListEnd.NONE, f.end)
        assertEquals(true, f.puller.more.value)
        f.puller.update(false, false, 20)
        assertEquals(false, f.puller.more.value)
    }

    @Test fun aBusySourceDoesNotStopTheFirstPage() = runTest {
        val f = PullFx(this, first = true)
        runCurrent()
        f.busy = true
        f.puller.update(true, false, 0)
        assertEquals(ListEnd.AUTO, f.end)
        f.puller.nearEnd()
        assertEquals(1, f.pulls)
        f.puller.update(true, false, 20)
        f.puller.nearEnd()
        assertEquals(ListEnd.BUSY, f.end)
    }

    @Test fun withAutoloadOffTheFirstPageWaitsForTheButtonToo() = runTest {
        val f = PullFx(this, auto = false, first = true)
        runCurrent()
        f.puller.update(true, false, 0)
        assertEquals(ListEnd.BUTTON, f.end)
        f.puller.nearEnd()
        assertEquals(0, f.pulls)
    }
}
