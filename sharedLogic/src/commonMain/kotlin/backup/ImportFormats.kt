package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import okio.Buffer
import okio.GzipSource
import okio.IOException
import okio.buffer
import okio.use

/**
 * The file format of another app. It only says whether a file is its own and what the file holds; detection, limits, mapping links to
 * extensions, merging and the report are the pipeline's ([ForeignImports]). A new format is one object here, one line in [importFormats] and,
 * for an app not listed yet, one [ForeignApp].
 */
internal interface ImportFormat {
    val app: ForeignApp

    /** The name endings, in lower case, of the files this format is tried on when no format knows the content. */
    val endings: List<String>

    /** Whether [file] is of this format, by its content alone. */
    fun recognises(file: ImportFile): Boolean

    /** Everything in [file] that the app has a place for; what it does not know is passed over. IllegalArgumentException when it is not of this format. */
    fun read(file: ImportFile): ForeignLibrary
}

/** In the order they are asked, so a format whose content looks like another's comes before it. */
internal val importFormats: List<ImportFormat> = listOf(OpmlFormat, TakeoutFormat, NewPipeFormat, FreeTubeFormat)

/** What the file [name] holds, read by the format that knows its content, else by the one its name says; null when neither finds one. */
internal fun readForeignFile(name: String, bytes: ByteArray): Pair<ForeignApp, ForeignLibrary>? = ImportFile(bytes).use { file ->
    val lower = name.lowercase()
    val format = importFormats.firstOrNull { it.recognises(file) } ?: importFormats.firstOrNull { f -> f.endings.any { lower.endsWith(it) } }
    format?.let { it.app to it.read(file) }
}

private object OpmlFormat : ImportFormat {
    override val app: ForeignApp = ForeignApp.OPML
    override val endings: List<String> = listOf(".opml", ".xml")
    override fun recognises(file: ImportFile): Boolean = file.head.contains("<opml", ignoreCase = true)
    override fun read(file: ImportFile): ForeignLibrary = parseOpmlImport(file.text()).toForeign()
}

private object TakeoutFormat : ImportFormat {
    override val app: ForeignApp = ForeignApp.TAKEOUT
    override val endings: List<String> = listOf(".csv")

    // why: Google translates the header, so an address in the second column tells the file
    override fun recognises(file: ImportFile): Boolean = file.head.startsWith("Channel Id,", ignoreCase = true) || channelRow.containsMatchIn(file.head)
    override fun read(file: ImportFile): ForeignLibrary = parseTakeout(file.text()).toForeign()

    private val channelRow = Regex("""\n[A-Za-z0-9_-]+,https?://(?:www\.)?youtube\.com/channel/""")
}

private object NewPipeFormat : ImportFormat {
    override val app: ForeignApp = ForeignApp.NEWPIPE
    override val endings: List<String> = listOf(".zip")
    override fun recognises(file: ImportFile): Boolean = NEWPIPE_DB in file.entries || (file.head.startsWith("{") && ("\"app_version\"" in file.head || "\"service_id\"" in file.head))
    override fun read(file: ImportFile): ForeignLibrary = (if (file.isZip) file.database(NEWPIPE_DB, ::readNewPipe) else parseNewPipeJson(file.text())).toForeign()
}

private object FreeTubeFormat : ImportFormat {
    override val app: ForeignApp = ForeignApp.FREETUBE
    override val endings: List<String> = listOf(".json", ".db")
    override fun recognises(file: ImportFile): Boolean = file.head.startsWith("{") && ("\"_id\"" in file.head || "\"channelId\"" in file.head || profile.containsMatchIn(file.head))
    override fun read(file: ImportFile): ForeignLibrary = parseFreeTube(file.text()).toForeign()

    // why: a profile names its "_id" after its channels, which can be past the head
    private val profile = Regex(""""subscriptions"\s*:\s*\[\s*\{\s*"id"""")
}

private const val GZIP_HEAD_BYTES = 8 * 1024

/** The first byte that gzip [bytes] unpack to; null when they are not gzip. */
private fun firstUnpackedByte(bytes: ByteArray): Byte? {
    if (bytes.size < 2 || bytes[0] != 0x1f.toByte() || bytes[1] != 0x8b.toByte()) return null
    return try {
        GzipSource(Buffer().write(bytes, 0, minOf(bytes.size, GZIP_HEAD_BYTES))).buffer().use { if (it.request(1)) it.readByte() else null }
    } catch (ignored: IOException) {
        null
    }
}

/** Whether [bytes] are a Tyba backup that is not encrypted: gzip JSON. */
internal fun looksLikeTybaBackup(bytes: ByteArray): Boolean = firstUnpackedByte(bytes) == '{'.code.toByte()

/** Whether [bytes] are a Mihon backup under any name: a gzip protobuf that starts with a manga (field 1) or a category (field 2). */
internal fun looksLikeMihonBackup(bytes: ByteArray): Boolean = firstUnpackedByte(bytes).let { it == 0x0a.toByte() || it == 0x12.toByte() }
