package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import kotlin.time.TimeSource

// why: a stored rule can arrive by backup or sync without validate(), so a catastrophic pattern must not stall a feed or a search; 50 ms is far above a normal match
private const val REGEX_BUDGET_NANOS = 50_000_000L

// why: backtracking cost grows with the input, and no title or channel field needs more than this to be judged
private const val MAX_MATCH_CHARS = 2_000

// why: reading the clock on every charAt would cost more than the match itself
private const val CHECK_EVERY = 256

private val NESTED_QUANTIFIER = Regex("""\((?:[^()\\]|\\.)*[+*}](?:[^()\\]|\\.)*\)[+*{]""")

private val clockStart = TimeSource.Monotonic.markNow()

private fun monotonicNanos(): Long = clockStart.elapsedNow().inWholeNanoseconds

private class RegexTimeout : RuntimeException()

// why: a user-typed regex matches within a time budget, and a match that runs out counts as no match
internal class UserRegex(
    val pattern: Regex,
    private val budgetNanos: Long = REGEX_BUDGET_NANOS,
    private val nanoTime: () -> Long = ::monotonicNanos,
) {
    private class Deadline(val at: Long, val nanoTime: () -> Long) {
        var reads = 0

        fun tick() {
            if (++reads % CHECK_EVERY == 0 && nanoTime() > at) throw RegexTimeout()
        }
    }

    private class Guarded(private val text: CharSequence, private val deadline: Deadline) : CharSequence {
        override val length: Int get() = text.length

        override fun get(index: Int): Char {
            deadline.tick()
            return text[index]
        }

        override fun subSequence(startIndex: Int, endIndex: Int): CharSequence = Guarded(text.subSequence(startIndex, endIndex), deadline)

        override fun toString(): String = text.toString()
    }

    fun foundIn(text: String): Boolean {
        val deadline = Deadline(nanoTime() + budgetNanos, nanoTime)
        return try {
            pattern.containsMatchIn(Guarded(text.take(MAX_MATCH_CHARS), deadline))
        } catch (ignored: RegexTimeout) {
            false
        }
    }
}

internal fun userRegexOrNull(text: String): UserRegex? = try {
    UserRegex(Regex(text, RegexOption.IGNORE_CASE))
} catch (ignored: IllegalArgumentException) {
    null
}

// why: the nested-quantifier heuristic refuses a few safe patterns, which is fine for a typed filter and the message says why
internal fun regexProblem(text: String): String? {
    try {
        val _ = Regex(text, RegexOption.IGNORE_CASE)
    } catch (e: IllegalArgumentException) {
        return e.message?.lineSequence()?.firstOrNull()?.trim().orEmpty().ifEmpty { "Invalid regex" }
    }
    return if (NESTED_QUANTIFIER.containsMatchIn(text)) "Nested quantifiers can take too long; simplify the expression" else null
}
