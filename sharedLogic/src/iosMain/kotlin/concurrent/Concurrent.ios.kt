package io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent

import platform.Foundation.NSRecursiveLock
import kotlin.concurrent.Volatile

private class NativeLock : Lock {
    private val lock = NSRecursiveLock()

    override fun <T> withLock(block: () -> T): T {
        lock.lock()
        try {
            return block()
        } finally {
            lock.unlock()
        }
    }
}

public actual fun newLock(): Lock = NativeLock()

/** Iterates the elements there were when it was made; [remove] takes the last one returned out of the collection with [removeOne]. */
private class SnapshotIterator<T>(elements: Collection<T>, private val removeOne: (T) -> Unit) : MutableIterator<T> {
    private val left = elements.iterator()
    private var last: Result<T>? = null

    override fun hasNext(): Boolean = left.hasNext()

    override fun next(): T = left.next().also { last = Result.success(it) }

    override fun remove() {
        removeOne(checkNotNull(last) { "next() has not been called" }.getOrThrow())
        last = null
    }
}

// why: one lock around a map gives the atomic updates the callers rely on; a function that runs under it must not wait for another thread, as in
// the JDK's ConcurrentHashMap
private class LockedMap<K : Any, V : Any> :
    AbstractMutableMap<K, V>(),
    ConcurrentMap<K, V> {
    private val lock = newLock()
    private val map = HashMap<K, V>()

    override val size: Int get() = lock.withLock { map.size }

    override fun containsKey(key: K): Boolean = lock.withLock { map.containsKey(key) }

    override fun get(key: K): V? = lock.withLock { map[key] }

    override fun put(key: K, value: V): V? = lock.withLock { map.put(key, value) }

    override fun remove(key: K): V? = lock.withLock { map.remove(key) }

    override fun clear() = lock.withLock { map.clear() }

    override val entries: MutableSet<MutableMap.MutableEntry<K, V>> = object : AbstractMutableSet<MutableMap.MutableEntry<K, V>>() {
        override val size: Int get() = this@LockedMap.size

        override fun add(element: MutableMap.MutableEntry<K, V>): Boolean = throw UnsupportedOperationException("add to the map instead")

        override fun clear() = this@LockedMap.clear()

        override fun iterator(): MutableIterator<MutableMap.MutableEntry<K, V>> = SnapshotIterator<MutableMap.MutableEntry<K, V>>(lock.withLock { map.map { (k, v) -> Entry(k, v) } }) { this@LockedMap.remove(it.key) }
    }

    private inner class Entry(override val key: K, override var value: V) : MutableMap.MutableEntry<K, V> {
        override fun setValue(newValue: V): V {
            val old = value
            value = newValue
            put(key, newValue)
            return old
        }

        override fun equals(other: Any?): Boolean = other is Map.Entry<*, *> && other.key == key && other.value == value

        override fun hashCode(): Int = key.hashCode() xor value.hashCode()

        override fun toString(): String = "$key=$value"
    }

    override fun getOrCreate(key: K, create: (K) -> V): V = lock.withLock { map[key] ?: create(key).also { map[key] = it } }

    override fun update(key: K, update: (K, V?) -> V?): V? = lock.withLock {
        val next = update(key, map[key])
        if (next == null) map.remove(key) else map[key] = next
        next
    }

    override fun mergeValue(key: K, value: V, combine: (V, V) -> V): V = lock.withLock {
        val merged = map[key]?.let { combine(it, value) } ?: value
        map[key] = merged
        merged
    }

    override fun putIfMissing(key: K, value: V): V? = lock.withLock { map[key] ?: null.also { map[key] = value } }

    override fun removeIf(key: K, value: V): Boolean = lock.withLock { (map[key] == value).also { if (it) map.remove(key) } }

    override fun replaceIf(key: K, old: V, new: V): Boolean = lock.withLock { (map[key] == old).also { if (it) map[key] = new } }
}

public actual fun <K : Any, V : Any> concurrentMap(): ConcurrentMap<K, V> = LockedMap()

private class LockedSet<T : Any> : AbstractMutableSet<T>() {
    private val lock = newLock()
    private val set = HashSet<T>()

    override val size: Int get() = lock.withLock { set.size }

    override fun contains(element: T): Boolean = lock.withLock { element in set }

    override fun add(element: T): Boolean = lock.withLock { set.add(element) }

    override fun remove(element: T): Boolean = lock.withLock { set.remove(element) }

    override fun clear() = lock.withLock { set.clear() }

    override fun iterator(): MutableIterator<T> = SnapshotIterator(lock.withLock { set.toList() }) { remove(it) }
}

public actual fun <T : Any> concurrentSet(): MutableSet<T> = LockedSet()

// why: RandomAccess makes the standard library's removeAll and retainAll go by index, since an iterator here sees a snapshot
private class CopyOnWriteList<T>(initial: Collection<T>) :
    AbstractMutableList<T>(),
    RandomAccess {
    private val lock = newLock()

    @Volatile private var items: List<T> = initial.toList()

    private fun <R> change(block: (MutableList<T>) -> R): R = lock.withLock {
        val next = items.toMutableList()
        block(next).also { items = next }
    }

    override val size: Int get() = items.size

    override fun get(index: Int): T = items[index]

    override fun contains(element: T): Boolean = element in items

    override fun indexOf(element: T): Int = items.indexOf(element)

    override fun lastIndexOf(element: T): Int = items.lastIndexOf(element)

    override fun set(index: Int, element: T): T = change { it.set(index, element) }

    override fun add(element: T): Boolean = change { it.add(element) }

    override fun add(index: Int, element: T) = change { it.add(index, element) }

    override fun addAll(elements: Collection<T>): Boolean = change { it.addAll(elements) }

    override fun addAll(index: Int, elements: Collection<T>): Boolean = change { it.addAll(index, elements) }

    override fun removeAt(index: Int): T = change { it.removeAt(index) }

    override fun remove(element: T): Boolean = change { it.remove(element) }

    override fun removeAll(elements: Collection<T>): Boolean = change { it.removeAll(elements) }

    override fun retainAll(elements: Collection<T>): Boolean = change { it.retainAll(elements) }

    override fun clear() = change { it.clear() }

    override fun iterator(): MutableIterator<T> = SnapshotIterator(items) { throw UnsupportedOperationException("the iterator sees a snapshot") }

    override fun listIterator(index: Int): MutableListIterator<T> = items.toMutableList().listIterator(index)
}

public actual fun <T> copyOnWriteList(initial: Collection<T>): MutableList<T> = CopyOnWriteList(initial)
