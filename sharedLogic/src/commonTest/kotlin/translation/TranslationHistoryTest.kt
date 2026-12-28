package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import androidx.room.Room
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.caseGlob
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BackupRole
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncRole
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Tables
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tyba
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempFile
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TranslationHistoryTest {
    @Test fun historyCacheAndUsageAreLocalAndExcludedFromBackup() {
        for (name in listOf("translation_history", "translation_cache", "translation_usage")) {
            val table = Tables.all.single { it.name == name }
            assertTrue(table.backup is BackupRole.Left)
            assertTrue(table.sync is SyncRole.Local)
        }
    }

    @Test fun historyKeepsAttributionAndDeletingItRemovesItsCachedResult() = runBlocking {
        val db = Room.databaseBuilder<TybaDatabase>(tempFile("translation", ".db", exists = false).toString()).tyba()
        try {
            val dao = db.translationHistory()
            val first = TranslationHistory("one", "source", "work", "series", "title", "Original", "Source text", "ja", "en", 100, "provider", "model", "alias", "version", "Translated", "p1")
            val second = first.copy(id = "two", createdAtMillis = 101, model = "new model", credentialAlias = null, credentialVersion = null, result = "Again")
            assertFailsWith<IllegalArgumentException> { first.copy(credentialVersion = null) }
            assertFailsWith<IllegalArgumentException> { first.copy(credentialAlias = null) }
            assertFailsWith<IllegalArgumentException> { first.copy(credentialVersion = " ") }
            assertFailsWith<IllegalArgumentException> { first.copy(credentialAlias = "") }
            val keyless = first.copy(id = "keyless", credentialAlias = null, credentialVersion = null)
            dao.record(keyless, "local")
            assertEquals(keyless, dao.cached("local"))
            dao.delete(keyless.id)
            dao.record(first, "cache-key")
            assertEquals(first, dao.cached("cache-key"))
            dao.record(second, "cache-key")
            assertEquals(second, dao.cached("cache-key"))
            assertEquals(listOf(second, first), dao.page(limit = 10, offset = 0))
            assertEquals(listOf(first), dao.page(providerId = "p1", field = "title", limit = 1, offset = 1))
            assertEquals(listOf(second), dao.page(model = "new model", afterMillis = 101, beforeMillis = 101, titlePattern = caseGlob("Original"), limit = 10, offset = 0))
            assertEquals(listOf(first), dao.page(credentialAlias = "alias", limit = 10, offset = 0))
            assertEquals(emptyList(), dao.page(titlePattern = caseGlob("missing"), limit = 10, offset = 0))
            dao.delete("two")
            assertNull(dao.cached("cache-key"))
            assertEquals(listOf(first), dao.page(limit = 10, offset = 0))
            dao.clear()
            assertEquals(emptyList(), dao.page(limit = 10, offset = 0))
        } finally {
            db.close()
        }
    }
}
