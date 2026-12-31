package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.linkDomain

/**
 * Imports of other apps' files (docs/backup.md): [open] says what a picked file is and what it holds, and [apply] merges the kinds the user
 * ticked. Every format goes through it, so a screen knows no format and a format ([ImportFormat]) no table.
 */
public interface ForeignImports {
    /**
     * Reads [bytes], a file of any kind called [name], and writes nothing. Its content says what it is; only content that no format knows
     * goes by the name's ending. Never throws for a bad file.
     */
    public suspend fun open(name: String, bytes: ByteArray): OpenedImport

    /**
     * Merges the [kinds] of [preview] into the library: what is there stays, so the same file twice changes nothing the second time. What the
     * installed extensions could not place is in [ForeignReport.skipped]; the same call brings it in once one that knows it is installed.
     */
    public suspend fun apply(preview: ForeignPreview, kinds: Set<ForeignKind> = preview.counts.keys): ForeignReport
}

/** An app or export service whose files are read; [label] is its own name, the same in every language. */
public enum class ForeignApp(public val label: String) {
    OPML("OPML"),
    TAKEOUT("YouTube Takeout"),
    NEWPIPE("NewPipe"),
    FREETUBE("FreeTube"),
    LIBRETUBE("LibreTube"),
    ANTENNAPOD("AntennaPod"),
    MIHON("Mihon"),
    ANIYOMI("Aniyomi"),
    KOTATSU("Kotatsu"),
    MYANIMELIST("MyAnimeList"),
    ANILIST("AniList"),
}

/** What the user can tick in a preview. The groups of a file come with its subscriptions. */
public enum class ForeignKind(internal val targets: Set<UrlKind>) {
    SUBSCRIPTIONS(setOf(UrlKind.CREATOR, UrlKind.SERIES)),
    PLAYLISTS(setOf(UrlKind.ITEM)),
    HISTORY(setOf(UrlKind.ITEM)),
    PROGRESS(setOf(UrlKind.ITEM)),
    QUEUE(setOf(UrlKind.ITEM)),

    /** The series and films of the user's lists. */
    SERIES(emptySet()),

    /** The comics and books of the user's lists. */
    COMICS(emptySet()),
}

/** What a picked file turned out to be, from [ForeignImports.open]. */
public sealed interface OpenedImport {
    /** Another app's file, read and waiting for the user's picks. */
    public data class Ready(val preview: ForeignPreview) : OpenedImport

    /** A backup of Mihon, Aniyomi or Kotatsu, whose works have a mapping step of their own ([BackupRepository.importMihon]). */
    public data class Mihon(val preview: MihonPreview) : OpenedImport

    /** A backup of this app: [BackupRepository.openFile] restores it. */
    public data object OwnBackup : OpenedImport

    /** A file of a known kind that could not be read; [reason] is shown to the user. */
    public data class Rejected(val reason: String) : OpenedImport

    /** Not a file of an app this one reads. */
    public data object Unknown : OpenedImport
}

/** A site that no installed extension serves, and how many [entries] of a file wait for one that does. */
public data class NeededSource(val host: String, val entries: Int)

/** A read file of [app], or the lists of the user named [account] there, waiting for the user's picks; nothing is written. */
public class ForeignPreview internal constructor(
    public val app: ForeignApp,
    internal val library: ForeignLibrary,
    unserved: Set<String> = emptySet(),
    /** The user name of the account it was read from; null for a file. */
    public val account: String? = null,
) {
    /** How many entries of each kind the file has: channels, playlist items and bookmarked playlists, or items watched or queued. A kind it has nothing of is left out. */
    public val counts: Map<ForeignKind, Int> = ForeignKind.entries.associateWith { library.entries(it).size }.filterValues { it > 0 }

    /** How many groups come with the subscriptions. */
    public val groups: Int = library.groups.size

    /** How many playlists hold the entries of [ForeignKind.PLAYLISTS]. */
    public val playlists: Int = library.playlists.size + library.bookmarks.size

    /** Rows of the file with nothing to go by; no extension changes that. */
    public val unreadable: Int = library.unreadable

    private val waiting: Map<ForeignKind, List<String>> = (counts.keys - WORK_KINDS).associateWith { kind ->
        library.entries(kind).filter { it.link.claim == null }.mapNotNull { linkDomain(it.link.url) }.filter { it in unserved }
    }

    /** The sites of [kinds] that no extension installed when the file was opened serves, the one with most entries first. */
    public fun needs(kinds: Set<ForeignKind> = counts.keys): List<NeededSource> = neededSources(kinds.flatMap { waiting[it].orEmpty() })
}

/**
 * How the entries of one kind ended: [imported] are new here, [merged] were here already, [skipped] are in [ForeignReport.skipped] and [toLink]
 * are new in Library › To link.
 */
public data class KindCount(val imported: Int = 0, val merged: Int = 0, val skipped: Int = 0, val toLink: Int = 0)

/** Why an entry was not imported. */
public enum class SkipReason {
    /** No installed extension serves its site ([ForeignReport.needs]). */
    NO_SOURCE,

    /** An installed extension serves its site but does not know the link. */
    NOT_RECOGNISED,

    /** The extension failed on the link; another try may work. */
    FAILED,

    /** The user has the item in the opposite of Liked and Disliked, which stays. */
    KEPT_HERE,
}

/** An entry that was not imported, by its [title] and [url] in the other app. */
public data class SkippedImport(val kind: ForeignKind, val title: String, val url: String, val reason: SkipReason)

/**
 * What an import did. [counts]: for each imported kind, adding up to its count in the preview. [playlists] and [groups]: how many were made or
 * added to. [unreadable]: as in the preview.
 */
public data class ForeignReport(
    val counts: Map<ForeignKind, KindCount>,
    val playlists: Int,
    val groups: Int,
    val skipped: List<SkippedImport>,
    val unreadable: Int,
) {
    /** The sites that need an extension before [skipped] can come in, the one with most entries first. */
    val needs: List<NeededSource> get() = neededSources(skipped.filter { it.reason == SkipReason.NO_SOURCE }.mapNotNull { linkDomain(it.url) })

    /** How many works wait for a source now. */
    val toLink: Int get() = counts.values.sumOf { it.toLink }
}

private fun neededSources(hosts: List<String>): List<NeededSource> = hosts.groupingBy { it }.eachCount().map { (host, n) -> NeededSource(host, n) }.sortedByDescending { it.entries }
