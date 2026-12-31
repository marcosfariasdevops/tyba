package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.normalizeFeedUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.youtubeVideoId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.ImportResult
import kotlin.coroutines.cancellation.CancellationException

internal const val BOM: String = "\uFEFF"

public data class ParsedImport(
    val subs: List<Subscription>,
    val groups: List<Pair<String, List<SubKey>>> = emptyList(),
    val skipped: Int = 0,
)

// why: a year; more would overflow as milliseconds
private const val MAX_ITEM_SECONDS = 366L * 24 * 3600
private val channelUrl = Regex("/channel/([A-Za-z0-9_-]+)")

/** The id in the address of a YouTube channel; null for any other address, a handle included. */
internal fun youtubeChannelId(url: String): String? = channelUrl.find(url)?.groupValues?.get(1)

/** The YouTube channel [id] as an app lists it. */
internal fun youtubeChannel(id: String, name: String?, avatar: String? = null): ForeignChannel = ForeignChannel(channelLink(SubKey(YOUTUBE_SOURCE, id), "https://www.youtube.com/channel/$id"), name?.ifBlank { null } ?: id, avatar)

/** The channel of an item, by its [url] and [name] there; null when the file gives neither. A channel with only a name stays a name. */
internal fun itemCreator(url: String?, name: String?): ForeignChannel? {
    val id = url?.let(::youtubeChannelId)
    return when {
        id != null -> youtubeChannel(id, name)
        name.isNullOrBlank() -> null
        else -> ForeignChannel(ForeignLink(url.orEmpty()), name)
    }
}

/** The address a YouTube video has in every format, whatever form [url] has; null when it is no address of one. */
internal fun youtubeWatchUrl(url: String): String? = youtubeVideoId(url)?.let { "https://www.youtube.com/watch?v=$it" }

/** [url], a value of an untrusted file, when it is an address a source could have. */
internal fun webAddress(url: String?): String? = url?.takeIf { it.startsWith("https://") || it.startsWith("http://") }

/** [url] without the login it may carry (`https://name:password@host`), for a file that leaves the app. */
internal fun withoutUserInfo(url: String): String {
    val start = url.indexOf("://").takeIf { it >= 0 }?.plus("://".length) ?: return url
    val end = url.indexOfAny(charArrayOf('/', '?', '#'), start).takeIf { it >= 0 } ?: url.length
    return url.substring(0, start) + url.substring(start, end).substringAfterLast('@') + url.substring(end)
}

/** A length in [seconds] from an untrusted file; null for one that is not known (0 or -1) or no length at all. */
internal fun importedSeconds(seconds: Long): Long? = seconds.takeIf { it in 1..MAX_ITEM_SECONDS }

/** The rows of a CSV [text], a line without anything in it included. */
internal fun csvRows(text: String): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    var row = emptyList<String>()
    val cell = StringBuilder()
    var quoted = false
    var i = 0
    fun endRow() {
        row += cell.toString()
        cell.clear()
        rows.add(row)
        row = emptyList()
    }
    while (i < text.length) {
        val c = text[i]
        when {
            quoted && c == '"' && text.getOrNull(i + 1) == '"' -> {
                cell.append('"')
                i++
            }

            c == '"' -> quoted = !quoted

            quoted -> cell.append(c)

            c == ',' -> {
                row += cell.toString()
                cell.clear()
            }

            c == '\n' -> endRow()

            c != '\r' -> cell.append(c)
        }
        i++
    }
    if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
    return rows
}

public fun parseTakeout(csv: String): ParsedImport = takeoutSubscriptions(csvRows(csv.removePrefix(BOM)))

/** The feeds and folders of an OPML file as subscriptions and groups; a feed whose address is no http(s) URL is skipped. */
internal fun parseOpmlImport(xml: String): ParsedImport {
    val opml = parseOpml(xml)
    val urls = opml.feeds.map { it.xmlUrl }.toSet().mapNotNull { u -> runCatching { normalizeFeedUrl(u) }.getOrNull()?.let { u to it } }.toMap()
    val valid = opml.feeds.filter { it.xmlUrl in urls }
    val subs = valid.map { f ->
        val k = opmlKeyOf(urls.getValue(f.xmlUrl))
        Subscription(k.source, k.creatorId, name = f.title, url = f.htmlUrl)
    }
    val groups = opml.folders.map { (name, xs) -> name to xs.mapNotNull { urls[it] }.map(::opmlKeyOf) }
    return ParsedImport(subs, groups, skipped = opml.feeds.size - valid.size)
}

/** The subscriptions and groups whose source the file names itself; a channel that an extension would have to tell counts as skipped. */
internal fun ForeignLibrary.toParsed(): ParsedImport {
    val known = subscriptions.mapNotNull { c -> c.link.claim?.let { Subscription(it.source, it.target.id, c.name, c.page, c.avatar) } }
    val lists = groups.map { g -> g.name to g.members.mapNotNull { m -> m.claim?.let { SubKey(it.source, it.target.id) } } }
    return ParsedImport(known, lists, unreadable + subscriptions.size - known.size)
}

/** These subscriptions and groups for the import pipeline; their sources are known, so no extension is asked. */
internal fun ParsedImport.toForeign(): ForeignLibrary = ForeignLibrary(
    subscriptions = subs.map { ForeignChannel(channelLink(it.key, it.url), it.name, it.avatar, page = it.url) },
    groups = groups.map { (name, keys) -> ForeignGroup(name, keys.map { channelLink(it) }) },
    unreadable = skipped,
)

/** Whether [name] is a Mihon or Aniyomi backup (.tachibk or .proto.gz). [BackupRepository.openFile] sends such a file to [BackupRepository.previewMihon] and its mapping step. */
public fun isMihonBackup(name: String): Boolean = name.lowercase().let { it.endsWith(".tachibk") || it.endsWith(".proto.gz") }

/** What a file the user picked turned out to be, from [BackupRepository.openFile]; the UI shows each one and decides nothing. */
public sealed interface ImportOutcome {
    /** Subscriptions were imported (OPML, Takeout, NewPipe, FreeTube). */
    public data class Imported(val result: ImportResult) : ImportOutcome

    /** A backup of Mihon, Aniyomi or Kotatsu, read and waiting for its mapping step (docs/backup.md). */
    public data class Mihon(val preview: MihonPreview) : ImportOutcome

    /** A Tyba backup, read and checked, waiting for the user's picks. */
    public data class Restore(val preview: RestorePreview) : ImportOutcome

    /** An encrypted Tyba backup (ADR 0008): [unlock] it with its password. */
    public class Locked internal constructor(private val backup: BackupRepository, private val bytes: ByteArray) : ImportOutcome {
        /** Reads the backup with [password]; a wrong password is [UnlockOutcome.WrongPassword], never an exception. */
        public suspend fun unlock(password: String): UnlockOutcome = try {
            UnlockOutcome.Opened(backup.previewRestore(bytes, password))
        } catch (e: CancellationException) {
            throw e
        } catch (ignored: WrongBackupPassword) {
            UnlockOutcome.WrongPassword
        } catch (e: BackupRejected) {
            UnlockOutcome.Rejected(e.errorText())
        }
    }

    /** A file of a known kind that could not be read; [reason] is shown to the user. */
    public data class Rejected(val reason: String) : ImportOutcome

    /** Not a kind of file Tyba reads. */
    public data object Unknown : ImportOutcome
}

/** How unlocking a [ImportOutcome.Locked] backup went. */
public sealed interface UnlockOutcome {
    public data class Opened(val preview: RestorePreview) : UnlockOutcome
    public data object WrongPassword : UnlockOutcome
    public data class Rejected(val reason: String) : UnlockOutcome
}
