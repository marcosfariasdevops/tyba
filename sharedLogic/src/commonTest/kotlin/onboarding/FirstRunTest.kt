package io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OfficialRepoRemovedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.deviceOnly
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Who sees the introduction (docs/ui.md): a new library, and never one an earlier version left. */
class FirstRunTest {
    private suspend fun decided(seed: suspend (TestGraph) -> Unit = {}): FirstRun {
        val lib = testGraph()
        seed(lib)
        lib.prefs.decideFirstRun(lib.db.extensions(), lib.db.subscriptions())
        return lib.prefs.prefValue(FirstRunPref)
    }

    @Test fun anEmptyLibraryIsNew() = runTest { assertEquals(FirstRun.DUE, decided()) }

    @Test fun theOfficialRepoSaysAnEarlierStartRan() = runTest { assertEquals(FirstRun.SEEN, decided { it.extensions.seedOfficialRepo() }) }

    @Test fun soDoesHavingRemovedIt() = runTest { assertEquals(FirstRun.SEEN, decided { it.prefs.set(OfficialRepoRemovedPref, true) }) }

    @Test fun aFollowFromBeforeTheRepoWasAddedCounts() = runTest {
        assertEquals(FirstRun.SEEN, decided { it.db.subscriptions().insertIgnore(listOf(Subscription("yt", "a", "A"))) })
    }

    @Test fun aSettingAloneDoesNot() = runTest {
        // why: the platform and the person may store one before the first start-up decides, such as the tray's or the app's language
        assertEquals(FirstRun.DUE, decided { it.db.settings().put(Setting("device.language", "pt-BR")) })
    }

    @Test fun whatWasDecidedStays() = runTest {
        assertEquals(FirstRun.SEEN, decided { it.prefs.set(FirstRunPref, FirstRun.SEEN) })
        assertEquals(
            FirstRun.DUE,
            decided {
                it.prefs.decideFirstRun(it.db.extensions(), it.db.subscriptions())
                it.extensions.seedOfficialRepo()
            },
        )
    }

    @Test fun itStaysOnThisDevice() = assertTrue(FirstRunPref.deviceOnly)
}
