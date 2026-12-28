package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler
import io.gitlab.marcosfariasdev.tyba.extensionapi.LocalizedText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.isWebUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.rated
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.workInfo
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AiTexts
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleLanguageUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryLabelOrSourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.compactCount
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.openWeb
import io.gitlab.marcosfariasdev.tyba.sharedui.core.playingMasked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.relativeTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberAiTexts
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBranded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.titleLanguageInput
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailAbout
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailFact
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailFactKind
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailIdentity
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailModel
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailSynopsis
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.detailCreators
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.detailWork

/**
 * What the player states about [n] in the shared detail contract (docs/ui.md, "Detail pages"), for the About of the video page and of the audio page:
 * what the source gave and nothing else. [text] is its title and description in the language picked for them; the description's timestamps go to
 * [onSeek]. The art, the channel and the actions are on the page already, so the model has none.
 */
@Composable
fun playerDetail(n: NowPlaying, onSeek: (Long) -> Unit, text: LocalizedText? = null): DetailModel {
    val host = LocalPlayerActions.current
    val uri = LocalUriHandler.current
    val item = n.item.copy(entry = n.entryRef ?: n.item.entry)
    val d = n.detail
    val creators = detailCreators(item, listOfNotNull(d?.item?.creator))
    val words = listOfNotNull(text?.description, d?.description).map { withoutChapterLines(it, d?.chapters.orEmpty()) }.firstOrNull { it.isNotBlank() }
    // why: a live stream has no length; what a source states for one is how long it has run
    val seconds = (item.durationSeconds ?: d?.item?.durationSeconds)?.takeIf { it > 0 && !n.live }
    val facts = listOfNotNull(
        detailWork(item),
        n.narrators.takeIf { it.isNotEmpty() }?.let { DetailFact(DetailFactKind.NARRATOR, it.joinToString(", ")) },
        d?.category?.let { DetailFact(DetailFactKind.CATEGORY, categoryLabelOrSourceName(it)) },
        d?.item?.publishedAtMillis?.let { DetailFact(DetailFactKind.PUBLISHED, relativeTime(it)) },
        seconds?.let { DetailFact(DetailFactKind.DURATION, formatTime(it * MILLIS)) },
        d?.views?.let { DetailFact(DetailFactKind.VIEWS, compactCount(it)) },
        playerLikes(n, playerVotes())?.let { DetailFact(DetailFactKind.LIKES, compactCount(it)) },
    )
    return DetailModel(
        DetailIdentity(
            title = text?.title ?: rememberBranded(item).title,
            source = item.source,
            rating = n.contentRating,
            creatorId = item.creatorId,
            ratingPending = d == null && n.error == null && item.contentRating == null,
            sourceName = host.sourceName(),
            creators = creators,
            type = item.type,
            originalTitle = d?.item?.originalTitle,
        ),
        about = DetailAbout(
            synopsis = words?.let { DetailSynopsis(it, LinkContext(item.source, item.sourceId), host.links, host.menu, current = n.item, onSeek = onSeek, onPlay = host.open) },
            facts = facts + creators.map { DetailFact(DetailFactKind.CREATOR, it.name, it.onOpen) },
            onOpenSource = if (isWebUrl(item.url)) ({ uri.openWeb(item.url) }) else null,
        ),
    )
}

/** What AI translates of the playing item's page: nothing while the bars that name it mask it ([playingMasked]), whatever the page itself shows. */
@Composable
internal fun rememberPlayingTexts(n: NowPlaying, languages: TitleLanguageUi): AiTexts {
    val d = n.detail
    val input = remember(d) { d?.item?.titleLanguageInput(d) }
    val work = remember(n.item, n.entryRef, d) { n.rated().copy(entry = n.entryRef ?: n.item.entry).workInfo() }
    return rememberAiTexts(n.item.source, n.item.itemId, TextVariantKind.ITEM, input, languages, LocalPlayerActions.current.sourceName() ?: n.item.source, work, visible = !playingMasked(n))
}

/** The playing item's title where the page names it, an entry's after its number ("2. Low water"); [text] is it in the language picked for it. */
@Composable
fun playingTitle(n: NowPlaying, text: LocalizedText?): String = numberedTitle((n.entryRef ?: n.item.entry)?.number, text?.title ?: rememberBranded(n.item).title)

/** Whether the content gate shows the About of [n]. A blurred item's description and facts would tell what it is, so there is then nothing to open. */
@Composable
@ReadOnlyComposable
fun showsAbout(n: NowPlaying): Boolean = LocalContentGate.current.visibility(n.item.source, n.contentRating, n.item.creatorId) == ContentVisibility.SHOW

internal val NowPlaying.contentRating get() = detail?.item?.contentRating ?: item.contentRating

private const val MILLIS = 1_000L
