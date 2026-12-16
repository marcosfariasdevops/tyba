package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert

/** One cached text of an item in one language (ADR 0025): the title and optional description the source sent or translated. */
@Entity(tableName = "text_variants", primaryKeys = ["source", "itemId", "language"])
public data class TextVariant(
    /** The same source key as [FeedItem.source]: the extension id or `extensionId#sourceId`. */
    val source: String,
    val itemId: String,
    val language: String,
    val title: String,
    val description: String? = null,
    val fetchedAt: Long,
)

@Dao
public interface TextVariantDao {
    /** The cached variant of [itemId] in [language], or null when it was never fetched. */
    @Query("SELECT * FROM text_variants WHERE source = :source AND itemId = :itemId AND language = :language")
    public suspend fun get(source: String, itemId: String, language: String): TextVariant?

    /** The cached variant of [itemId] in [language], or null when it was never fetched. */
    @Query("SELECT * FROM text_variants WHERE source = :source AND itemId = :itemId AND language = :language")
    public suspend fun lookup(source: String, itemId: String, language: String): TextVariant?

    @Upsert public suspend fun upsert(variant: TextVariant)

    /** Same as [upsert], named like the other cache DAOs. */
    @Upsert public suspend fun put(variant: TextVariant)

    @Query("DELETE FROM text_variants WHERE fetchedAt < :before")
    public suspend fun deleteFetchedBefore(before: Long)
}
