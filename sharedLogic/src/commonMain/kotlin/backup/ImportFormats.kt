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
internal val importFormats: List<ImportFormat> = listOf(OpmlFormat, LibreTubeFormat, TakeoutFormat, NewPipeFormat, FreeTubeFormat, AntennaPodFormat, MalFormat)

/** What the file [name] holds, read by the format that knows its content, else by the one its name says; null when neither finds one. */
internal fun readForeignFile(name: String, bytes: ByteArray): Pair<ForeignApp, ForeignLibrary>? = ImportFile(ungzipped(bytes), name = name).use { file ->
    val lower = name.lowercase().removeSuffix(".gz")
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
    override fun recognises(file: ImportFile): Boolean = looksLikeTakeout(file)
    override fun read(file: ImportFile): ForeignLibrary = readTakeout(file)
}

private object NewPipeFormat : ImportFormat {
    override val app: ForeignApp = ForeignApp.NEWPIPE
    override val endings: List<String> = listOf(".zip")
    override fun recognises(file: ImportFile): Boolean = NEWPIPE_DB in file.entries || (file.head.startsWith("{") && ("\"app_version\"" in file.head || "\"service_id\"" in file.head))
    override fun read(file: ImportFile): ForeignLibrary = if (file.isZip) file.database(NEWPIPE_DB) { readNewPipe(it) } else readNewPipeJson(file.text())
}

private object FreeTubeFormat : ImportFormat {
    override val app: ForeignApp = ForeignApp.FREETUBE
    override val endings: List<String> = listOf(".json", ".db")
    override fun recognises(file: ImportFile): Boolean = looksLikeFreeTube(file)
    override fun read(file: ImportFile): ForeignLibrary = readFreeTube(file.text())
}

private object LibreTubeFormat : ImportFormat {
    override val app: ForeignApp = ForeignApp.LIBRETUBE
    override val endings: List<String> = emptyList()
    override fun recognises(file: ImportFile): Boolean = looksLikeLibreTube(file)
    override fun read(file: ImportFile): ForeignLibrary = readLibreTube(file.text())
}

private object AntennaPodFormat : ImportFormat {
    override val app: ForeignApp = ForeignApp.ANTENNAPOD
    override val endings: List<String> = emptyList()
    override fun recognises(file: ImportFile): Boolean = file.isDatabase && file.database { looksLikeAntennaPod(it) }
    override fun read(file: ImportFile): ForeignLibrary = file.database { readAntennaPod(it) }
}

private object MalFormat : ImportFormat {
    override val app: ForeignApp = ForeignApp.MYANIMELIST
    override val endings: List<String> = emptyList()
    override fun recognises(file: ImportFile): Boolean = looksLikeMal(file)
    override fun read(file: ImportFile): ForeignLibrary = readMal(file.text())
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

// why: the first field of the file, by the byte protobuf writes before it: a manga (1) or a category (2), or for an Aniyomi one an anime (3) or its category (4), or the mark of its layout (500)
private val mihonFirstBytes = byteArrayOf(0x0a, 0x12, 0x1a, 0x22, 0xa0.toByte())

/** Whether [bytes] are a Mihon or Aniyomi backup under any name: a gzip protobuf that starts with the library. */
internal fun looksLikeMihonBackup(bytes: ByteArray): Boolean = firstUnpackedByte(bytes).let { it != null && it in mihonFirstBytes }
