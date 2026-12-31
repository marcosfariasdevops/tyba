package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.Bitmap
import coil3.Image
import coil3.asImage
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.memory.MemoryCache
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.SuccessResult
import coil3.request.transformations
import coil3.size.Size
import coil3.transform.Transformation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingUnlessCancelled
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Cuts slice [index] of [count] out of a strip that is decoded whole; [OneStripDecode] lets the slices of one strip share that decode. */
abstract class StripSlice : Transformation() {
    abstract val index: Int
    abstract val count: Int

    /** The most memory one slice of this strip takes. */
    abstract val maxBytes: Long

    /** The same cut for slice [index]. */
    abstract fun sibling(index: Int): StripSlice

    /** Cuts any slice, by its index, out of the decoded [strip]; the slices are copies, so the strip can be freed. */
    abstract fun cutter(strip: Bitmap): (Int) -> Bitmap

    final override suspend fun transform(input: Bitmap, size: Size): Bitmap = cutter(input)(index)
}

/**
 * Decodes a long strip once for several of its slices ([StripSlice]). A slice's request that finds nothing in [memory] starts a decode of the strip,
 * which also cuts the slices other requests wait for by then, and the next ones for [memory], as many as it holds. The decoded strip itself is
 * never kept. The decode runs in [scope] and goes on while any request waits for it, so a slice that scrolls away takes nothing from the others.
 * The slices of a strip start no second decode beside it, except after a failure, when each that waited tries by itself.
 */
class OneStripDecode(private val scope: CoroutineScope, private val memory: () -> MemoryCache?) : Interceptor {
    private class Decode {
        /** How many requests wait for each slice, in the order they came. */
        val waiting = LinkedHashMap<Int, Int>()

        /** The slices cut for the requests that waited. */
        val cut = mutableMapOf<Int, Bitmap>()
        lateinit var work: Deferred<Result<ImageResult>>
    }

    private val mutex = Mutex()
    private val decodes = mutableMapOf<MemoryCache.Key, Decode>()

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val slice = chain.request.transformations.singleOrNull() as? StripSlice ?: return chain.proceed()
        // why: in a cache too small for one slice nothing cut for later stays, so slices taking turns only waited longer than with a decode each
        val cache = memory()?.takeIf { chain.request.memoryCachePolicy == CachePolicy.ENABLED && it.maxSize >= slice.maxBytes } ?: return chain.proceed()
        val strip = chain.key(slice.sibling(0))
        var result: ImageResult? = null
        while (result == null) {
            result = cache[chain.key(slice)]?.let { chain.success(slice, it.image, DataSource.MEMORY_CACHE) } ?: chain.share(cache, slice, strip)
        }
        return result
    }

    /** What the decode of [strip] that runs, or one started here, gives [slice]; null when that slice was not cut or the decode was given up. */
    private suspend fun Interceptor.Chain.share(cache: MemoryCache, slice: StripSlice, strip: MemoryCache.Key): ImageResult? {
        var mine = false
        val decode = mutex.withLock {
            val shared = decodes.getOrPut(strip) { start(cache, slice).also { mine = true } }
            shared.also { it.waiting[slice.index] = (it.waiting[slice.index] ?: 0) + 1 }
        }
        try {
            decode.work.join()
        } finally {
            leave(strip, decode, slice.index)
        }
        return when {
            // why: another's was given up when its last request left, just before this one came; one's own only when the scope has ended
            decode.work.isCancelled -> if (mine) alone(cache, slice) else null

            mine -> decode.work.await().getOrThrow()

            else -> when (val end = decode.work.await().getOrNull()) {
                is SuccessResult -> decode.cut[slice.index]?.let { success(slice, it.asImage(), end.dataSource) }

                // why: a host that does not answer would otherwise make the slices time out one after the other
                else -> alone(cache, slice)
            }
        }
    }

    private suspend fun Interceptor.Chain.alone(cache: MemoryCache, slice: StripSlice): ImageResult {
        val result = withRequest(request.newBuilder().memoryCachePolicy(CachePolicy.DISABLED).build()).proceed()
        if (result is SuccessResult) cache[key(slice)] = MemoryCache.Value(result.image)
        return result
    }

    private suspend fun Interceptor.Chain.start(cache: MemoryCache, slice: StripSlice): Decode {
        val decode = Decode()
        val cutting = CutForAll(slice) { cut -> cutOthers(cache, slice, decode, cut) }
        val chain = withRequest(request.newBuilder().memoryCachePolicy(CachePolicy.DISABLED).transformations(cutting).build())
        // why: a timeout is a CancellationException too, and as a result it stays apart from a decode that was given up
        decode.work = scope.async(currentCoroutineContext().minusKey(Job)) { runCatchingUnlessCancelled { chain.proceed() } }
        return decode
    }

    private suspend fun leave(strip: MemoryCache.Key, decode: Decode, index: Int) = withContext(NonCancellable) {
        mutex.withLock {
            val left = decode.waiting.getValue(index) - 1
            if (left == 0) decode.waiting -= index else decode.waiting[index] = left
            if (decode.waiting.isEmpty()) decode.work.cancel()
        }
        // why: a decode that runs cannot be stopped halfway, and the next slice must not start a second one beside it
        if (decode.work.isCancelled) decode.work.join()
        mutex.withLock { if (decode.work.isCompleted && decodes[strip] === decode) decodes -= strip }
    }

    /** Cuts the slices requests wait for, and the next ones; as many of them as [cache] holds are kept there. */
    private suspend fun Interceptor.Chain.cutOthers(cache: MemoryCache, slice: StripSlice, decode: Decode, cut: (Int) -> Bitmap) {
        val waiting = mutex.withLock { decode.waiting.keys.toList() }
        val from = slice.index.takeIf { it in waiting } ?: waiting.lastOrNull() ?: return
        val kept = cache.keys
        val missing = { index: Int -> key(slice.sibling(index)) !in kept }
        val near = if (from + 1 < slice.count && missing(from + 1)) from + 1 until slice.count else (0 until from).reversed()
        var room = cache.maxSize / slice.maxBytes
        for (index in (waiting + near.take(NEAR_SLICES)).distinct()) {
            val keep = room > 0 && missing(index)
            if (index !in waiting && !keep) continue
            val piece = cut(index)
            if (index in waiting) decode.cut[index] = piece
            if (keep) {
                cache[key(slice.sibling(index))] = MemoryCache.Value(piece.asImage())
                room--
            }
        }
    }

    private fun Interceptor.Chain.success(slice: StripSlice, image: Image, from: DataSource) = SuccessResult(image, request, from, key(slice))

    // why: Coil makes its own key only after the interceptors, so a slice is kept under one made here from the same parts
    private fun Interceptor.Chain.key(slice: StripSlice): MemoryCache.Key {
        val cut: ImageRequest = request.newBuilder().transformations(slice).build()
        return MemoryCache.Key(request.memoryCacheKey ?: request.data.toString(), cut.memoryCacheKeyExtras + ("strip-size" to size.toString()))
    }
}

/** [slice], which then lets [others] cut more out of the same strip. */
private class CutForAll(private val slice: StripSlice, private val others: suspend ((Int) -> Bitmap) -> Unit) : Transformation() {
    override val cacheKey: String = slice.cacheKey

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val cut = slice.cutter(input)
        val mine = cut(slice.index)
        // why: with no memory left for the others, this slice is still good, and theirs come with a decode of their own
        runCatchingContained { others { if (it == slice.index) mine else cut(it) } }
        return mine
    }
}

// why: the reader preloads three slices past the one on screen, so one decode serves the first screen and its preloads
private const val NEAR_SLICES = 3
