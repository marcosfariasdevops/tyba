package io.gitlab.marcosfariasdev.tyba.sharedui.player

import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertTrue

class AutoloadUseCaseTest {
    @Test fun upNextIsEmptyWithoutRelatedItems() = runTest {
        val graph = testGraph()
        assertTrue(AutoloadUseCase(graph.channels).upNext(null, "s").first().items.isEmpty())
    }
}
