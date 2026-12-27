package io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLinkMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.NewMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** The member key a subscription has in a media link. */
public val Subscription.memberKey: MemberKey get() = MemberKey(source, kind, creatorId)

/** This subscription as a member to add. */
public fun Subscription.asMember(type: ContentType? = null): NewMember = NewMember(memberKey, name, avatar, url, type)

/** A member and its subscription; null subscription = not followed. */
public data class MemberView(val member: MediaLinkMember, val subscription: Subscription?) {
    val key: MemberKey get() = member.key
    val followed: Boolean get() = subscription != null

    /** The subscription's name when followed, else the cached one. */
    val name: String get() = subscription?.name ?: member.name

    /** The subscription's avatar when followed, else the cached one. */
    val avatar: String? get() = if (subscription != null) subscription.avatar else member.avatar
}

/** A [MediaLink] with its members in position order. */
public data class MediaLinkView(val link: MediaLink, val members: List<MemberView>) {
    val id: Long get() = link.id
    val name: String get() = link.name
    val keys: List<MemberKey> get() = members.map { it.key }

    /** The members' sources, distinct, in member order. */
    val sources: List<String> get() = members.map { it.key.source }.distinct()

    /** The followed members' subscriptions, in member order. */
    val followed: List<Subscription> get() = members.mapNotNull { it.subscription }

    /** The chosen member's avatar, else the first member's that has one. */
    val avatar: String? get() = chosen()?.avatar ?: members.firstNotNullOfOrNull { it.avatar }

    /** The member whose avatar shows. */
    val avatarMember: MemberKey? get() = chosen()?.key ?: members.firstOrNull { it.avatar != null }?.key

    private fun chosen(): MemberView? = link.avatarKey?.let { k -> members.firstOrNull { it.key == k && it.avatar != null } }
}

/** Every media link, ordered by creation time then id, and which ones each member is in. */
public class MediaLinks(public val links: List<MediaLinkView>) {
    private val byKey: Map<MemberKey, List<MediaLinkView>> = links.flatMap { l -> l.keys.distinct().map { it to l } }.groupBy({ it.first }, { it.second })
    private val bySubKey: Map<SubKey, List<MediaLinkView>> = links.flatMap { l -> l.keys.map { it.subKey }.distinct().map { it to l } }.groupBy({ it.first }, { it.second })
    private val byId: Map<Long, MediaLinkView> = links.associateBy { it.id }

    /** Every media link [key] is in, in link order. */
    public fun of(key: MemberKey): List<MediaLinkView> = byKey[key].orEmpty()

    /** Every media link a member with [key]'s source and id is in, of any kind, in link order. */
    public fun of(key: SubKey): List<MediaLinkView> = bySubKey[key].orEmpty()

    public fun byId(id: Long): MediaLinkView? = byId[id]

    public fun isEmpty(): Boolean = links.isEmpty()

    public companion object {
        public val EMPTY: MediaLinks = MediaLinks(emptyList())
    }
}

/** Pure join: members whose subscription does not exist are unfollowed members, not dropped. A link with fewer than two member rows reads as not there. */
public fun mediaLinks(links: List<MediaLink>, members: List<MediaLinkMember>, subscriptions: List<Subscription>): MediaLinks {
    val subs = subscriptions.associateBy { it.memberKey }
    val grouped = members.groupBy { it.linkId }
    return MediaLinks(
        links.sortedWith(compareBy<MediaLink>({ it.createdAtMillis }, { it.id })).mapNotNull { l ->
            val ms = grouped[l.id].orEmpty().sortedBy { it.position }
            if (ms.size >= 2) MediaLinkView(l, ms.map { MemberView(it, subs[it.key]) }) else null
        },
    )
}

internal fun TybaDatabase.linkRows(): Flow<Pair<List<MediaLink>, List<MediaLinkMember>>> = combine(mediaLinks().observe(), mediaLinks().observeMembers()) { l, m -> l to m }

/** One row of the Subscriptions list: a subscription on its own, or a media link standing for its members. */
public sealed interface SubscriptionRow {
    public val name: String
    public val key: String

    public data class Single(val subscription: Subscription) : SubscriptionRow {
        override val name: String get() = subscription.name
        override val key: String get() = subscription.source + "\u0000" + subscription.creatorId
    }

    public data class Linked(val link: MediaLinkView) : SubscriptionRow {
        override val name: String get() = link.name
        override val key: String get() = "link\u0000" + link.id
    }
}

/**
 * [shown] as rows: one row per media link with a followed member in [shown], and a row of its own for each subscription in no media link.
 * [unfiltered] also lists the media links with no followed member. By name.
 */
public fun subscriptionRows(shown: List<Subscription>, links: MediaLinks, unfiltered: Boolean = false): List<SubscriptionRow> {
    val linked = LinkedHashSet<MediaLinkView>()
    val singles = ArrayList<SubscriptionRow>()
    for (s in shown) {
        val of = links.of(s.memberKey)
        if (of.isEmpty()) singles += SubscriptionRow.Single(s) else linked += of
    }
    if (unfiltered) linked += links.links.filter { it.followed.isEmpty() }
    return (singles + linked.map { SubscriptionRow.Linked(it) }).sortedBy { it.name.lowercase() }
}

/** The subscriptions behind the [rows] whose key is in [onScreen]: a single row's subscription, a link row's followed members, in row order. */
public fun subscriptionsOnScreen(rows: List<SubscriptionRow>, onScreen: Set<Any?>): List<Subscription> = rows.filter { it.key in onScreen }.flatMap { r ->
    when (r) {
        is SubscriptionRow.Single -> listOf(r.subscription)
        is SubscriptionRow.Linked -> r.link.followed
    }
}
