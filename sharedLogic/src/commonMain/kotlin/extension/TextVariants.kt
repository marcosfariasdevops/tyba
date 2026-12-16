package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert

/** One cached text of an item in one language (ADR 0025): the title and optional description the source sent or translated. */
@Entity(tableName = "text_variants", primaryKeys = ["source", "itemId", "language"])
public data class TextVariant(
    /** The same source key as `FeedItem.source`: the extension id or `extensionId#sourceId`. */
    val source: String,
    val itemId: String,
    val language: String,
    val title: String,
    val description: String? = null,
    val fetchedAtMillis: Long,
)

@Dao
public interface TextVariantDao {
    /** The cached variant of [itemId] in [language], or null when it was never fetched. */
    @Query("SELECT * FROM text_variants WHERE source = :source AND itemId = :itemId AND language = :language")
    public suspend fun get(source: String, itemId: String, language: String): TextVariant?

    /** Every cached variant of [itemId] on [source], in one query. */
    @Query("SELECT * FROM text_variants WHERE source = :source AND itemId = :itemId")
    public suspend fun forItem(source: String, itemId: String): List<TextVariant>

    @Upsert public suspend fun upsert(variant: TextVariant)

    @Upsert public suspend fun upsertAll(variants: List<TextVariant>)

    @Query("DELETE FROM text_variants WHERE fetchedAtMillis < :before")
    public suspend fun deleteFetchedBefore(before: Long)
}
