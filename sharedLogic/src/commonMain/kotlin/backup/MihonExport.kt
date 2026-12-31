package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

/**
 * Why a work is not in an export for another app. Mihon: no import told a Mihon source for its extensions, or nothing tells its address there.
 * MyAnimeList: it has no id there, only an AniList one or none, or another work in the file has the same id.
 */
public enum class NotExportedReason { NO_SOURCE, NO_LINK, NO_MAL_ID, ANILIST_ONLY, SAME_MAL_ID }

/** A work an export left out, with the name of its extension. [blurred]: the content gate blurs it, so a list masks its title. */
public data class NotExported(val title: String, val source: String, val reason: NotExportedReason, val blurred: Boolean = false)

/** A Mihon backup (`.tachibk`) in [bytes], with how many [works] it has and the ones left out, but for those the content gate hides. */
public class MihonExport(public val bytes: ByteArray, public val works: Int, public val notExported: List<NotExported>)
