package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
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
    private val schema: Map<String, SchemaTable> by lazy {
        val dir = File("schemas/io.gitlab.marcosfariasdev.tyba.core.library.TybaDatabase")
        if (!dir.isDirectory) fail("schema folder not found at ${dir.absolutePath} (working directory ${System.getProperty("user.dir")}, expected core/)")
        val newest = dir.listFiles()!!.maxBy { it.nameWithoutExtension.toInt() }
        val entities = Json.parseToJsonElement(newest.readText()).jsonObject["database"]!!.jsonObject["entities"]!!.jsonArray
        fun JsonObject.strings(key: String) = this[key]!!.jsonArray.map { it.jsonPrimitive.content }
        entities.associate { e ->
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
}
