package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

/** A minimal protobuf writer for test fixtures: fields in the order written, repeated scalars unpacked unless [packedVarints]. */
public class ProtoWriter {
    private val out = ByteArrayOutputStream()

    private fun rawVarint(value: Long) {
        var v = value
        while (v and 0x7FL.inv() != 0L) {
            out.write(((v and 0x7F) or 0x80).toInt())
            v = v ushr 7
        }
        out.write(v.toInt())
    }

    private fun tag(field: Int, wire: Int) = rawVarint(((field shl 3) or wire).toLong())

    public fun varint(field: Int, value: Long) {
        tag(field, 0)
        rawVarint(value)
    }

    public fun bool(field: Int, value: Boolean): Unit = varint(field, if (value) 1 else 0)

    public fun float(field: Int, value: Float) {
        tag(field, 5)
        val bits = value.toRawBits()
        for (i in 0..3) out.write((bits ushr (8 * i)) and 0xFF)
    }

    public fun string(field: Int, value: String) {
        val b = value.encodeToByteArray()
        tag(field, 2)
        rawVarint(b.size.toLong())
        out.write(b)
    }

    public fun message(field: Int, build: ProtoWriter.() -> Unit) {
        val b = ProtoWriter().apply(build).bytes()
        tag(field, 2)
        rawVarint(b.size.toLong())
        out.write(b)
    }

    public fun packedVarints(field: Int, values: List<Long>) {
        val inner = ProtoWriter()
        values.forEach { inner.rawVarint(it) }
        val b = inner.bytes()
        tag(field, 2)
        rawVarint(b.size.toLong())
        out.write(b)
    }

    public fun bytes(): ByteArray = out.toByteArray()
}

/** [build] as a .tachibk file: the protobuf, gzip'd. */
public fun tachibk(build: ProtoWriter.() -> Unit): ByteArray {
    val out = ByteArrayOutputStream()
    GZIPOutputStream(out).use { it.write(ProtoWriter().apply(build).bytes()) }
    return out.toByteArray()
}

/**
 * The fixture of MihonBackupTest and the import tests.
 * Categories Reading 1, Favourites 2, Later 3; sources 1001 and 2002 (field 101) and 3003 (old field 100); repo https://repo.example.test.
 * Alpha (source 1001, categories 1 and 2, four chapters with the first two read, a MyAnimeList track), Beta (source 2002, category 3,
 * one read chapter, an AniList track), Gamma (source 3003, no chapters), Delta (source 1001, not a favorite).
 * It also holds unknown fields (104 and a manga genre, 7) a reader has to skip.
 */
public fun sampleMihonBackup(): ByteArray = tachibk {
    message(1) {
        varint(1, 1001)
        string(2, "/manga/alpha")
        string(3, "Alpha")
        string(7, "Action")
        string(9, "https://img.test/a.png")
        varint(13, 1_600_000_000_000)
        fun chapter(url: String, name: String, read: Boolean, page: Long, number: Float) = message(16) {
            string(1, url)
            string(2, name)
            if (read) bool(4, true)
            if (page > 0) varint(6, page)
            float(9, number)
        }
        chapter("/chapter/a1", "Ch. 1", true, 0, 1f)
        chapter("/chapter/a2", "Ch. 2", true, 0, 2f)
        chapter("https://www.mangasite.test/chapter/a3", "Ch. 3", false, 4, 3f)
        chapter("/chapter/a4", "Ch. 4", false, 0, 4f)
        varint(17, 1)
        varint(17, 2)
        message(18) {
            varint(1, 1)
            varint(2, 11)
            varint(9, 1)
            float(8, 8f)
            varint(10, 1_700_000_000_000)
            string(4, "https://myanimelist.net/manga/1234")
            string(5, "Alpha")
            varint(100, 1234)
        }
    }
    message(1) {
        varint(1, 2002)
        string(2, "/series/beta")
        string(3, "Beta")
        message(16) {
            string(1, "/c/b1")
            string(2, "1")
            bool(4, true)
            float(9, 1f)
        }
        varint(17, 3)
        message(18) {
            varint(1, 2)
            varint(3, 5678)
            varint(9, 5)
            float(8, 70f)
        }
    }
    message(1) {
        varint(1, 3003)
        string(2, "/g")
        string(3, "Gamma")
    }
    message(1) {
        varint(1, 1001)
        string(2, "/manga/delta")
        string(3, "Delta")
        bool(100, false)
    }
    message(2) {
        string(1, "Reading")
        varint(2, 1)
    }
    message(2) {
        string(1, "Favourites")
        varint(2, 2)
    }
    message(2) {
        string(1, "Later")
        varint(2, 3)
    }
    message(100) {
        string(1, "Gone Site")
        varint(2, 3003)
    }
    message(101) {
        string(1, "Manga Site")
        varint(2, 1001)
    }
    message(101) {
        string(1, "Other Site")
        varint(2, 2002)
    }
    message(104) {
        string(1, "ignored")
        varint(2, 9)
    }
    message(106) {
        string(1, "https://repo.example.test")
        string(2, "Example")
    }
}

/** A repo index.min.json that maps source 1001 to https://www.mangasite.test. */
public const val SAMPLE_MIHON_INDEX: String =
    """[{"name":"Manga Site","pkg":"p","sources":[{"name":"Manga Site","lang":"en","id":"1001","baseUrl":"https://www.mangasite.test"}]},{"name":"Bad","sources":[{"id":"x","baseUrl":"https://bad.test"},{"id":"77"}]}]"""
