package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import kotlinx.coroutines.flow.Flow

/** What kind of volume a [Volume] is. */
public enum class VolumeKind { SOURCE, NUMBERED, BLOCK, CUSTOM, LOOSE }

/** One volume on a comic's shelf. [itemIds] are its chapters' item ids in list order (empty for SOURCE: its chapters are paged per section). */
public data class Volume(val id: String, val kind: VolumeKind, val title: String?, val number: Int?, val itemIds: List<String>)

/** A volume the user made (docs/library.md), keyed by [source], [seriesId] and [id]. */
@Entity(tableName = "custom_volumes", primaryKeys = ["source", "seriesId", "id"])
public data class CustomVolume(
    val source: String,
    val seriesId: String,
    val id: String,
    val title: String,
    val position: Int,
    val fromNumber: Double? = null,
    val toNumber: Double? = null,
    /** Chapters moved here by hand; they win over any range. */
    val itemIds: List<String> = emptyList(),
    val updatedAtMillis: Long = 0,
)

@Dao
public interface CustomVolumeDao {
    @Query("SELECT * FROM custom_volumes WHERE source = :source AND seriesId = :seriesId ORDER BY position")
    public fun observe(source: String, seriesId: String): Flow<List<CustomVolume>>

    @Query("SELECT * FROM custom_volumes WHERE source = :source AND seriesId = :seriesId ORDER BY position")
    public suspend fun list(source: String, seriesId: String): List<CustomVolume>

    @Query("SELECT * FROM custom_volumes")
    public suspend fun listAll(): List<CustomVolume>

    @Upsert public suspend fun upsert(volume: CustomVolume)

    @Upsert public suspend fun upsertAll(volumes: List<CustomVolume>)

    @Query("DELETE FROM custom_volumes WHERE source = :source AND seriesId = :seriesId AND id = :id")
    public suspend fun delete(source: String, seriesId: String, id: String)

    @Query("DELETE FROM custom_volumes WHERE source = :source AND seriesId = :seriesId")
    public suspend fun deleteSeries(source: String, seriesId: String)

    @Query("DELETE FROM custom_volumes")
    public suspend fun deleteAll()
}

/** The block size pref: chapters per volume when the source has no volumes. */
public val VolumeBlockPref: Pref<Int> = Pref("reader.volumeBlock", PrefScope.SYNCED, 10, Int::toString) { it.toIntOrNull()?.takeIf { n -> n in GroupSizeRange } }

/** The block size pref of a video series (docs/library.md): episodes per season when the source has no seasons. */
public val EpisodeBlockPref: Pref<Int> = Pref("series.episodeBlock", PrefScope.SYNCED, 12, Int::toString) { it.toIntOrNull()?.takeIf { n -> n in GroupSizeRange } }

/** The sizes a group of entries can take, presets or custom (ADR 0019). */
public val GroupSizeRange: IntRange = 5..100

/** The preset chapters per group (ADR 0019). */
public val ChapterBlockPresets: List<Int> = listOf(10, 15, 20)

/** The preset episodes per group (ADR 0019): the usual season lengths. */
public val EpisodeBlockPresets: List<Int> = listOf(12, 13, 24, 26)

/** The presets of a series of [type]: chapters for a comic, episodes otherwise, like [blockPrefOf]. */
public fun blockPresetsOf(type: ContentType): List<Int> = if (type == ContentType.COMIC) ChapterBlockPresets else EpisodeBlockPresets

/** The block size pref of a series of [type]: chapters per volume for a comic, episodes per season otherwise. */
public fun blockPrefOf(type: ContentType): Pref<Int> = if (type == ContentType.COMIC) VolumeBlockPref else EpisodeBlockPref

/**
 * The volumes of a comic (ADR 0019). The user's own volumes win; then, when [forceBlocks] is set and there are chapters, blocks of [blockSize] by chapter number whatever
 * the source sends; then the source's sections as they are when there are several (docs/library.md, [sourceVolumes]), else one volume per section number the chapters carry,
 * else blocks of [blockSize] entries; the translations of one entry stay together (ADR 0019).
 */
public fun volumesOf(sections: List<Section>, chapters: List<Item>, custom: List<CustomVolume>, blockSize: Int, forceBlocks: Boolean = false): List<Volume> {
    val forced = forceBlocks && custom.isEmpty() && chapters.isNotEmpty()
    if (sections.size > 1 && custom.isEmpty() && !forced) return sourceVolumes(sections)
    if (custom.isNotEmpty()) {
        val ordered = custom.sortedBy { it.position }
        val owned = ordered.map { it.itemIds.toSet() }
        val buckets = List(ordered.size) { mutableListOf<String>() }
        val loose = mutableListOf<String>()
        for (c in chapters) {
            val byId = owned.indexOfFirst { c.id in it }
            val at = if (byId >= 0) {
                byId
            } else {
                c.entry?.number?.let { n ->
                    ordered.indexOfFirst { v -> (v.fromNumber != null || v.toNumber != null) && (v.fromNumber == null || n >= v.fromNumber) && (v.toNumber == null || n <= v.toNumber) }
                } ?: -1
            }
            if (at >= 0) buckets[at] += c.id else loose += c.id
        }
        val out = ordered.mapIndexed { i, v -> Volume("custom:" + v.id, VolumeKind.CUSTOM, v.title, i + 1, buckets[i]) }
        return if (loose.isEmpty()) out else out + Volume("loose", VolumeKind.LOOSE, null, null, loose)
    }
    if (chapters.isEmpty()) return emptyList()
    if (!forced && chapters.any { it.entry?.section != null }) {
        val numbers = chapters.mapNotNull { it.entry?.section }.distinct().sorted()
        val out = numbers.map { n -> Volume("volume:$n", VolumeKind.NUMBERED, null, n, chapters.filter { it.entry?.section == n }.map { it.id }) }
        val loose = chapters.filter { it.entry?.section == null }.map { it.id }
        return if (loose.isEmpty()) out else out + Volume("loose", VolumeKind.LOOSE, null, null, loose)
    }
    val sorted = chapters.sortedWith(compareBy(nullsLast()) { it.entry?.number })
    val entries = ArrayList<MutableList<Item>>()
    var lastKey: String? = null
    for (c in sorted) {
        val key = c.entry?.number?.let { "entry:${c.entry?.sectionId}:$it" }
        if (key != null && key == lastKey) entries.last() += c else entries += mutableListOf(c)
        lastKey = key
    }
    return entries.chunked(blockSize.coerceAtLeast(1)).mapIndexed { i, c -> Volume("block:${i + 1}", VolumeKind.BLOCK, null, i + 1, c.flatMap { g -> g.map { it.id } }) }
}

/** The source's sections as they are (docs/library.md): one SOURCE volume per section, with no item ids (its chapters are paged per section). */
public fun sourceVolumes(sections: List<Section>): List<Volume> = sections.map { Volume(it.id, VolumeKind.SOURCE, it.title.ifBlank { null }, it.number, emptyList()) }
