package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.NewMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.LinkSuggestion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.SubscriptionRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.memberKey
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gate_left_out
import org.jetbrains.compose.resources.pluralStringResource

/** What the gate does with [link] in a list: hidden once it hides every member with a source, else what the strictest of the members it leaves asks for. */
fun ContentGate.visibility(link: MediaLinkView): ContentVisibility {
    val members = link.members.filterNot { it.key.isReference }
    if (members.isEmpty()) return ContentVisibility.SHOW
    val left = members.map { visibility(it.key) }.filter { it != ContentVisibility.HIDE }
    return when {
        left.isEmpty() -> ContentVisibility.HIDE
        ContentVisibility.BLUR in left -> ContentVisibility.BLUR
        else -> ContentVisibility.SHOW
    }
}

fun ContentGate.visibility(row: SubscriptionRow): ContentVisibility = when (row) {
    is SubscriptionRow.Single -> visibility(row.subscription)
    is SubscriptionRow.Linked -> visibility(row.link)
}

/** What the gate does with a suggested pair: as its stricter side, since both are the same thing under one name. */
// why: the values go from shown to hidden, so the later one is the stricter
fun ContentGate.visibility(suggestion: LinkSuggestion): ContentVisibility = maxOf(visibility(suggestion.a), visibility(suggestion.b))

/** The follows and members [this] row stands for. */
val SubscriptionRow.memberKeys: List<MemberKey>
    get() = when (this) {
        is SubscriptionRow.Single -> listOf(subscription.memberKey)
        is SubscriptionRow.Linked -> link.keys.filterNot { it.isReference }
    }

/** [sub] as a list draws it: in dots and without its picture where the gate does not show it. Only to draw with; what acts on the follow or stores it takes [sub]. */
fun ContentGate.drawn(sub: Subscription): Subscription = if (visibility(sub) == ContentVisibility.SHOW) sub else sub.copy(name = sub.name.masked(), avatar = null)

/** [link] as a list draws it, like a follow: masked whole where one member is, and without the members the gate hides. */
fun ContentGate.drawn(link: MediaLinkView): MediaLinkView {
    val left = link.copy(members = link.members.filter { it.key.isReference || visibility(it.key) != ContentVisibility.HIDE })
    if (visibility(link) == ContentVisibility.SHOW) return left
    return left.copy(
        link = left.link.copy(name = left.name.masked()),
        members = left.members.map { m -> m.copy(member = m.member.copy(name = m.member.name.masked(), avatar = null), subscription = m.subscription?.let { it.copy(name = it.name.masked(), avatar = null) }) },
    )
}

/** The name of [member] as a list, a title or an action says it: in dots where the gate does not show it. */
fun ContentGate.nameOf(member: NewMember): String = if (visibility(member.key, member.rating) == ContentVisibility.SHOW) member.name else member.name.masked()

/** Says how many rows of a list of follows the gate left out (docs/ui.md), so that nobody loses track of one that is failing or hidden; nothing for none. */
@Composable
fun LeftOutNote(count: Int, modifier: Modifier = Modifier) {
    if (count <= 0) return
    Text(
        pluralStringResource(CoreRes.plurals.gate_left_out, count, count),
        modifier.testTag("gate-left-out"),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
