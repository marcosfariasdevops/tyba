package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.CreatorWorks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.isFresh
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntryName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.entryKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.entryNameOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile

// why: as many as Telegram gives at once
private const val MESSAGES = 100

/** How many pages one reading goes back. */
private const val PAGES = 10

/** How long the newest messages count as read. */
private const val NEWEST_MILLIS = 60_000L

/** The section of the episodes whose name says no season. */
private const val ONLY_SECTION = "1"

/** The section of the chapters whose name says no volume. */
private const val NO_VOLUME = "chapters"

/** The section of the files that are whole volumes, whose numbers are not those of chapters. */
private const val WHOLE_VOLUMES = "volumes"

/**
 * The series in the picked channels (#1637): Telegram knows no works, so the messages read are put together by their names. What was read stays in
 * memory and goes with the app, as every list of a channel does (ADR 0029); how far the person had it read is kept with the choice of the channel.
 */
internal class TelegramWorks(
    private val telegram: Telegram,
    /** Where the names are read. */
    private val ioDispatcher: CoroutineDispatcher,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
) : WorkSource {
    /** Messages that belong together, the oldest first, with the entries they are, kept as long as the choice is the same: a channel may have many names to read. */
    private class Album(val messages: List<TelegramMedia>) {
        @Volatile private var read: Pair<TelegramPick, List<Item>>? = null

        fun entries(pick: TelegramPick): List<Item> {
            val same = pick.copy(readTo = null)
            read?.let { (of, entries) -> if (of == same) return entries }
            return entriesOf(messages, pick).also { read = same to it }
        }
    }

    /** How far a reading still has to go back: [pages], and more until the message [to]; [asked] when the person had it read on. */
    private class Goal(val pages: Int, val to: Long? = null, val asked: Boolean = false) {
        fun isMet(next: String): Boolean = pages <= 0 && (to == null || next.toLong() <= to)
    }

    /**
     * Messages without a gap from the newest one, by album, with [pictures] or not; [next] is where the older ones go on from, null when there
     * are none. [goal] is what a reading that was cut short, or that still runs, has left to read.
     */
    private class Read(val albums: List<Album>, val next: String?, val atMillis: Long, val pictures: Boolean, val goal: Goal? = null) {
        val oldest: TelegramMedia? get() = albums.lastOrNull()?.messages?.first()
    }

    private val lock = Mutex()
    private val reading = mutableMapOf<Long, Mutex>()
    private val channels = MutableStateFlow(emptyMap<Long, Read>())

    private val TelegramPick.grouped: Boolean get() = series && content.hasSeries

    // why: only in a channel of comics are the pictures sent together a chapter
    private val TelegramPick.pictures: Boolean get() = content == TelegramContent.COMICS

    private suspend fun pick(creatorId: String) = telegram.picks.first().chosen(creatorId)

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun works(creatorId: String): Flow<CreatorWorks?> = telegram.picks.map { picks -> picks.firstOrNull { it.id.toString() == creatorId && it.grouped } }.distinctUntilChanged().flatMapLatest { pick ->
        if (pick == null) flowOf(null) else channels.map { it[pick.id] }.distinctUntilChanged().map { read -> read?.let { worksIn(it, pick) } ?: CreatorWorks() }
    }.flowOn(ioDispatcher)

    private fun worksIn(read: Read, pick: TelegramPick) = CreatorWorks(entriesIn(read, pick).map { (id, entries) -> seriesOf(id, entries, pick) }, read.oldest?.publishedAtMillis, read.next == null)

    override suspend fun read(creatorId: String, further: Boolean) {
        val pick = pick(creatorId)
        if (pick.grouped) read(pick, further)
    }

    /** What was read of [pick], with its newest messages; from nothing it goes back [PAGES] pages, or as far as the person had it read before. */
    private suspend fun read(pick: TelegramPick, further: Boolean = false): Read = lock.withLock { reading.getOrPut(pick.id) { Mutex() } }.withLock {
        val chosen = telegram.picks.first().mapTo(HashSet()) { it.id }
        // why: nothing of a channel that was taken out stays
        channels.update { it.filterKeys(chosen::contains) }
        val before = channels.value[pick.id]?.takeIf { it.pictures == pick.pictures }
        var now = when {
            before == null -> back(pick, Read(emptyList(), null, clock(), pick.pictures), Goal(PAGES, pick.readTo))
            isFresh(before.atMillis, clock(), NEWEST_MILLIS) -> before
            else -> renewed(pick, before)
        }
        val asked = listOfNotNull(now.goal, Goal(PAGES, asked = true).takeIf { further })
        for (goal in asked) {
            if (now.next == null) break
            now = back(pick, now, goal)
            if (goal.asked) now.oldest?.let { telegram.setReadTo(pick.id, it.message) }
        }
        now
    }

    /** Reads on from where [read] ends until [goal] is met, and adds it to [read]. */
    private suspend fun back(pick: TelegramPick, read: Read, goal: Goal): Read {
        var now = read
        var left: Goal? = goal
        while (left != null) {
            val page = page(pick, now.next)
            val after = Goal(left.pages - 1, left.to, left.asked)
            left = after.takeIf { page.next != null && !it.isMet(page.next) }
            now = Read(now.albums + page.albums.map(::Album), page.next, now.atMillis, pick.pictures, left).also { keep(pick, it) }
        }
        return now
    }

    /** [before] with the messages newer than it, and its newest ones as they are now. */
    private suspend fun renewed(pick: TelegramPick, before: Read): Read {
        val newest = before.albums.firstOrNull()?.messages?.last()?.message ?: 0
        val at = clock()
        val fresh = mutableListOf<Album>()
        var next: String? = null
        repeat(PAGES) {
            val page = page(pick, next)
            fresh += page.albums.map(::Album)
            next = page.next
            val oldest = fresh.lastOrNull()?.messages?.first()?.message
            // why: what is older than this page follows it without a gap
            if (next != null && oldest != null && oldest <= newest) return Read(fresh + before.albums.filter { it.messages.last().message < oldest }, before.next, at, pick.pictures, before.goal).also { keep(pick, it) }
            if (next == null) return Read(fresh, null, at, pick.pictures).also { keep(pick, it) }
        }
        // why: so much is new that what was read before is not next to it, and is read again as far as the person had it
        val left = pick.readTo?.let { Goal(0, it) }?.takeIf { goal -> next?.let { !goal.isMet(it) } == true }
        return Read(fresh, next, at, pick.pictures, left).also { keep(pick, it) }
    }

    private suspend fun page(pick: TelegramPick, cursor: String?): TelegramAlbumPage {
        val kinds = listOfNotNull(TelegramMediaKind.VIDEO, TelegramMediaKind.DOCUMENT, TelegramMediaKind.PICTURE.takeIf { pick.pictures })
        return telegram.albums(pick, kinds, "", cursor?.toLong(), oldestFirst = false, MESSAGES)
    }

    private fun keep(pick: TelegramPick, read: Read) = channels.update { it + (pick.id to read) }

    /** The entries of every work, by its id, the newest first. */
    private fun entriesIn(read: Read, pick: TelegramPick): Map<String, List<Item>> = read.albums.flatMap { it.entries(pick) }.groupBy { checkNotNull(it.entry).seriesId }

    private fun seriesOf(id: String, entries: List<Item>, pick: TelegramPick): Series {
        val type = entries.first().type
        val sections = sectionsInOrder(entries.groupBy { checkNotNull(it.entry).sectionId ?: ONLY_SECTION }.toList())
        return Series(
            id,
            // why: the same work may be written in more than one way
            entries.groupingBy { checkNotNull(it.entry).seriesTitle }.eachCount().maxBy { it.value }.key,
            link(pick.id),
            poster = entries.inOrder().firstNotNullOfOrNull { it.thumbnail },
            creator = pick.creator,
            type = type,
            sections = sections.map { (section, items) -> Section(section, "", items.firstNotNullOfOrNull { it.entry?.section }, items.distinctBy { it.entryKey() }.size) },
            contentRating = entries.mapNotNull { it.contentRating }.maxOrNull(),
        )
    }

    /** [sections], which come with the one of the newest entry first, by their numbers, those without one around them. */
    // why: new entries of a followed series are looked for in its last section, so what has the newest entry may not stand before the numbers
    private fun sectionsInOrder(sections: List<Pair<String, List<Item>>>): List<Pair<String, List<Item>>> {
        val numbered = sections.filter { (section, _) -> section.toIntOrNull() != null }
        val newest = sections.indexOfFirst { it in numbered }
        val (newer, older) = sections.withIndex().filter { it.value !in numbered }.partition { it.index < newest }
        return older.map { it.value }.asReversed() + numbered.sortedBy { (section, _) -> section.toInt() } + newer.map { it.value }.asReversed()
    }

    private suspend fun entriesOf(seriesId: String): Pair<TelegramPick, List<Item>> = withContext(ioDispatcher) {
        val pick = pick(seriesId.substringBefore(':'))
        val read = if (pick.grouped) read(pick) else throw TelegramGoneException("The episodes of this Telegram channel are not put into series")
        pick to (entriesIn(read, pick)[seriesId] ?: throw TelegramGoneException("No episode of this series is in what was read of the Telegram channel"))
    }

    suspend fun series(id: String): Series = entriesOf(id).let { (pick, entries) -> seriesOf(id, entries, pick) }

    /** The entries of a section in order; those of one number are its versions, the newest first. */
    suspend fun section(seriesId: String, sectionId: String): List<Item> = entriesOf(seriesId).second.filter { it.entry?.sectionId == sectionId }.inOrder()

    private fun List<Item>.inOrder() = sortedWith(compareBy({ it.entry?.section ?: 0 }, { it.entry?.number }))
}

/** The entries among [messages] sent together, with how good each one is as what tells the versions of one apart. */
private fun entriesOf(messages: List<TelegramMedia>, pick: TelegramPick): List<Item> {
    val files = messages.filter { it.kind != TelegramMediaKind.PICTURE }.map { media -> media.toItem(pick).copy(group = media.files.firstOrNull()?.height?.let { "${it}p" }) }
    return (listOfNotNull(messages.chapter(pick)) + files).filter { it.entry != null }
}

/** Where a message's name puts it among the works of its channel; null when it names no entry, or when the person wants none. The channel's own title stands for one the name does not say. */
internal fun TelegramMedia.entryIn(pick: TelegramPick, type: ContentType?): EntryRef? {
    if (!pick.series || (type != ContentType.VIDEO && type != ContentType.COMIC)) return null
    val name = entryNameOf(fileName, caption, comic = type == ContentType.COMIC) ?: return null
    val title = name.title.ifEmpty { pick.title }
    val key = title.lowercase().split(notInKey).filter { it.isNotEmpty() }.joinToString("-")
    return EntryRef("$channel:${type.name.lowercase()}:$key", title, name.sectionId(type), name.section, name.number)
}

private val notInKey = Regex("[^\\p{L}\\p{N}]+")

private fun EntryName.sectionId(type: ContentType) = section?.toString() ?: if (type != ContentType.COMIC) {
    ONLY_SECTION
} else if (whole) {
    WHOLE_VOLUMES
} else {
    NO_VOLUME
}
