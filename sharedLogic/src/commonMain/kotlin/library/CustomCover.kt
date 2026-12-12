package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * An image the user chose to stand for a work instead of the source's poster (docs/library.md), keyed like a subscription: [source] and the
 * work's id there. Device only: not in backups or sync.
 */
@Entity(tableName = "custom_covers", primaryKeys = ["source", "refId"])
public class CustomCover(
    public val source: String,
    public val refId: String,
    public val image: ByteArray,
    public val updatedAtMillis: Long,
)

@Dao
public interface CustomCoverDao {
    @Query("SELECT * FROM custom_covers WHERE source = :source AND refId = :refId")
    public fun observe(source: String, refId: String): Flow<CustomCover?>

    @Query("SELECT * FROM custom_covers")
    public fun observeAll(): Flow<List<CustomCover>>

    @Upsert public suspend fun upsert(cover: CustomCover)

    @Query("DELETE FROM custom_covers WHERE source = :source AND refId = :refId")
    public suspend fun delete(source: String, refId: String)
}

/** The largest image a cover may be; a phone photo fits, a raw scan does not. */
public const val CUSTOM_COVER_MAX_BYTES: Int = 10 * 1024 * 1024

/** Why an image cannot become a cover. */
public class CoverRejected(public val reason: Reason) : Exception(reason.name) {
    public enum class Reason { NOT_AN_IMAGE, TOO_LARGE }
}

/** PNG, JPEG, WebP or GIF, by their first bytes. */
internal fun looksLikeImage(b: ByteArray): Boolean {
    fun at(i: Int, vararg v: Int) = b.size >= i + v.size && v.indices.all { b[i + it].toInt() and 0xFF == v[it] }
    return at(0, 0x89, 0x50, 0x4E, 0x47) || at(0, 0xFF, 0xD8, 0xFF) || (at(0, 0x52, 0x49, 0x46, 0x46) && at(8, 0x57, 0x45, 0x42, 0x50)) || at(0, 0x47, 0x49, 0x46, 0x38)
}

/** The image the user chose for work [refId] on [source], or null to show the source's own. */
public fun Library.customCover(source: String, refId: String): Flow<ByteArray?> = db.customCovers().observe(source, refId).map { it?.image }

/** Every custom cover, by source and work id, for lists that show many works. */
public fun Library.customCovers(): Flow<Map<Pair<String, String>, ByteArray>> = db.customCovers().observeAll().map { l -> l.associate { (it.source to it.refId) to it.image } }

/** Makes [image] the cover of work [refId] on [source]; throws [CoverRejected] for a file that is no image or is too large. */
public suspend fun Library.setCustomCover(source: String, refId: String, image: ByteArray) {
    if (image.size > CUSTOM_COVER_MAX_BYTES) throw CoverRejected(CoverRejected.Reason.TOO_LARGE)
    if (!looksLikeImage(image)) throw CoverRejected(CoverRejected.Reason.NOT_AN_IMAGE)
    db.customCovers().upsert(CustomCover(source, refId, image, clock()))
}

/** Goes back to the source's poster for work [refId] on [source]. */
public suspend fun Library.resetCustomCover(source: String, refId: String): Unit = db.customCovers().delete(source, refId)
