package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedReads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.creatorId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.pendingParts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/**
 * The content gate over stored rows (docs/library.md): the gate now, the rows it lets through, why it empties a list, and the link
 * domains that open without asking. Koin holds one; the library builds it while the split from it goes on (#724).
 */
public class ContentGatekeeper internal constructor(
    private val db: TybaDatabase,
    private val prefs: PrefStore,
    // why: lazy, since the feed's reads are built over the library that builds this
    private val feedReads: Lazy<FeedReads>,
    private val builtIns: BuiltInSourceRegistry,
) {
    /** The age limit, SFW mode and its style now, with the keys of the adult and mixed sources, installed and built in, and of the ids alone that stored rows keep ([byIdAlone]) (docs/library.md). */
    public fun contentGate(): Flow<ContentGate> = combine(
        prefs.pref(MaxContentRatingPref),
        prefs.pref(SfwModePref),
        prefs.pref(SfwStylePref),
        db.extensions().observeInstalled().map { exts -> exts.flatMap { it.browseSources() } }.distinctUntilChanged(),
        builtIns.rated.distinctUntilChanged(),
    ) { max, sfw, style, installed, builtIn -> contentGateOf(max, sfw, style, installed + builtIn + builtIn.byIdAlone(), stored = installed.byIdAlone()) }.distinctUntilChanged()

    /** [contentGate] with what the lists of follows go by ([ContentGate.followRatings]), read once for all of them. */
    public fun followGate(): Flow<ContentGate> = combine(contentGate(), followRatings()) { gate, ratings -> gate.copy(followRatings = ratings) }.distinctUntilChanged()

    // why: the sources come before the ratings, so no list waits for a long read; until then a series counts as the strictest
    private fun followRatings(): Flow<Map<SubKey, ContentRating>?> = db.channelCache().observeFollowRatings().distinctUntilChanged()
        .map<List<WorkRating>, Map<SubKey, ContentRating>?> { rows -> rows.mapNotNull { r -> r.contentRating?.let { SubKey(r.source, r.seriesId) to it } }.toMap() }
        .onStart { emit(null) }

    /** [rows] without the rows the gate hides; blurred rows stay for the UI to blur. */
    internal fun <T : ItemRow> gated(rows: Flow<List<T>>): Flow<List<T>> = combine(rows, contentGate()) { list, gate -> gate.visible(list) }

    /** As [gated], for the stored rows a page fetched from its source shows ([ContentGate.livePage]). */
    internal fun <T : ItemRow> gatedOnPage(rows: Flow<List<T>>): Flow<List<T>> = combine(rows, contentGate()) { list, gate -> gate.livePage().visible(list) }

    /** The gate as it is now, for work that cannot observe (a notification about to be posted). */
    internal suspend fun contentGateNow(): ContentGate = contentGate().first()

    /** Why the stored rows of [list] are all hidden by the current gate, live; null when nothing is stored or something shows. */
    public fun hiddenBy(list: StoredList): Flow<HiddenBy?> {
        val rows: Flow<List<ItemRow>> = when (list) {
            StoredList.History -> db.history().observe()

            // why: the Inbox is read grouped, and a group part has one source and rating, so its events need no read of their own
            StoredList.Inbox -> return combine(db.pendingParts(prefs), contentGate()) { parts, gate ->
                gate.emptiedBy(parts, { it.source }, { it.contentRating }, { it.creatorId }, { true })
            }.distinctUntilChanged()

            StoredList.Queue -> db.queue().observe()

            StoredList.Bookmarks -> db.bookmarks().observeAll()

            StoredList.Downloads -> db.downloads().observe()

            is StoredList.Playlist -> db.playlists().observeEntries(list.id)

            // why: the channel page lists these
            is StoredList.ChannelItems -> return combine(db.feed().observeByCreator(list.source, list.creatorId), contentGate()) { r, gate -> gate.livePage().emptiedBy(r) }.distinctUntilChanged()

            is StoredList.Feed -> feedReads.value.beforeGate(list.filter, list.limit, list.text)
        }
        return combine(rows, contentGate()) { r, gate -> gate.emptiedBy(r) }.distinctUntilChanged()
    }

    /** Whether [url]'s domain opens without asking ([TrustedLinkDomains]). */
    public suspend fun isTrustedLink(url: String): Boolean = linkDomain(url)?.let { it in prefs.prefValue(TrustedLinkDomains) } == true

    /** Adds [domain] to [TrustedLinkDomains], or takes it out. */
    public suspend fun setLinkDomainTrusted(domain: String, trusted: Boolean) {
        val now = prefs.prefValue(TrustedLinkDomains)
        prefs.set(TrustedLinkDomains, if (trusted) now + domain else now - domain)
    }
}
