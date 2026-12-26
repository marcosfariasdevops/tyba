package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.Bitmap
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet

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
 * Decodes a long strip once for several of its slices ([StripSlice]). A slice's request that finds nothing in [memory] decodes the strip and also
 * cuts the slices other requests wait for and the next ones, as many as [memory] holds. One decode of a strip runs at a time, and the decoded strip
 * itself is never kept. After a failed decode, those that waited for it each try by themselves.
 */
class OneStripDecode(private val memory: () -> MemoryCache?) : Interceptor {
    private class Decode {
        val wanted = MutableStateFlow(emptySet<Int>())
        val failed = CompletableDeferred<Boolean>()
    }

    private val decodes = MutableStateFlow(emptyMap<MemoryCache.Key, Decode>())

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val slice = chain.request.transformations.singleOrNull() as? StripSlice ?: return chain.proceed()
        val cache = memory()?.takeIf { chain.request.memoryCachePolicy == CachePolicy.ENABLED } ?: return chain.proceed()
        val strip = chain.key(slice.sibling(0))
        while (true) {
            chain.cached(cache, slice)?.let { return it }
            val mine = Decode()
            val running = decodes.updateAndGet { if (strip in it) it else it + (strip to mine) }.getValue(strip)
            if (running === mine) return chain.decodeForAll(cache, slice, strip, mine)
            running.wanted.update { it + slice.index }
            // why: a host that does not answer would otherwise make the slices time out one after the other
            if (running.failed.await()) return chain.decode(cache, slice) { emptyList() }
        }
    }

    private suspend fun Interceptor.Chain.decodeForAll(cache: MemoryCache, slice: StripSlice, strip: MemoryCache.Key, decode: Decode): ImageResult {
        var failed = false
        try {
            // why: the decode before this one may have ended between the look in the cache and this turn
            val result = cached(cache, slice) ?: decode(cache, slice) { slicesToCut(cache, slice, decode.wanted.value) }
            failed = result !is SuccessResult
            return result
        } finally {
            decodes.update { it - strip }
            decode.failed.complete(failed)
        }
    }

    private suspend fun Interceptor.Chain.decode(cache: MemoryCache, slice: StripSlice, others: () -> List<Int>): ImageResult {
        val keeping = KeepingSlices(slice, others) { index, bitmap -> cache[key(slice.sibling(index))] = MemoryCache.Value(bitmap.asImage()) }
        return withRequest(request.newBuilder().memoryCachePolicy(CachePolicy.DISABLED).transformations(keeping).build()).proceed()
    }

    private fun Interceptor.Chain.slicesToCut(cache: MemoryCache, slice: StripSlice, wanted: Set<Int>): List<Int> {
        val kept = cache.keys
        val missing = { index: Int -> key(slice.sibling(index)) !in kept }
        val next = slice.index + 1
        val near = if (next < slice.count && missing(next)) next until slice.count else (0 until slice.index).reversed()
        val room = (cache.maxSize / slice.maxBytes).toInt() - 1
        return (wanted + near.take(NEAR_SLICES) - slice.index).filter(missing).take(room.coerceAtLeast(0))
    }

    private fun Interceptor.Chain.cached(cache: MemoryCache, slice: StripSlice): SuccessResult? {
        val key = key(slice)
        return cache[key]?.let { SuccessResult(it.image, request, DataSource.MEMORY_CACHE, key) }
    }

    // why: Coil makes its own key only after the interceptors, so a slice is kept under one made here from the same parts
    private fun Interceptor.Chain.key(slice: StripSlice): MemoryCache.Key {
        val cut: ImageRequest = request.newBuilder().transformations(slice).build()
        return MemoryCache.Key(request.memoryCacheKey ?: request.data.toString(), cut.memoryCacheKeyExtras + ("strip-size" to size.toString()))
    }
}

/** [slice], which also hands it and the [others] to [keep]. */
private class KeepingSlices(private val slice: StripSlice, private val others: () -> List<Int>, private val keep: (Int, Bitmap) -> Unit) : Transformation() {
    override val cacheKey: String = slice.cacheKey

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val cut = slice.cutter(input)
        return cut(slice.index).also { mine ->
            keep(slice.index, mine)
            others().forEach { keep(it, cut(it)) }
        }
    }
}

// why: the reader preloads three slices past the one on screen, so one decode serves the first screen and its preloads
private const val NEAR_SLICES = 3
