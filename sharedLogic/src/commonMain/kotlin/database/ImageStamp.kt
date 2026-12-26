package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

/**
 * What names one stored image without its bytes: the work or item [id] of [source] it is for and when it was stored. A query that watches a
 * whole table of images reads this, so a list of them holds none in memory (docs/library.md).
 */
public class ImageStamp(
    public val source: String,
    public val id: String,
    public val updatedAtMillis: Long,
)
