package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert

/** Whether a cached text variant belongs to an item or to a series. */
public enum class TextVariantKind { ITEM, SERIES }

/**
 * One cached text of an item or series in one language (ADR 0026): the title and optional description the source sent or translated. A row of an
 * RSS feed, with no language, holds what is remembered of its last fetch as JSON in [title] (`FeedCheck`, docs/network.md).
 */
@Entity(tableName = "text_variants", primaryKeys = ["source", "kind", "itemId", "language"])
public data class TextVariant(
    /** The same source key as `FeedItem.source`: the extension id or `extensionId#sourceId`. */
    val source: String,
    val itemId: String,
    val language: String,
    val title: String,
    val description: String? = null,
    val fetchedAtMillis: Long,
    /** Whether the variant belongs to an item or a series (ADR 0026). */
    @ColumnInfo(defaultValue = "'item'") val kind: TextVariantKind = TextVariantKind.ITEM,
)

@Dao
public interface TextVariantDao {
    /** The cached variant of [itemId] in [language], or null when it was never fetched. */
    @Query("SELECT * FROM text_variants WHERE source = :source AND kind = :kind AND itemId = :itemId AND language = :language")
    public suspend fun get(source: String, kind: TextVariantKind, itemId: String, language: String): TextVariant?

    /** Every cached variant of [itemId] on [source], in one query. */
    @Query("SELECT * FROM text_variants WHERE source = :source AND kind = :kind AND itemId = :itemId")
    public suspend fun forItem(source: String, kind: TextVariantKind, itemId: String): List<TextVariant>

    @Upsert public suspend fun upsert(variant: TextVariant)

    @Upsert public suspend fun upsertAll(variants: List<TextVariant>)

    @Query("DELETE FROM text_variants WHERE source = :source AND kind = :kind AND itemId = :itemId AND language = :language")
    public suspend fun delete(source: String, kind: TextVariantKind, itemId: String, language: String)

    @Query("DELETE FROM text_variants WHERE fetchedAtMillis < :before")
    public suspend fun deleteFetchedBefore(before: Long)
}
