package io.gitlab.marcosfariasdev.tyba.sharedui.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue

/** A page the user leaves and comes back to, its saved state kept over the visit as the navigation keeps it. */
// why: Compose's StateRestorationTester is not implemented on Skiko, so the test saves through a registry of its own (NavStateTest)
internal class ReopenedPage {
    private var saved: Map<String, List<Any?>> = emptyMap()
    private lateinit var registry: SaveableStateRegistry
    private var showing by mutableStateOf(true)

    @Composable
    fun Content(page: @Composable () -> Unit) {
        if (!showing) return
        registry = remember { SaveableStateRegistry(saved) { true } }
        CompositionLocalProvider(LocalSaveableStateRegistry provides registry, content = page)
    }

    fun leave() {
        saved = registry.performSave()
        showing = false
    }

    fun reopen() {
        showing = true
    }
}
