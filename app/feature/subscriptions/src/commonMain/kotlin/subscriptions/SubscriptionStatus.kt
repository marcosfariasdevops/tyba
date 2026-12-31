package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_failed_badge
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_new
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_no_extension
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_not_in_inbox
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_sort_added
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_sort_frequent
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_sort_name
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_sort_new
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_unchecked
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_up_to_date
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.failed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.sourceLimitRetryAt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.sourceName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.FollowNews
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.SubscriptionRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.clockTime
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_media_live
import io.gitlab.marcosfariasdev.tyba.uicore.resources.updates_retry
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What a card of Subscriptions says under the name: what is new, else what keeps it from having anything new, else that there is nothing left to see. */
sealed interface FollowStatus {
    /** A live stream of it waits in the Inbox and started not long ago. */
    data object Live : FollowStatus

    /** [count] of its entries wait in the Inbox. */
    data class New(val count: Int) : FollowStatus

    /** Its source limits requests; the next refresh is at [atMillis]. */
    data class Waiting(val atMillis: Long) : FollowStatus

    /** Its last refresh failed. */
    data object Failed : FollowStatus

    /** No installed extension reads its source. */
    data object NoExtension : FollowStatus

    /** No refresh has reached it yet. */
    data object Unchecked : FollowStatus

    /** The Inbox leaves it out, so what is new in it is not counted. */
    data object NotInInbox : FollowStatus

    data object UpToDate : FollowStatus
}

/** The channels behind a row: its own, or every followed one of a media link. */
private val SubscriptionRow.follows: List<Subscription>
    get() = when (this) {
        is SubscriptionRow.Single -> listOf(subscription)
        is SubscriptionRow.Linked -> link.followed
    }

/** What waits in the Inbox of [this] row, its channels together, out of the [news] of every follow. */
private fun SubscriptionRow.newsIn(news: Map<SubKey, FollowNews>): FollowNews {
    val own = follows.mapNotNull { news[it.key] }
    return FollowNews(own.sumOf { it.pending }, own.any { it.live })
}

/**
 * The status of [row] given the [news] of every follow and the [installed] extensions. Null while the news or the extensions load, and for a media link with no
 * followed channel. What holds a media link back is said only once it holds for every one of its channels, except a failure, which one is enough for.
 */
fun followStatus(row: SubscriptionRow, news: Map<SubKey, FollowNews>?, installed: List<InstalledExtension>?): FollowStatus? {
    val follows = row.follows
    if (news == null || installed == null || follows.isEmpty()) return null
    val own = row.newsIn(news)
    val retry = follows.mapNotNull { it.sourceLimitRetryAt() }
    return when {
        own.live -> FollowStatus.Live
        own.pending > 0 -> FollowStatus.New(own.pending)
        retry.size == follows.size -> FollowStatus.Waiting(retry.min())
        follows.any { it.failed } -> FollowStatus.Failed
        follows.all { sourceName(it.source, installed, "rss", "").isEmpty() } -> FollowStatus.NoExtension
        follows.all { it.lastRefreshMillis == null } -> FollowStatus.Unchecked
        follows.none { it.showInInbox } -> FollowStatus.NotInInbox
        else -> FollowStatus.UpToDate
    }
}

/** [status] in words on the line under a name, after which goes the [source] when the name alone does not tell the entry apart. */
@Composable
internal fun FollowStatusText(status: FollowStatus?, source: String?, modifier: Modifier = Modifier) {
    val words = when (status) {
        null -> null
        FollowStatus.Live -> stringResource(CoreRes.string.a11y_media_live)
        is FollowStatus.New -> pluralStringResource(SubscriptionsRes.plurals.subs_new, status.count, status.count)
        is FollowStatus.Waiting -> stringResource(CoreRes.string.updates_retry, clockTime(status.atMillis))
        FollowStatus.Failed -> stringResource(SubscriptionsRes.string.subs_failed_badge)
        FollowStatus.NoExtension -> stringResource(SubscriptionsRes.string.subs_no_extension)
        FollowStatus.Unchecked -> stringResource(SubscriptionsRes.string.subs_unchecked)
        FollowStatus.NotInInbox -> stringResource(SubscriptionsRes.string.subs_not_in_inbox)
        FollowStatus.UpToDate -> stringResource(SubscriptionsRes.string.subs_up_to_date)
    }
    Text(
        listOfNotNull(words, source).joinToString(" · "),
        modifier,
        style = MaterialTheme.typography.labelMedium,
        color = when (status) {
            FollowStatus.Live -> MaterialTheme.colorScheme.tertiary
            is FollowStatus.New -> MaterialTheme.colorScheme.primary
            FollowStatus.Failed -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        // why: a longer reason has a second line inside the card's height
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The order of the entries of Subscriptions; the ones equal under it go by name. */
enum class SubscriptionSort(val label: StringResource) {
    NAME(SubscriptionsRes.string.subs_sort_name),

    /** What is live, then what has the most new entries. */
    NEW(SubscriptionsRes.string.subs_sort_new),

    /** The latest follow first. */
    ADDED(SubscriptionsRes.string.subs_sort_added),

    /** The shortest usual gap between uploads first, and what has none known last. */
    FREQUENT(SubscriptionsRes.string.subs_sort_frequent),
}

/** [this], which is by name, in the order [sort]; [news] is what waits of every follow. */
fun List<SubscriptionRow>.sortedFor(sort: SubscriptionSort, news: Map<SubKey, FollowNews>): List<SubscriptionRow> = when (sort) {
    SubscriptionSort.NAME -> this
    SubscriptionSort.NEW -> map { it to it.newsIn(news) }.sortedWith(compareByDescending<Pair<SubscriptionRow, FollowNews>> { it.second.live }.thenByDescending { it.second.pending }).map { it.first }
    SubscriptionSort.ADDED -> sortedByDescending { row -> row.follows.maxOfOrNull { it.addedAtMillis } ?: 0 }
    SubscriptionSort.FREQUENT -> sortedBy { row -> row.follows.mapNotNull { it.uploadGapMillis }.minOrNull() ?: Long.MAX_VALUE }
}
