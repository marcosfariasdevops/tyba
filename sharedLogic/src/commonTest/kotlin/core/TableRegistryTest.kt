package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BackupRole
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.IdPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncRole
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TABLES_AT_20
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Tables
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.children
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.isDirectory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.readText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.testPath
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okio.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

private class ForeignKey(val table: String, val columns: List<String>, val referenced: List<String>)

private class SchemaTable(val columns: Map<String, String>, val pk: List<String>, val foreignKeys: List<ForeignKey>) {
    val numericId: Boolean get() = pk == listOf("id") && columns["id"] == "INTEGER"
}

/** Holds [Tables] against the newest Room schema, so a new table or column cannot leave the device by accident or never sync by omission. */
class TableRegistryTest {
    /** The jvm test task runs in core/. */
    private val dir: Path by lazy {
        testPath("schemas/io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase").also {
            if (!it.isDirectory()) fail("schema folder not found at " + it + " (expected core/)")
        }
    }

    private val schema: Map<String, SchemaTable> by lazy { schemaOf(dir.children().maxBy { it.name.removeSuffix(".json").toInt() }) }

    private fun schemaOf(file: Path): Map<String, SchemaTable> {
        val entities = Json.parseToJsonElement(file.readText()).jsonObject["database"]!!.jsonObject["entities"]!!.jsonArray
        fun JsonObject.strings(key: String) = this[key]!!.jsonArray.map { it.jsonPrimitive.content }
        return entities.associate { e ->
            val o = e.jsonObject
            o["tableName"]!!.jsonPrimitive.content to SchemaTable(
                columns = o["fields"]!!.jsonArray.associate { f -> f.jsonObject["columnName"]!!.jsonPrimitive.content to f.jsonObject["affinity"]!!.jsonPrimitive.content },
                pk = o["primaryKey"]!!.jsonObject.strings("columnNames"),
                foreignKeys = o["foreignKeys"]?.jsonArray.orEmpty().map { k ->
                    val fk = k.jsonObject
                    ForeignKey(fk["table"]!!.jsonPrimitive.content, fk.strings("columns"), fk.strings("referencedColumns"))
                },
            )
        }
    }

    private fun columns(table: String): Set<String> = schema.getValue(table).columns.keys

    @Test fun everyTableHasOneEntry() {
        val names = Tables.all.map { it.name }
        for (t in names.groupBy { it }.filterValues { it.size > 1 }.keys) fail("table $t has more than one entry in Tables")
        for (t in schema.keys - names.toSet()) fail("table $t has no entry in Tables: decide its backup role, sync role and id policy")
        for (t in names - schema.keys) fail("table $t is in Tables but not in the schema")
        for (t in Tables.all) {
            (t.backup as? BackupRole.Left)?.let { assertTrue(it.reason.isNotBlank(), "${t.name} is left out of backups without a reason") }
            (t.sync as? SyncRole.Local)?.let { assertTrue(it.reason.isNotBlank(), "${t.name} stays local without a reason") }
        }
    }

    @Test fun everyColumnIsMappedOrExcluded() {
        for (t in Tables.all) {
            val m = t.backup as? BackupRole.Mapped ?: continue
            val cols = columns(t.name)
            for (c in m.mapped intersect m.excluded.keys) fail("${t.name}.$c is both mapped and excluded")
            for (c in cols - m.mapped - m.excluded.keys) fail("${t.name}.$c is neither mapped nor excluded")
            for (c in m.mapped + m.excluded.keys - cols) fail("${t.name}.$c is in Tables but not in the schema")
        }
    }

    @Test fun everySyncedTableHasOneTypeOrIsAlwaysSynced() {
        val typed = SyncType.entries.flatMap { Tables.byType.getValue(it) }
        assertEquals(typed.size, typed.toSet().size, "a table is in two types")
        val synced = Tables.all.filter { it.sync is SyncRole.Synced }.map { it.name }
        assertEquals(synced.toSet(), typed.toSet() + Tables.alwaysSynced)
        assertEquals(setOf("sync_removed", "sync_devices"), Tables.alwaysSynced, "only the group travels without a type")
        for (type in SyncType.entries - SyncType.HANDOFF) assertTrue(Tables.byType.getValue(type).isNotEmpty(), "$type has no table")
        assertEquals(emptyList(), Tables.byType.getValue(SyncType.HANDOFF))
        assertEquals(Tables.synced.map { it.name }, synced, "Tables.synced lists every synced table")
    }

    @Test fun syncedParentsComeFirst() {
        for (t in Tables.all.filter { it.sync is SyncRole.Synced }) {
            val parents = schema.getValue(t.name).foreignKeys.map { it.table } + t.refs.map { it.table }
            val rank = Tables.applyRank(t.name)!!
            for (p in parents.toSet()) {
                val pr = Tables.applyRank(p) ?: fail("${t.name} syncs but its parent $p does not")
                assertTrue(pr < rank, "${t.name} is applied before its parent $p; move $p up in Tables")
            }
        }
    }

    @Test fun syncedNumericIdsHaveAPolicy() {
        for (t in Tables.all) {
            val numeric = schema.getValue(t.name).numericId
            if (numeric && t.sync is SyncRole.Synced) assertTrue(t.ids != IdPolicy.None, "${t.name} syncs a numeric id without an id policy; two devices would make the same ids")
            if (!numeric) assertEquals(IdPolicy.None, t.ids, "${t.name} has an id policy but no numeric id key")
        }
    }

    @Test fun idColumnsExistAndMoveWithTheirParent() {
        for (t in Tables.all) {
            val cols = columns(t.name)
            (t.ids as? IdPolicy.Derived)?.let { for (c in it.columns - cols) fail("${t.name}.$c derives the id but is not in the schema") }
            for (r in t.refs) {
                assertTrue(r.column in cols, "${t.name}.${r.column} is a ref in Tables but not in the schema")
                assertTrue(r.table in schema, "${t.name} refs ${r.table}, which is not in the schema")
            }
            val renumbered = Tables.all.filter { it.ids != IdPolicy.None }.map { it.name }.toSet()
            for (fk in schema.getValue(t.name).foreignKeys.filter { it.table in renumbered && it.referenced == listOf("id") }) {
                assertTrue(t.refs.any { it.table == fk.table && listOf(it.column) == fk.columns }, "${t.name}.${fk.columns} holds a ${fk.table} id; declare it as a Ref so renumbering moves it")
            }
        }
    }

    @Test fun migration20TouchesOnlyWhatDatabase20Has() {
        val at20 = schemaOf(dir / "20.json")
        assertEquals(at20.keys, TABLES_AT_20, "TABLES_AT_20 must list exactly the tables of schema 20")
        for (r in Tables.renumbered.filter { it.table in TABLES_AT_20 }) {
            val cols = at20.getValue(r.table).columns.keys
            for (c in r.columns + "id") assertTrue(c in cols, "migration 20 reads ${r.table}.$c, which schema 20 does not have: give RenumberForSync a frozen derivation")
            for (child in r.children.filter { it.table in TABLES_AT_20 }) {
                assertTrue(child.column in at20.getValue(child.table).columns.keys, "migration 20 moves ${child.table}.${child.column}, which schema 20 does not have")
            }
        }
    }

    @Test fun mediaLinkTablesSyncWithSubscriptionsAndMatchesStayLocal() {
        fun entry(name: String) = Tables.all.single { it.name == name }
        for (t in listOf("media_links", "media_link_members", "group_media_links", "external_ids")) {
            assertTrue(t in Tables.byType.getValue(SyncType.SUBSCRIPTIONS), "$t syncs with subscriptions and groups")
        }
        assertEquals(IdPolicy.Random, entry("media_links").ids)
        assertTrue(entry("media_link_members").refs.any { it.table == "media_links" && it.column == "linkId" })
        assertTrue(entry("group_media_links").refs.any { it.table == "user_groups" && it.column == "groupId" })
        assertTrue(entry("group_media_links").refs.any { it.table == "media_links" && it.column == "linkId" })
        assertTrue(entry("feed_matches").refs.any { it.table == "media_links" && it.column == "linkId" })
        assertTrue(entry("feed_matches").sync is SyncRole.Local)
        assertTrue(entry("group_media_links").backup is BackupRole.Mapped)
        assertTrue(entry("external_ids").backup is BackupRole.Mapped)
        assertTrue("linked_creators" !in schema && "linked_members" !in schema)
        assertEquals(setOf("linkId", "source", "kind", "refId"), schema.getValue("media_link_members").pk.toSet())
        assertEquals(setOf("groupKey", "source", "itemId"), schema.getValue("feed_matches").pk.toSet())
    }

    @Test fun recentAndInboxTablesAreRegistered() {
        fun entry(name: String) = Tables.all.single { it.name == name }
        val follow = entry("follow_states")
        val inbox = entry("inbox_events")
        val followSync = follow.sync as? SyncRole.Synced ?: fail("follow_states syncs like subscriptions")
        assertEquals(SyncType.SUBSCRIPTIONS, followSync.type)
        assertEquals("COALESCE(R.baselineAtMillis, 0)", followSync.seedTime)
        assertTrue(follow.backup is BackupRole.Mapped)
        val inboxSync = inbox.sync as? SyncRole.Synced ?: fail("inbox_events syncs with the history")
        assertEquals(SyncType.HISTORY, inboxSync.type)
        assertEquals("COALESCE(R.ackAtMillis, R.firstSeenAtMillis)", inboxSync.seedTime)
        assertTrue(inbox.backup is BackupRole.Mapped)
        assertEquals(listOf("source", "creatorId"), schema.getValue("follow_states").pk)
        assertEquals(listOf("source", "itemId"), schema.getValue("inbox_events").pk)
    }

    @Test fun workTablesTravelLikeTrackedWorks() {
        for (name in listOf("work_sources", "entry_places")) {
            val table = Tables.all.single { it.name == name }
            val sync = table.sync as? SyncRole.Synced ?: fail("$name syncs with the history")
            assertEquals(SyncType.HISTORY, sync.type)
            assertEquals("R.updatedAtMillis", sync.seedTime)
            assertTrue(table.backup is BackupRole.Mapped)
            assertTrue(schema.getValue(name).foreignKeys.isEmpty(), "$name has no parent: a row may come before the work it names")
        }
        assertEquals(listOf("source", "seriesId"), schema.getValue("work_sources").pk)
        assertEquals(listOf("source", "itemId"), schema.getValue("entry_places").pk)
    }

    @Test fun whatExtensionsUsedStaysOnThisDeviceAndLeavesWithTheExtension() {
        val table = Tables.all.single { it.name == "extension_usage" }
        assertTrue(table.backup is BackupRole.Left)
        assertTrue(table.sync is SyncRole.Local)
        assertEquals(setOf("extensionId", "day", "kind", "host", "count", "lastAtMillis"), columns("extension_usage"))
        assertEquals(listOf("extensions"), schema.getValue("extension_usage").foreignKeys.map { it.table })
    }
}
