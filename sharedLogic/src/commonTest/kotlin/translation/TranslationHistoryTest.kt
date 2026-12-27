package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import androidx.room.Room
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tyba
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempFile
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TranslationHistoryTest {
    @Test fun historyKeepsAttributionAndDeletingItRemovesItsCachedResult() = runBlocking {
        val db = Room.databaseBuilder<TybaDatabase>(tempFile("translation", ".db", exists = false).toString()).tyba()
        try {
            val dao = db.translationHistory()
            val first = TranslationHistory("one", "source", "work", "series", "title", "Original", "ja", "en", 100, "provider", "model", "alias", "version", "Translated")
            val second = first.copy(id = "two", createdAtMillis = 101, model = "new model", credentialAlias = null, credentialVersion = null, result = "Again")
            dao.record(first, "cache-key")
            assertEquals(first, dao.cached("cache-key"))
            dao.record(second, "cache-key")
            assertEquals(second, dao.cached("cache-key"))
            assertEquals(listOf(second, first), dao.page(null, null, null, 10, 0))
            assertEquals(listOf(first), dao.page("provider", "title", "ja", 1, 1))
            dao.delete("two")
            assertNull(dao.cached("cache-key"))
            assertEquals(listOf(first), dao.page(null, null, null, 10, 0))
            dao.clear()
            assertEquals(emptyList(), dao.page(null, null, null, 10, 0))
        } finally {
            db.close()
        }
    }
}
