package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction

/** Attribution is a snapshot; credentialVersion identifies a credential without storing its secret. */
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
    @Insert public suspend fun insert(entry: TranslationHistory)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun putCache(entry: TranslationCache)

    /** Commit a new generation and its current cache mapping together. Cache reads never create history. */
    @Transaction
    public suspend fun record(entry: TranslationHistory, cacheKey: String) {
        insert(entry)
        putCache(TranslationCache(cacheKey, entry.id))
    }

    @Query("SELECT h.* FROM translation_history h INNER JOIN translation_cache c ON c.historyId = h.id WHERE c.cacheKey = :cacheKey")
    public suspend fun cached(cacheKey: String): TranslationHistory?

    @Query(
        "SELECT * FROM translation_history WHERE (:provider IS NULL OR provider = :provider) AND (:field IS NULL OR field = :field) " +
            "AND (:sourceLanguage IS NULL OR sourceLanguage = :sourceLanguage) AND (:model IS NULL OR model = :model) " +
            "AND (:credentialAlias IS NULL OR credentialAlias = :credentialAlias) AND (:title IS NULL OR instr(lower(titleReference), lower(:title)) > 0 " +
            "OR (field = 'title' AND (instr(lower(sourceText), lower(:title)) > 0 OR instr(lower(result), lower(:title)) > 0))) " +
            "AND (:afterMillis IS NULL OR createdAtMillis >= :afterMillis) AND (:beforeMillis IS NULL OR createdAtMillis <= :beforeMillis) " +
            "ORDER BY createdAtMillis DESC, id DESC LIMIT :limit OFFSET :offset",
    )
    public suspend fun page(
        provider: String? = null,
        field: String? = null,
        sourceLanguage: String? = null,
        model: String? = null,
        credentialAlias: String? = null,
        title: String? = null,
        afterMillis: Long? = null,
        beforeMillis: Long? = null,
        limit: Int,
        offset: Int,
    ): List<TranslationHistory>

    @Query("SELECT * FROM translation_history WHERE id = :id")
    public suspend fun byId(id: String): TranslationHistory?

    @Query("SELECT DISTINCT provider FROM translation_history ORDER BY provider")
    public suspend fun providers(): List<String>

    @Query("SELECT DISTINCT model FROM translation_history ORDER BY model")
    public suspend fun models(): List<String>

    @Query("SELECT DISTINCT credentialAlias FROM translation_history WHERE credentialAlias IS NOT NULL ORDER BY credentialAlias")
    public suspend fun credentialAliases(): List<String>

    @Query("DELETE FROM translation_history WHERE id = :id")
    public suspend fun delete(id: String)

    @Query("DELETE FROM translation_history")
    public suspend fun clear()
}
