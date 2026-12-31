package io.gitlab.marcosfariasdev.tyba.sharedui.detail

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryTerm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.KeptImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NotifyBellAction
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_added
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_audience
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_category
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_creator
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_duration
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_entries
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_genres
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_groups
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_items
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_likes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_narrator
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_opens_on
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_original_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_published
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_rating
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_schedule
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_size
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_source
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_status
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_subscribers
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_tags
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_type
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_updated
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_views
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_work
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_year
import io.gitlab.marcosfariasdev.tyba.uicore.resources.langrows_languages
import org.jetbrains.compose.resources.StringResource

/**
 * What a detail page shows (docs/ui.md, "Detail pages"): a work or collection, a creator or publisher, or one publication. A screen maps its
 * own state to it and hands it to [DetailPage]. What the source or the app does not know stays null or empty and is not drawn; nothing is
 * filled in for it. A capability the object lacks (follow, download) is a null in [actions], not a disabled button.
 */
@Immutable
class DetailModel(
    val identity: DetailIdentity,
    val actions: DetailActions = DetailActions(),
    /** The user's own progress, never the unread or the Inbox count; null while nothing is known. */
    val progress: DetailProgress? = null,
    /** The page's About; null for an object with nothing to say beyond its header. */
    val about: DetailAbout? = null,
    /** What only this surface has under its actions: a source's error with its recovery, a media link's members. Not drawn while the content gate blurs the page. */
    val notice: (@Composable () -> Unit)? = null,
    /** The sources of a work that has several; null for every other object. */
    val sources: DetailSources? = null,
    /** The same work in other formats. */
    val related: List<DetailRelatedWork> = emptyList(),
)

/**
 * Who or what the page is about. [title] is shown whole; [sourceName] is the source's name for people (`sourceLabel`).
 *
 * [source] (the source key) and [rating] decide what the content gate does with the whole page, so a screen never hides or masks anything
 * itself. An object of several sources (a media link) has a null [source], which counts as a general one, so nothing stands in for a rating it does not
 * pass: it passes the strictest of what its members count as, each its own rating or else its source's default (`ContentGate.effective`).
 *
 * A null [rating] is the source's default, so for a general source it means safe. While the detail that carries the rating loads, pass the
 * rating already stored for it, or [ratingPending] when there is none: in SFW mode the page is then masked and its rows get the strictest
 * rating. Once the load ends, with a rating or without, or with an error, [ratingPending] is false.
 */
@Immutable
class DetailIdentity(
    val title: String,
    val source: String?,
    /** Null where the surface already shows it (the player) or there is none. */
    val art: DetailArt? = null,
    val rating: ContentRating? = null,
    val ratingPending: Boolean = false,
    /** Who made it where the content gate also goes by them (`ContentGate.creatorRating`). */
    val creatorId: String? = null,
    val sourceName: String? = null,
    val creators: List<DetailCreator> = emptyList(),
    val type: ContentType? = null,
    val year: Int? = null,
    val status: PublicationStatus? = null,
    /** The title in the work's own language, for About. */
    val originalTitle: String? = null,
    /** What the page is or counts, in words, where the fields above cannot say it ("1.2M subscribers", "Media link"). Left out, as a count is, while the content gate blurs the page. */
    val summary: String? = null,
    /** The genres in words, on a line of their own under what the header says of it; for a header with no room for About beside it. */
    val genres: String? = null,
    /** The control of the language [title] is in, a button beside it. Not drawn while the content gate blurs the page. */
    val titleAction: (@Composable () -> Unit)? = null,
)

/** Whether the publisher still adds to a work; not the user's own status, which is [DetailSave.status]. */
enum class PublicationStatus { ONGOING, COMPLETE }

/** Someone who made it; [onOpen] opens their page when the source has one. */
@Immutable
class DetailCreator(val name: String, val onOpen: (() -> Unit)? = null)

/** The art beside the title. */
sealed interface DetailArt {
    /** A cover or a frame in [shape] (`cardShape`): [pinned] is the user's own image, [onOpen] the cover viewer. */
    @Immutable
    class Cover(val candidates: List<String>, val type: ContentType, val shape: CardShape, val pinned: KeptImage? = null, val onOpen: (() -> Unit)? = null) : DetailArt

    /**
     * A creator's round avatar; without an image, the title's initial. [source] is the image's own source where the page has none (a media link shows a
     * member's avatar). With a [banner] the avatar stands over its edge.
     */
    @Immutable
    class Portrait(val imageUrl: String? = null, val source: String? = null, val banner: DetailBanner? = null) : DetailArt

    /** A playlist's first covers in a square, each from the source in its place in [sources] (the page's own where that has none); without any, [emptyIcon]. */
    @Immutable
    class Collage(val thumbnails: List<String?>, val sources: List<String?> = emptyList(), val emptyIcon: ImageVector = Icons.AutoMirrored.Filled.PlaylistPlay) : DetailArt
}

/**
 * A creator's wide image across the top of the page, behind its bar in one column. Its place is there from the start, so nothing under it moves: a null
 * [imageUrl], while the source has not said or when it has none, and one that does not load leave a band of the avatar's colour.
 */
@Immutable
class DetailBanner(val imageUrl: String? = null)

/**
 * What the user can do. The parts are independent: saving never follows, following never saves, and the bell belongs to a follow.
 * [primary] is the page's one filled button. [secondary] are in order of use (Download, Shuffle, Hide): a header has two labelled buttons, Save and
 * Follow first, then these; the next one is an icon and the rest go first in the overflow, before [overflow].
 */
@Immutable
class DetailActions(
    val primary: DetailPrimary? = null,
    val save: DetailSave? = null,
    val follow: DetailFollow? = null,
    val secondary: List<DetailAction> = emptyList(),
    val overflow: List<DetailAction> = emptyList(),
)

/** The main action and, when it cannot run, why. */
sealed interface DetailPrimary {
    /**
     * Opens an entry. [step] and [type] pick the words (Start reading, Continue, Listen again). [target] is the entry's short label
     * (`entryLabel`: "Ch. 12"), never its title, so the button stays short; [resume] says where in it ("12:30").
     * [label] replaces the words where they do not fit ("Play all"); like every action's label it never names the object, its creator or an entry.
     * A null [type] is for mixed contents, which play.
     */
    @Immutable
    class Ready(
        val step: DetailStep,
        val type: ContentType?,
        val target: String? = null,
        val resume: String? = null,
        val label: String? = null,
        val onClick: () -> Unit,
    ) : DetailPrimary

    /** The entry to open is not known yet. */
    data object Loading : DetailPrimary

    /** Finding it failed: [message] and a button that tries again. */
    @Immutable
    class Failed(val message: String?, val onRetry: () -> Unit) : DetailPrimary

    /** Nothing here can be opened: said in words, with no button. */
    @Immutable
    class Unavailable(val reason: String? = null) : DetailPrimary
}

/** Where the user stands with what the primary action opens. [AGAIN] is only for something finished. */
enum class DetailStep { OPEN, START, CONTINUE, AGAIN }

/** Save to the library: [status] is the library's own word for where the work is ("Reading"), null while it is not saved. Not [enabled] while it cannot run yet (the work still loads, a save is running). */
@Immutable
class DetailSave(val status: String?, val enabled: Boolean = true, val onClick: () -> Unit)

/**
 * Follow for new publications. [bell] shows only while [followed]. Not [enabled] while it cannot run yet, as in [DetailSave]; while it is [pending], whether
 * it is followed is not known yet and the button only holds its place.
 */
@Immutable
class DetailFollow(val followed: Boolean, val onChange: (Boolean) -> Unit, val bell: DetailBell? = null, val enabled: Boolean = true, val pending: Boolean = false)

/** The bell of a follow, a round [button] that says how it notifies and opens the choice with the Inbox's: `NotifyBellAction`, or a screen's own. */
@Immutable
class DetailBell(val button: @Composable () -> Unit) {
    constructor(mode: NotifyMode, onMode: (NotifyMode) -> Unit, inInbox: Boolean, onInbox: (Boolean) -> Unit) : this({ NotifyBellAction(mode, onMode, inInbox, onInbox) })
}

/** One more action: a button or an overflow row. [label] shows also on a page the content gate blurs, so it says what the action does ("Download chapters") and never names the object, its creator or an entry. */
@Immutable
class DetailAction(
    val label: String,
    val icon: ImageVector,
    val enabled: Boolean = true,
    /** The name under its icon on a tile, a word or two of [label]; null where [label] is that short. */
    val short: String? = null,
    /** The overflow rows of one group stand together, under [group]'s name. */
    val group: String? = null,
    val onClick: () -> Unit,
)

/**
 * How far the user is. With [term], [finished] entries of [total] ("3 of 12 chapters"); without it, a position in one publication
 * (seconds, pages) that only the bar shows, with [location] as its words ("12:30 of 40:00"). An unknown [total] draws no bar and no percent.
 * [label] counts in words of its own what no term names ("2 of 7 watched"), and [begun] is the share of the next entry already done, which only the bar shows.
 */
@Immutable
class DetailProgress(val finished: Int, val total: Int? = null, val term: EntryTerm? = null, val location: String? = null, val label: String? = null, val begun: Float = 0f) {
    // why: a source that counts fewer entries than the user finished does not know the total, so it gives no share of it
    val knownTotal: Int? get() = total?.takeIf { it > 0 && it >= finished }

    /** The finished share, or null while the total is unknown. */
    val fraction: Float? get() = knownTotal?.let { ((finished.coerceAtLeast(0) + begun.coerceIn(0f, 1f)) / it).coerceAtMost(1f) }
}

/** Everything else known about it. The identity's own facts are added by the page; an empty part has no heading. */
@Immutable
class DetailAbout(
    val synopsis: DetailSynopsis? = null,
    val facts: List<DetailFact> = emptyList(),
    /** The source's genres or tags, a fact of the kind [tagKind]. */
    val tags: List<DetailTag> = emptyList(),
    /** The user's own tags. */
    val myTags: List<String> = emptyList(),
    /** The user's library entry: status, score, notes, dates. */
    val libraryEntry: (@Composable () -> Unit)? = null,
    /** Edits the library entry, from a button beside its heading. */
    val editEntry: DetailAction? = null,
    /** Opens it at its source. */
    val onOpenSource: (() -> Unit)? = null,
    /** What each object the page joins says of itself (a media link's members), one after the other and never merged. */
    val parts: List<DetailPart> = emptyList(),
    /** What [tags] are called: a work's are its genres. */
    val tagKind: DetailFactKind = DetailFactKind.TAGS,
)

/** One joined object's own description; [title] says whose it is and which source gave it. */
@Immutable
class DetailPart(val title: String, val synopsis: DetailSynopsis)

/** The full description, and what its links need (`LinkedText`). With [onSeek] (the player's details) its timestamps seek [current], the item that plays. */
@Immutable
class DetailSynopsis(
    val text: String,
    val context: LinkContext,
    val links: LinkEvents,
    val menu: ItemMenuEvents,
    val current: PlayItem? = null,
    val onSeek: ((Long) -> Unit)? = null,
    /** The work [text] describes when it is not the page's own object, as in a chapter's Info; the heading names it. */
    val work: String? = null,
    val onPlay: (PlayItem) -> Unit,
)

/** A genre or tag of the source, or another value of a fact; [onOpen] lists its works when the source gives the tag an id and can list it, or opens the value's page. */
@Immutable
class DetailTag(val name: String, val onOpen: (() -> Unit)? = null)

/** One labelled row of [values], already in words. A screen's fact replaces the identity's own of the same [kind]. */
@Immutable
class DetailFact private constructor(val kind: DetailFactKind, val values: List<DetailTag>, val onOpen: (() -> Unit)?) {
    /** A fact of several values, each opening its own page. */
    constructor(kind: DetailFactKind, values: List<DetailTag>) : this(kind, values, null)

    /** A fact of one [value], whose page [onOpen] opens. */
    constructor(kind: DetailFactKind, value: String, onOpen: (() -> Unit)? = null) : this(kind, listOf(DetailTag(value, onOpen)), onOpen)
}

/** The facts a page can state, in the order it lists them. */
enum class DetailFactKind(val label: StringResource) {
    ORIGINAL_TITLE(CoreRes.string.detail_fact_original_title),

    /** The work one publication is an entry of, with its place in it. */
    WORK(CoreRes.string.detail_fact_work),
    CREATOR(CoreRes.string.detail_fact_creator),
    NARRATOR(CoreRes.string.detail_fact_narrator),
    LANGUAGES(CoreRes.string.langrows_languages),
    SOURCE(CoreRes.string.detail_fact_source),

    /** What a creator's page shows first. */
    OPENS_ON(CoreRes.string.detail_fact_opens_on),
    AUDIENCE(CoreRes.string.detail_fact_audience),

    /** The user's groups that hold a creator. */
    GROUPS(CoreRes.string.detail_fact_groups),
    GENRES(CoreRes.string.detail_fact_genres),
    TAGS(CoreRes.string.detail_fact_tags),
    TYPE(CoreRes.string.detail_fact_type),
    CATEGORY(CoreRes.string.detail_fact_category),
    YEAR(CoreRes.string.detail_fact_year),
    PUBLISHED(CoreRes.string.detail_fact_published),
    STATUS(CoreRes.string.detail_fact_status),

    /** How often it publishes, from the days of what it published. */
    SCHEDULE(CoreRes.string.detail_fact_schedule),
    ENTRIES(CoreRes.string.detail_fact_entries),

    /** What a playlist holds, which are no entries of a work. */
    ITEMS(CoreRes.string.detail_fact_items),
    DURATION(CoreRes.string.detail_fact_duration),
    UPDATED(CoreRes.string.detail_fact_updated),
    SIZE(CoreRes.string.detail_fact_size),

    /** When the user added it. */
    ADDED(CoreRes.string.detail_fact_added),
    RATING(CoreRes.string.detail_fact_rating),
    SUBSCRIBERS(CoreRes.string.detail_fact_subscribers),
    VIEWS(CoreRes.string.detail_fact_views),
    LIKES(CoreRes.string.detail_fact_likes),
}
