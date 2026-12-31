package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistoryDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.DAY_MILLIS
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okio.ByteString.Companion.encodeUtf8
import kotlin.uuid.Uuid

/** The translations made before, by their text: what shows again without being translated again, and the history of all of them. */
internal class SavedTranslations(private val history: TranslationHistoryDao, private val clock: () -> Long) {
    private val lock = Mutex()

    // when entries past their days were last deleted; guarded by [lock]
    private var prunedAtMillis: Long? = null

    /** The last translation of [text], one of [field], to [target]; null for none, or none that can be read. */
    suspend fun of(field: TranslatedField, text: String, target: String): TranslationHistory? = runCatchingExceptions { history.cached(cacheKey(field, text, target)) }.getOrNull()

    /** Whether the entry with [id] is still there; one that cannot be read counts as there. */
    suspend fun has(id: String): Boolean = runCatchingExceptions { history.byId(id) != null }.getOrDefault(true)

    /** Keeps [entry], in the place of the one with its id if there is one, and says whether it did. */
    suspend fun keep(field: TranslatedField, entry: TranslationHistory): Boolean {
        val kept = entry.result.isNotEmpty() && runCatchingExceptions { history.record(entry, cacheKey(field, entry.sourceText, entry.targetLanguage)) }.isSuccess
        if (kept) prune()
        return kept
    }

    /** Deletes what the history has held for more than [KEPT_DAYS] days. */
    private suspend fun prune() {
        val now = clock()
        // why: it reads the whole table, which has no index on the time, so once a day is enough
        val due = lock.withLock { (prunedAtMillis?.let { now - it !in 0 until DAY_MILLIS } ?: true).also { if (it) prunedAtMillis = now } }
        if (due) runCatchingExceptions { history.deleteBefore(now - KEPT_DAYS * DAY_MILLIS) }
    }
}

/** The id of an entry of the history that is made now. */
internal fun newTranslationId(): String = Uuid.random().toString()

/** A changed text or target language has another key, so an old result is never shown for a new text. */
private fun cacheKey(field: TranslatedField, text: String, target: String): String = "${field.id}\n$target\n$text".encodeUtf8().sha256().hex()
