package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class MigrationTest {
    // why: builds a real v1 file from the exported schema, so the 1 -> 2 auto-migration runs on existing users' data
    @Test fun v1To2KeepsData() = runBlocking<Unit> {
        val schema = Json.parseToJsonElement(File("schemas/io.gitlab.marcosfariasdev.tyba.core.library.TybaDatabase/1.json").readText())
            .jsonObject.getValue("database").jsonObject
        val file = File.createTempFile("tyba-v1", ".db").also { it.delete() }
        BundledSQLiteDriver().open(file.path).apply {
            for (e in schema.getValue("entities").jsonArray) {
                val o = e.jsonObject
                val table = o.getValue("tableName").jsonPrimitive.content
                execSQL(o.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                o["indices"]?.jsonArray?.forEach { execSQL(it.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table)) }
            }
            schema.getValue("setupQueries").jsonArray.forEach { execSQL(it.jsonPrimitive.content) }
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis) VALUES ('rss', 'https://a/feed', 'A', 1)")
            execSQL("PRAGMA user_version = 1")
            close()
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.path).setDriver(BundledSQLiteDriver()).build()
        assertEquals(listOf("A"), db.subscriptions().list().map { it.name })
        db.history().upsert(HistoryEntry("rss", "i", ContentType.PODCAST, "t", "u", lastWatchedAtMillis = 2))
        assertEquals(1, db.history().list().size)
        db.close()
        file.delete()
    }
}
