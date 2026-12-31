package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.hasHeaderCrcOverEmptyExtra
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.maxMemoryBytes
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.okio.decodeBufferedSourceToSequence
import kotlinx.serialization.json.okio.decodeFromBufferedSource
import kotlinx.serialization.json.okio.encodeToBufferedSink
import okio.Buffer
import okio.BufferedSink
import okio.BufferedSource
import okio.ForwardingSource
import okio.GzipSink
import okio.GzipSource
import okio.IOException
import okio.Sink
import okio.Source
import okio.Timeout
import okio.blackholeSink
import okio.buffer
import okio.use
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

// The container of a backup file (docs/backup.md): gzip over one JSON object whose `tables` go in and out one at a time, never as a whole.

/** The most JSON a backup holds, in a file written and in one read. It bounds the time and the disk a file can take, not the memory. */
internal const val MAX_BACKUP_BYTES = 512 * 1024 * 1024

/** The most memory one piece of a file may take once decoded, as [JsonValue] estimates it: a row, or a table that is read whole. */
// why: a file may be larger than the heap, since its rows pass through one after the other; what must fit is one piece
internal val backupHeldCap: Long = maxMemoryBytes() / 2

// why: by its bytes alone a crafted piece of short values, `"","","",...`, takes ten times the memory of a real one, so each value counts for the objects around it too
private const val HELD_PER_BYTE = 4L
private const val HELD_PER_VALUE = 128L

// why: a reader counts a row with the comma beside it, so what is written stays a few bytes under what is read
private const val HELD_MARGIN = 16L

/** The rows of a table that are decoded, and written to the database, together. */
// why: a chunk is one savepoint, and with sync on SQLite walks the journal of a savepoint for each row, so 100 rows restore faster than 250
internal const val BACKUP_CHUNK_ROWS = 100
private const val BACKUP_CHUNK_BYTES = 1L shl 20
private const val MAX_FIELD_HELD = 1L shl 18
private const val COPY_BYTES = 8L * 1024

private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

private val sectionNames = ListSerializer(String.serializer())

private const val VERSION = "version"
private const val CREATED_AT = "createdAtMillis"
private const val SECTIONS = "sections"
private const val TABLES = "tables"

/**
 * A backup of [tables], each written by [write] straight into the gzip stream; throws [BackupRejected] past [maxBytes] of JSON or for a piece over [maxHeldBytes], which [openBackup] would refuse, and ends when [caller] is cancelled.
 * What stays in memory is the compressed file.
 */
internal suspend fun writeBackup(
    createdAtMillis: Long,
    sections: Set<BackupSection>,
    tables: List<BackupTable>,
    maxBytes: Int = MAX_BACKUP_BYTES,
    maxHeldBytes: Long = backupHeldCap,
    caller: CoroutineContext = EmptyCoroutineContext,
    write: suspend (BackupTable, TableWriter) -> Unit,
): ByteArray {
    val gzip = Buffer()
    LimitedSink(GzipSink(gzip), maxBytes).buffer().use { out ->
        // why: the envelope comes before the tables, so a reader knows the version before it reads any
        out.writeUtf8("""{"$VERSION":$BACKUP_VERSION,"$CREATED_AT":$createdAtMillis,"$SECTIONS":${json.encodeToString(sectionNames, sections.map { it.name })},"$TABLES":{""")
        tables.forEachIndexed { i, table ->
            if (i > 0) out.writeUtf8(",")
            out.writeUtf8("\"${table.name}\":")
            write(table, TableWriter(out, maxHeldBytes, caller))
        }
        out.writeUtf8("}}")
    }
    return gzip.readByteArray()
}

/** The shape of a table whose rows, of [row], each have any number of items, of [item], in their field [field]. */
internal class ItemRows<W, I>(val row: KSerializer<W>, val field: String, val item: KSerializer<I>)

/** Writes the value of one table, for as long as [caller] is active; a piece a restore would refuse for its size ([maxHeldBytes]) is refused here. */
// why: Room runs a transaction to its end when its caller is cancelled, so what works through a library in one asks the caller itself
internal class TableWriter(private val out: BufferedSink, private val maxHeldBytes: Long, private val caller: CoroutineContext) {
    fun <W> whole(serializer: KSerializer<W>, value: W) = piece(serializer, value).let { out.write(it, it.size) }

    /** The [rows] as one array, encoded as they come. */
    suspend fun <W> rows(wire: KSerializer<W>, rows: Flow<List<W>>) {
        var first = true
        out.writeUtf8("[")
        rows.collect { chunk ->
            caller.ensureActive()
            for (row in chunk) {
                if (first) first = false else out.writeUtf8(",")
                whole(wire, row)
            }
        }
        out.writeUtf8("]")
    }

    /** The rows of [table] as one array, each with its items in place of the empty list its own field holds. */
    suspend fun <W, I> itemRows(shape: ItemRows<W, I>, table: Flow<Pair<W, Flow<List<I>>>>) {
        var first = true
        out.writeUtf8("[")
        table.collect { (row, items) ->
            if (first) first = false else out.writeUtf8(",")
            itemRow(shape, row, items)
        }
        out.writeUtf8("]")
    }

    /** One [row] with its [items] in place of the empty list its own field holds. */
    suspend fun <W, I> itemRow(shape: ItemRows<W, I>, row: W, items: Flow<List<I>>) {
        val fields = piece(shape.row, row)
        val members = JsonMembers(fields)
        out.writeUtf8("{")
        var name = members.next()
        while (name != null) {
            out.writeName(name)
            if (name == shape.field) {
                fields.skipValue()
                rows(shape.item, items)
            } else {
                out.writeAll(JsonValue(fields))
            }
            name = members.next()
            if (name != null) out.writeUtf8(",")
        }
        out.writeUtf8("}")
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun <W> piece(serializer: KSerializer<W>, value: W): Buffer {
        val text = Buffer()
        json.encodeToBufferedSink(serializer, value, text)
        // why: the values are counted only in a text long enough to be over the limit if every byte were one
        if ((text.size + HELD_MARGIN) * (HELD_PER_BYTE + HELD_PER_VALUE) > maxHeldBytes) JsonValue(text.peek(), maxHeldBytes - HELD_MARGIN * HELD_PER_BYTE).buffer().readAll(blackholeSink())
        return text
    }
}

/** Reads the value of one table, once, for as long as [caller] is active; no piece of it that takes more than [maxHeldBytes] is decoded. */
internal class TableReader(private val input: BufferedSource, private val maxHeldBytes: Long, private val caller: CoroutineContext) {
    @OptIn(ExperimentalSerializationApi::class)
    fun <W> whole(serializer: KSerializer<W>): W = json.decodeFromBufferedSource(serializer, JsonValue(input, maxHeldBytes).buffer())

    /** The rows of an array, a few at a time; each chunk is decoded when the one before it is dealt with. */
    @OptIn(ExperimentalSerializationApi::class)
    fun <W> rows(wire: KSerializer<W>): Flow<List<W>> = flow {
        val value = JsonValue(input, maxHeldBytes, byElement = true)
        val chunk = ArrayList<W>()
        var from = 0L
        for (row in json.decodeBufferedSourceToSequence(value.buffer(), wire, DecodeSequenceMode.ARRAY_WRAPPED)) {
            chunk.add(row)
            if (chunk.size == BACKUP_CHUNK_ROWS || value.passed - from >= BACKUP_CHUNK_BYTES) {
                caller.ensureActive()
                emit(chunk.toList())
                chunk.clear()
                from = value.passed
            }
        }
        if (chunk.isNotEmpty()) emit(chunk)
    }

    /**
     * The rows of an array whose items come a few at a time: [items] gets each chunk with the index of its row, or they are passed over when it is
     * null, and then [row] the row without them. The fields of a row are in any order, so its items can come before what the row is.
     */
    suspend fun <W, I> itemRows(shape: ItemRows<W, I>, items: (suspend (Int, List<I>) -> Unit)?, row: suspend (Int, W) -> Unit) {
        val table = JsonList(input, '[', ']')
        var index = 0
        while (table.next()) {
            caller.ensureActive()
            val at = index++
            row(at, itemRow(shape, items?.let { f -> { chunk -> f(at, chunk) } }))
        }
    }

    /** One row whose items come a few at a time to [items], or are passed over when it is null. */
    @OptIn(ExperimentalSerializationApi::class)
    suspend fun <W, I> itemRow(shape: ItemRows<W, I>, items: (suspend (List<I>) -> Unit)?): W {
        val fields = fields(shape.field) { if (items == null) input.skipValue() else rows(shape.item).collect { items(it) } }
        return json.decodeFromBufferedSource(shape.row, JsonValue(fields, maxHeldBytes).buffer())
    }

    /** The object [input] is at without its field [apart], whose value [read] reads. */
    private suspend fun fields(apart: String, read: suspend () -> Unit): Buffer {
        val kept = Buffer().writeUtf8("{")
        val members = JsonMembers(input)
        var wasRead = false
        while (true) {
            val name = members.next() ?: break
            if (name == apart) {
                if (wasRead) throw SerializationException("$apart is there twice")
                wasRead = true
                read()
                continue
            }
            if (kept.size > 1) kept.writeUtf8(",")
            kept.writeName(name)
            kept.writeAll(JsonValue(input, maxHeldBytes))
            if (kept.size * HELD_PER_BYTE > maxHeldBytes) throw BackupRejected("Backup is too large")
        }
        return kept.writeUtf8("}")
    }
}

/**
 * A backup file that [openBackup] read to its end, with every known table decoded once and let go. It keeps the compressed bytes, so a restore decodes
 * the tables again as it writes them. [tables] are the known ones it carries, in [BackupTables.all] order, and [repos] the ones of its trust table.
 */
internal class CheckedBackup(private val file: PlainBackup, val createdAtMillis: Long, val sections: Set<BackupSection>, private val inFile: List<String>, val repos: List<BRepo>) {
    val tables: List<BackupTable> = BackupTables.all.filter { it.name in inFile }

    /** Hands each of [wanted], which are of [tables] of this file, to [read] in the order given, whatever their order in the file; ends when [caller] is cancelled. */
    suspend fun read(wanted: List<TableReading>, caller: CoroutineContext, read: suspend (TableReading, TableReader) -> Unit) {
        for (pass in readingPasses(wanted, inFile)) {
            file.open { input ->
                val members = JsonMembers(input)
                while (members.next() != TABLES) input.skipValue()
                val names = JsonMembers(input)
                for (reading in pass) {
                    while (names.next() != reading.table) input.skipValue()
                    read(reading, TableReader(input, file.maxHeldBytes, caller))
                }
            }
        }
    }
}

// why: a table must come after the ones it refers to, and a file is read from front to back; Tyba writes them in that order, so only a table that is read twice takes one more pass
private fun readingPasses(wanted: List<TableReading>, inFile: List<String>): List<List<TableReading>> {
    val passes = mutableListOf<MutableList<TableReading>>()
    for (reading in wanted) {
        val pass = passes.lastOrNull()?.takeIf { inFile.indexOf(it.last().table) < inFile.indexOf(reading.table) } ?: mutableListOf<TableReading>().also { passes += it }
        pass += reading
    }
    return passes
}

/** The gzip bytes of a backup, out of its encryption if it had one, and the limits it is read with. */
internal class PlainBackup(private val gzip: ByteArray, private val maxBytes: Int, val maxHeldBytes: Long) {
    /** Runs [block] over the JSON from its start. */
    suspend fun <R> open(block: suspend (BufferedSource) -> R): R = CappedSource(GzipSource(BytesSource(gzip)), maxBytes).buffer().use { block(it) }
}

/**
 * Reads a backup file from its first byte to its last and checks all of it, without keeping a table: the version, the gzip checksum and every known
 * table, so a bad file is refused before anything is written. An encrypted one needs its [password]. Secrets are dropped from a file that is not encrypted (ADR 0008).
 */
internal suspend fun openBackup(bytes: ByteArray, password: String? = null, maxBytes: Int = MAX_BACKUP_BYTES, maxHeldBytes: Long = backupHeldCap): CheckedBackup {
    val encrypted = isEncryptedBackup(bytes)
    if (encrypted && password == null) throw BackupRejected("This backup is encrypted; enter its password")
    val gzip = if (encrypted) decryptBackup(bytes, checkNotNull(password)) else bytes
    if (hasHeaderCrcOverEmptyExtra(gzip)) throw BackupRejected("Not a gzip backup file")
    val file = PlainBackup(gzip, maxBytes, maxHeldBytes)
    return try {
        val envelope = file.open { readEnvelope(it) }
        // why: a backup is untrusted input, and one anyone can write must not set a lock secret or hand a proxy login to an address
        val sections = if (encrypted) envelope.sections else envelope.sections - BackupSection.SECRETS
        val known = BackupTables.all.filter { encrypted || it.section != BackupSection.SECRETS }.associateBy { it.name }
        file.open { input ->
            val check = BackupCheck(input, known, maxHeldBytes).also { it.run() }
            CheckedBackup(file, envelope.createdAtMillis, sections, check.found.toList(), check.repos)
        }
    } catch (e: IOException) {
        throw BackupRejected("Not a gzip backup file", e)
    } catch (e: SerializationException) {
        throw BackupRejected("Unreadable backup: ${e.message}", e)
    } catch (e: IllegalArgumentException) {
        throw BackupRejected("Unreadable backup: ${e.message}", e)
    }
}

private class Envelope(val createdAtMillis: Long, val sections: Set<BackupSection>)

// why: read before the tables, so a file of another version is refused as that and not for a table that changed; it stops at the last field, which Tyba writes first
private fun readEnvelope(input: BufferedSource): Envelope {
    val members = JsonMembers(input)
    var version: Int? = null
    var createdAtMillis: Long? = null
    var sections: Set<BackupSection>? = null
    while (version == null || createdAtMillis == null || sections == null) {
        when (members.next() ?: break) {
            VERSION -> version = (input.smallValue(JsonElement.serializer()) as? JsonPrimitive)?.intOrNull.also(::requireVersion)
            CREATED_AT -> createdAtMillis = input.smallValue(Long.serializer())
            SECTIONS -> sections = input.smallValue(sectionNames).map(::sectionNamed).toSet()
            else -> input.skipValue()
        }
    }
    requireVersion(version)
    return Envelope(createdAtMillis ?: throw SerializationException("$CREATED_AT is missing"), sections ?: throw SerializationException("$SECTIONS is missing"))
}

private fun sectionNamed(name: String) = BackupSection.entries.firstOrNull { it.name == name } ?: throw SerializationException("there is no section $name")

private fun requireVersion(version: Int?) {
    if (version != BACKUP_VERSION) throw BackupRejected("Unsupported backup version $version")
}

/** Reads the whole file at [input] and decodes its [known] tables, one chunk at a time; [found] are their names in file order. */
private class BackupCheck(private val input: BufferedSource, private val known: Map<String, BackupTable>, private val maxHeldBytes: Long) {
    val found = LinkedHashSet<String>()
    var repos: List<BRepo> = emptyList()
        private set
    private var hasTables = false

    suspend fun run() {
        val members = JsonMembers(input)
        while (true) {
            if ((members.next() ?: break) == TABLES) tables() else input.skipValue()
        }
        // why: the end of the stream is where gzip checks its checksum and length, so a damaged file does not pass
        if (input.skipSpace()) throw SerializationException("there is text after the backup")
    }

    private suspend fun tables() {
        // why: a restore reads a name once, so one that is there twice has no single meaning; Tyba never writes that
        if (hasTables) throw SerializationException("$TABLES is there twice")
        hasTables = true
        val names = JsonMembers(input)
        while (true) {
            val table = known[names.next() ?: break]
            if (table == null) {
                input.skipValue()
                continue
            }
            if (!found.add(table.name)) throw SerializationException("${table.name} is there twice")
            (table.check(TableReader(input, maxHeldBytes, currentCoroutineContext())) as? BTrust)?.let { repos = it.repos }
        }
    }
}

/**
 * The members of the JSON object at [input], one at a time: [next] is a name, and its value must be read to its end before the next one. Only the
 * object's own shape is checked here; whoever decodes a value checks that.
 */
private class JsonMembers(private val input: BufferedSource) {
    private val members = JsonList(input, '{', '}')

    /** The next name, or null at the end of the object. */
    fun next(): String? {
        if (!members.next()) return null
        if (input.peekToken() != '"') throw SerializationException("a name was expected")
        return input.smallValue(String.serializer()).also { input.token(':') }
    }
}

/** The entries between [open] and [close] at [input], one at a time: each must be read to its end before the next one. */
private class JsonList(private val input: BufferedSource, private val open: Char, private val close: Char) {
    private var started = false

    /** Whether there is one more entry, which [input] is then at; past [close] when there is none. */
    fun next(): Boolean {
        val first = !started
        started = true
        if (first) input.token(open)
        if (input.peekToken() == close) {
            input.token(close)
            return false
        }
        if (!first) input.token(',')
        return true
    }
}

private fun BufferedSink.writeName(name: String) {
    writeUtf8(json.encodeToString(String.serializer(), name)).writeUtf8(":")
}

/** Skips white space; false at the end of the input. */
private fun BufferedSource.skipSpace(): Boolean {
    while (request(1)) {
        if (!isJsonSpace(buffer[0])) return true
        skip(1)
    }
    return false
}

private fun BufferedSource.peekToken(): Char {
    if (!skipSpace()) throw SerializationException("the text ends too early")
    return buffer[0].toInt().toChar()
}

private fun BufferedSource.token(expected: Char) {
    val c = peekToken()
    if (c != expected) throw SerializationException("'$expected' was expected, not '$c'")
    skip(1)
}

private fun BufferedSource.skipValue() {
    JsonValue(this).buffer().readAll(blackholeSink())
}

private fun <T> BufferedSource.smallValue(serializer: KSerializer<T>): T = json.decodeFromString(serializer, JsonValue(this, MAX_FIELD_HELD).buffer().readUtf8())

private fun isJsonSpace(b: Byte): Boolean = b == ' '.code.toByte() || b == '\n'.code.toByte() || b == '\r'.code.toByte() || b == '\t'.code.toByte()

/**
 * The bytes of the one JSON value [input] is at, and nothing after it: strings and brackets are followed to find its end, and what is between them is
 * for the decoder to judge. Throws [BackupRejected] when one piece would take more than about [maxHeldBytes] decoded: the value, or by [byElement] an element of the array it is.
 */
private class JsonValue(private val input: BufferedSource, private val maxHeldBytes: Long = Long.MAX_VALUE, private val byElement: Boolean = false) : Source {
    /** How many bytes were read. */
    var passed = 0L
        private set
    private var heldFrom = 0L
    private var values = 0L
    private var depth = 0
    private var inString = false
    private var escaped = false
    private var ended = false
    private val cursor = Buffer.UnsafeCursor()

    override fun read(sink: Buffer, byteCount: Long): Long {
        if (passed == 0L && !ended) input.skipSpace()
        if (ended) return -1
        if (!input.request(1)) throw SerializationException("the text ends inside a value")
        val n = input.buffer.readUnsafe(cursor).use { c ->
            c.next()
            scan(checkNotNull(c.data), c.start, if (byteCount < c.end - c.start) c.start + byteCount.toInt() else c.end)
        }
        if (n == 0) {
            if (passed == 0L) throw SerializationException("a value was expected")
            return -1
        }
        passed += n
        refuseMoreThanHeld(passed)
        sink.write(input.buffer, n.toLong())
        return n.toLong()
    }

    /** How many bytes of [data] from [start] belong to the value. */
    private fun scan(data: ByteArray, start: Int, end: Int): Int {
        var i = start
        while (i < end && !ended) {
            val b = data[i].toInt()
            when {
                escaped -> escaped = false

                inString -> inText(b)

                depth == 0 && endsScalar(b) -> {
                    ended = true
                    return i - start
                }

                else -> outsideText(b, passed + i - start)
            }
            i++
        }
        return i - start
    }

    private fun inText(b: Int) {
        if (b == '\\'.code) escaped = true
        if (b != '"'.code) return
        inString = false
        ended = depth == 0
    }

    private fun outsideText(b: Int, at: Long) {
        when (b) {
            '"'.code -> inString = true

            '['.code, '{'.code -> {
                depth++
                if (byElement && depth == 1) heldFrom = at + 1 else values++
            }

            ']'.code, '}'.code -> {
                depth--
                ended = depth == 0
            }

            ','.code -> if (byElement && depth == 1) {
                refuseMoreThanHeld(at)
                heldFrom = at
                values = 0
            } else {
                values++
            }
        }
    }

    private fun refuseMoreThanHeld(at: Long) {
        if ((at - heldFrom) * HELD_PER_BYTE + values * HELD_PER_VALUE > maxHeldBytes) throw BackupRejected("Backup is too large")
    }

    private fun endsScalar(b: Int) = b == ','.code || b == ']'.code || b == '}'.code || isJsonSpace(b.toByte())

    override fun timeout(): Timeout = input.timeout()

    override fun close() = Unit
}

/** Reads [bytes] without a copy of them. */
private class BytesSource(private val bytes: ByteArray) : Source {
    private var at = 0

    override fun read(sink: Buffer, byteCount: Long): Long {
        if (at == bytes.size) return -1
        val n = minOf(byteCount, COPY_BYTES, (bytes.size - at).toLong()).toInt()
        sink.write(bytes, at, n)
        at += n
        return n.toLong()
    }

    override fun timeout(): Timeout = Timeout.NONE

    override fun close() = Unit
}

// why: the JSON streams into gzip, so a big library never sits in memory as one string; the cap still refuses what a restore would
private class LimitedSink(private val delegate: Sink, private val maxBytes: Int) : Sink by delegate {
    private var written = 0L

    override fun write(source: Buffer, byteCount: Long) {
        written += byteCount
        if (written > maxBytes) throw BackupRejected("Backup is too large")
        delegate.write(source, byteCount)
    }
}

// why: the inflated JSON is counted as it streams, so a bomb is refused at the cap without ever being held whole
private class CappedSource(delegate: Source, private val maxBytes: Int) : ForwardingSource(delegate) {
    private var total = 0L

    override fun read(sink: Buffer, byteCount: Long): Long {
        val n = super.read(sink, byteCount)
        if (n > 0) {
            total += n
            if (total > maxBytes) throw BackupRejected("Backup is too large")
        }
        return n
    }
}
