package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Entity

/** Where an [ExternalId] came from (ADR 0072). */
public enum class ExternalIdOrigin { URL, EXTENSION, USER, SERVICE }

/** An id of a local thing ([localKey]) in another catalogue ([scheme]), such as a series' id on a tracker (ADR 0072). */
@Entity(tableName = "external_ids", primaryKeys = ["localKey", "scheme"])
public data class ExternalId(
    val localKey: String,
    val scheme: String,
    val id: String,
    val origin: ExternalIdOrigin,
    val confirmed: Boolean,
    val updatedAtMillis: Long,
)
