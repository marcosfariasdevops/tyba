@file:JvmName("ConcurrentPlatform")

package io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.time.Duration

private class JvmConcurrentMap<K : Any, V : Any>(private val map: ConcurrentHashMap<K, V> = ConcurrentHashMap()) :
    ConcurrentMap<K, V>,
    MutableMap<K, V> by map {
    override fun getOrCreate(key: K, create: (K) -> V): V = map.computeIfAbsent(key) { create(it) }

    override fun update(key: K, update: (K, V?) -> V?): V? = map.compute(key) { k, v -> update(k, v) }

    override fun mergeValue(key: K, value: V, combine: (V, V) -> V): V = map.merge(key, value) { a, b -> combine(a, b) } ?: value

    override fun putIfMissing(key: K, value: V): V? = map.putIfAbsent(key, value)

    override fun removeIf(key: K, value: V): Boolean = map.remove(key, value)

    override fun replaceIf(key: K, old: V, new: V): Boolean = map.replace(key, old, new)
}

public actual fun <K : Any, V : Any> concurrentMap(): ConcurrentMap<K, V> = JvmConcurrentMap()

public actual fun <T : Any> concurrentSet(): MutableSet<T> = ConcurrentHashMap.newKeySet()

public actual fun <T> copyOnWriteList(initial: Collection<T>): MutableList<T> = CopyOnWriteArrayList(initial)

private class JvmLock : Lock {
    private val lock = ReentrantLock()

    override fun <T> withLock(block: () -> T): T {
        lock.lock()
        try {
            return block()
        } finally {
            lock.unlock()
        }
    }
}

public actual fun newLock(): Lock = JvmLock()

/** Waits up to [timeout] for this process to end; true when it ended. */
internal fun Process.waitForExit(timeout: Duration): Boolean = waitFor(timeout.inWholeMilliseconds, TimeUnit.MILLISECONDS)
