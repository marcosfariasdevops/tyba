package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.Extras
import coil3.ImageLoader
import coil3.getExtra
import coil3.intercept.Interceptor
import coil3.request.ImageRequest
import coil3.request.ImageResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

private val PreloadedImage: Extras.Key<Boolean> = Extras.Key(default = false)

/** Loads [request], a [ContentImage] that is not drawn yet, into the caches; it lets the pages being drawn go first ([DrawnPagesFirst]). */
fun ImageLoader.preload(request: ImageRequest) {
    enqueue(request.newBuilder().apply { extras[PreloadedImage] = true }.build())
}

/**
 * Leaves most of a slow line to the comic page the reader waits for: while one that is drawn loads, one [preload] runs at a time.
 * Other images neither wait nor make a preload wait.
 */
// why: one and not none, so a drawn page that never comes holds back no preload for good, and a line slower than the reader is never idle between two pages
class DrawnPagesFirst : Interceptor {
    private data class Loading(val drawn: Int = 0, val preloads: Int = 0)

    private val loading = MutableStateFlow(Loading())

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        if (!chain.request.getExtra(ContentImage)) return chain.proceed()
        val preload = chain.request.getExtra(PreloadedImage)
        if (preload) startPreload() else loading.update { it.copy(drawn = it.drawn + 1) }
        try {
            return chain.proceed()
        } finally {
            loading.update { if (preload) it.copy(preloads = it.preloads - 1) else it.copy(drawn = it.drawn - 1) }
        }
    }

    private suspend fun startPreload() {
        do {
            val now = loading.first { it.drawn == 0 || it.preloads == 0 }
        } while (!loading.compareAndSet(now, now.copy(preloads = now.preloads + 1)))
    }
}
