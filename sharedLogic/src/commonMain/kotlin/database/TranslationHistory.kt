package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import kotlinx.coroutines.flow.Flow

/**
 * One translation and what made it. Attribution is a snapshot: [provider] is the name the provider had, [providerId] tells it apart from another of that name, and
 * [credentialVersion] identifies a credential without storing its secret.
 */
@Entity(tableName = "translation_history")
public data class TranslationHistory(
    @PrimaryKey val id: String,
    val source: String,
    val workId: String,
    val workKind: String,
    val field: String,
    val titleReference: String,
    val sourceText: String,
    val sourceLanguage: String,
    val targetLanguage: String,
    val createdAtMillis: Long,
    val provider: String,
    val model: String,
    val credentialAlias: String?,
    val credentialVersion: String?,
    val result: String,
    val providerId: String,
    /** What a page needs to show the work and to open it; null where the text was translated without it. */
    val workType: ContentType? = null,
    val workCover: String? = null,
    val workUrl: String? = null,
    /** The work's age rating, so SFW mode and the age limit cover its row as they cover the work. */
    val contentRating: ContentRating? = null,
    /** The series, section and number when the work is an entry of one, an episode or a chapter. Opened without it, it has no next one and drops out of its series in the watch history. */
    @ColumnInfo(name = "episode") val entry: EntryRef? = null,
    /** Who made the work. What is opened from here writes its watch history anew, which would lose its channel without them. */
    val creatorId: String? = null,
    val creatorName: String? = null,
) {
    init {
        require(
            (credentialAlias == null && credentialVersion == null) ||
                (!credentialAlias.isNullOrBlank() && !credentialVersion.isNullOrBlank()),
        ) { "A credential snapshot must include both its alias and its version" }
    }
}

@Entity(
    tableName = "translation_cache",
    foreignKeys = [ForeignKey(entity = TranslationHistory::class, parentColumns = ["id"], childColumns = ["historyId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("historyId")],
)
public data class TranslationCache(@PrimaryKey val cacheKey: String, val historyId: String)

@Dao
public interface TranslationHistoryDao {
    /** Adds [entry], or puts it in the place of the one with its id, as subtitles do whose translation goes on. */
    @Upsert public suspend fun put(entry: TranslationHistory)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun putCache(entry: TranslationCache)

    /** Commit a new generation and its current cache mapping together. Cache reads never create history. */
    @Transaction
    public suspend fun record(entry: TranslationHistory, cacheKey: String) {
        put(entry)
        putCache(TranslationCache(cacheKey, entry.id))
    }

    @Query("SELECT h.* FROM translation_history h INNER JOIN translation_cache c ON c.historyId = h.id WHERE c.cacheKey = :cacheKey")
    public suspend fun cached(cacheKey: String): TranslationHistory?

    /** The filters of [page]; one that is null, false or true for [anyType] lets everything through. [series] is whether to keep whole series and their entries, or only the rest. [titlePattern], the `caseGlob` of what is searched, is matched against the name of the work and both texts of a title. */
    @Query("SELECT * FROM translation_history WHERE $HISTORY_FILTER ORDER BY CASE WHEN :oldestFirst THEN createdAtMillis ELSE -createdAtMillis END, id DESC LIMIT :limit OFFSET :offset")
    public suspend fun page(
        providerId: String? = null,
        field: String? = null,
        model: String? = null,
        credentialAlias: String? = null,
        keyless: Boolean = false,
        titlePattern: String? = null,
        series: Boolean? = null,
        anyType: Boolean = true,
        types: List<String> = emptyList(),
        afterMillis: Long? = null,
        beforeMillis: Long? = null,
        oldestFirst: Boolean = false,
        limit: Int,
        offset: Int,
    ): List<TranslationHistory>

    /** How many entries [page] finds in all. */
    @Query("SELECT COUNT(*) FROM translation_history WHERE $HISTORY_FILTER")
    public suspend fun count(
        providerId: String? = null,
        field: String? = null,
        model: String? = null,
        credentialAlias: String? = null,
        keyless: Boolean = false,
        titlePattern: String? = null,
        series: Boolean? = null,
        anyType: Boolean = true,
        types: List<String> = emptyList(),
        afterMillis: Long? = null,
        beforeMillis: Long? = null,
    ): Int

    /** How many entries there are, again after each change of the table. */
    @Query("SELECT COUNT(*) FROM translation_history")
    public fun total(): Flow<Int>

    // why: SQLite counts characters of text and bytes of a blob
    @Query(
        "SELECT (SELECT COUNT(*) FROM translation_history) AS count, (SELECT MAX(createdAtMillis) FROM translation_history) AS lastAtMillis, " +
            "(SELECT COALESCE(SUM(length(CAST(h.sourceText AS BLOB)) + length(CAST(h.result AS BLOB))), 0) FROM translation_history h WHERE h.id IN (SELECT historyId FROM translation_cache)) AS savedBytes",
    )
    public fun summary(): Flow<HistorySummary>

    @Query("SELECT * FROM translation_history WHERE id = :id")
    public suspend fun byId(id: String): TranslationHistory?

    @Query("SELECT * FROM translation_history WHERE id = :id")
    public fun observe(id: String): Flow<TranslationHistory?>

    // why: with one MAX in the query SQLite takes the other columns from its row, so a provider goes by the last name it had
    @Query("SELECT providerId AS id, provider AS name FROM translation_history GROUP BY providerId HAVING MAX(createdAtMillis) IS NOT NULL ORDER BY name, id")
    public suspend fun providers(): List<HistoryProvider>

    @Query("SELECT DISTINCT workKind, workType, episode IS NOT NULL AS isEntry FROM translation_history WHERE workType IS NOT NULL")
    public suspend fun works(): List<HistoryWork>

    @Query("SELECT DISTINCT model FROM translation_history ORDER BY model")
    public suspend fun models(): List<String>

    @Query("SELECT DISTINCT credentialAlias FROM translation_history WHERE credentialAlias IS NOT NULL ORDER BY credentialAlias")
    public suspend fun credentialAliases(): List<String>

    @Query("DELETE FROM translation_history WHERE id = :id")
    public suspend fun delete(id: String)

    /** Deletes the entries made before [millis], with their saved text. */
    @Query("DELETE FROM translation_history WHERE createdAtMillis < :millis")
    public suspend fun deleteBefore(millis: Long)

    @Query("DELETE FROM translation_history")
    public suspend fun clear()

    /** Forgets every saved text; the entries stay. */
    @Query("DELETE FROM translation_cache")
    public suspend fun clearCache()
}

/** A provider with entries in the history, by the last name it had. */
public data class HistoryProvider(val id: String, val name: String)

/** A kind and type of work with translations in the history; [isEntry] is whether it is an entry of a series. */
public data class HistoryWork(val workKind: String, val workType: ContentType, val isEntry: Boolean = false)

/** [count] translations with the last one at [lastAtMillis], and [savedBytes] of text that shows again without a request. */
public data class HistorySummary(val count: Int = 0, val lastAtMillis: Long? = null, val savedBytes: Long = 0)

/**
 * The requests sent on one [day] (`2026-05-18`) with one [model] of a provider, failed ones and tests included. [model] is the one asked for, by its name for people, since a failed request names no
 * other, while [TranslationHistory.model] is the one that answered. The tests of a draft that is not saved go by a [providerId] that no saved provider has.
 */
@Entity(tableName = "translation_usage", primaryKeys = ["day", "providerId", "model"])
public data class UsageDay(val day: String, val providerId: String, val provider: String, val model: String, val requests: Int)

/** The [requests] to one [model] of a provider over some days. */
public data class ProviderUsage(val providerId: String, val provider: String, val model: String, val requests: Int)

@Dao
public interface TranslationUsageDao {
    /** Counts one more request; the provider's name is the one it has now. */
    @Query(
        "INSERT INTO translation_usage (day, providerId, provider, model, requests) VALUES (:day, :providerId, :provider, :model, 1) " +
            "ON CONFLICT(day, providerId, model) DO UPDATE SET requests = requests + 1, provider = excluded.provider",
    )
    public suspend fun count(day: String, providerId: String, provider: String, model: String)

    /** The requests from [day] on, by provider and model, the most used first. */
    // why: with one MAX in the query SQLite takes the name from its row, so a provider goes by the last name it had
    @Query("SELECT providerId, provider, model, SUM(requests) AS requests FROM translation_usage WHERE day >= :day GROUP BY providerId, model HAVING MAX(day) IS NOT NULL ORDER BY requests DESC, provider, model")
    public fun since(day: String): Flow<List<ProviderUsage>>

    /** Counts the requests of the provider [from], which has no more of them than its tests before it was saved, under its new id. */
    @Query("UPDATE translation_usage SET providerId = :to, provider = :provider WHERE providerId = :from")
    public suspend fun move(from: String, to: String, provider: String)

    @Query("DELETE FROM translation_usage WHERE day < :day")
    public suspend fun deleteBefore(day: String)
}

private const val HISTORY_FILTER = "(:providerId IS NULL OR providerId = :providerId) AND (:field IS NULL OR field = :field) AND (:model IS NULL OR model = :model) " +
    "AND (:credentialAlias IS NULL OR credentialAlias = :credentialAlias) AND (NOT :keyless OR credentialAlias IS NULL) " +
    "AND (:titlePattern IS NULL OR titleReference GLOB :titlePattern " +
    "OR (field = 'title' AND (sourceText GLOB :titlePattern OR result GLOB :titlePattern))) " +
    "AND (:series IS NULL OR (workKind = 'series' OR episode IS NOT NULL) = :series) AND (:anyType OR workType IN (:types)) " +
    "AND (:afterMillis IS NULL OR createdAtMillis >= :afterMillis) AND (:beforeMillis IS NULL OR createdAtMillis <= :beforeMillis)"
