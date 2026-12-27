package io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent

/**
 * A map several threads share (ADR 0002: no JDK type in `commonMain`). The extra members are the atomic updates the callers rely on; each
 * runs without another thread changing the same key meanwhile, as on the JVM's `ConcurrentHashMap`.
 */
public interface ConcurrentMap<K : Any, V : Any> : MutableMap<K, V> {
    /** The value of [key], made by [create] and stored when there is none; [create] runs at most once per missing key. */
    public fun getOrCreate(key: K, create: (K) -> V): V

    /** Replaces the value of [key] with what [update] returns from the current one (null when absent); a null result removes the key. */
    public fun update(key: K, update: (K, V?) -> V?): V?

    /** Stores [value] when [key] has none, or stores what [combine] makes from the current value and [value]; returns the stored value. */
    public fun mergeValue(key: K, value: V, combine: (V, V) -> V): V

    /** Stores [value] when [key] has none and returns null; otherwise returns the current value and stores nothing. */
    public fun putIfMissing(key: K, value: V): V?

    /** Removes [key] only while it still maps to [value]; true when it removed it. */
    public fun removeIf(key: K, value: V): Boolean

    /** Replaces the value of [key] with [new] only while it still maps to [old]; true when it replaced it. */
    public fun replaceIf(key: K, old: V, new: V): Boolean
}

/** An empty [ConcurrentMap]. */
public expect fun <K : Any, V : Any> concurrentMap(): ConcurrentMap<K, V>

/**
 * What this collection holds now, while other threads may still change it. Kotlin's `toList` asks the size first and throws when the only
 * element leaves before it is read.
 */
internal fun <T> Collection<T>.copied(): List<T> = buildList { for (element in this@copied) add(element) }

/** An empty set several threads share. */
public expect fun <T : Any> concurrentSet(): MutableSet<T>

/** An empty list several threads share, where reads never block and iterating sees a snapshot. */
public expect fun <T> copyOnWriteList(initial: Collection<T> = emptyList()): MutableList<T>

/** A mutual-exclusion lock for state shared across threads; hold it only around code that does not suspend. */
public interface Lock {
    /** Runs [block] while holding the lock and returns its result; reentrant on the same thread. */
    public fun <T> withLock(block: () -> T): T
}

/** A new [Lock]. */
public expect fun newLock(): Lock
