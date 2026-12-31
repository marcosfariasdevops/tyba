package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ChannelTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.DownloadOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.channelTargets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.downloadable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntryTranslations
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.VolumeKind
import io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs.ChannelListScreen
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_download
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_waiting
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_liked
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entry_new
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_unavailable
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import org.jetbrains.compose.resources.stringResource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction as ItemOffer

// why: docs/ui.md, the entries of a shelf: a filled row per chapter, and an episode as a card in a grid or a row led by its picture

private val CHAPTER_HEIGHT = 64.dp
private val CHAPTER_NUMBER = 56.dp
private val EPISODE_THUMBNAIL = 142.dp

/** The most of a narrow row an episode's picture takes. */
private const val EPISODE_THUMBNAIL_SHARE = 0.4f

/** One item of a page's list as it is drawn, and what a tap, a long press and its menu do. */
internal open class RowItem(
    val play: PlayItem,
    val ui: MediaItemUi,
    val menu: ItemMenuEvents,
    /** Its title, masked when [blurred]. */
    val title: String,
    val blurred: Boolean,
    val onClick: () -> Unit,
    /** It waits in the Inbox. */
    val new: Boolean = false,
    /** In a selection: whether it is picked; null without one. */
    val picked: Boolean? = null,
    val onSelect: (() -> Unit)? = null,
    val menuSection: (@Composable ColumnScope.(() -> Unit) -> Unit)? = null,
    /** What the list adds to the item's menu. */
    val actions: List<ItemAction> = emptyList(),
    /** Opens who made it, where the page is not theirs; its menu then offers that too. */
    val openCreator: (() -> Unit)? = null,
    /** AI translated its title. */
    val translated: Boolean = false,
)

/** One entry of the open group as it is drawn, over all its releases: read, watched or downloaded in any of them is so for the entry. */
private class ShelfEntry(
    val entry: EntryTranslations,
    play: PlayItem,
    ui: MediaItemUi,
    menu: ItemMenuEvents,
    title: String,
    blurred: Boolean,
    new: Boolean,
    /** The entry being read or watched, which the page's button goes on with. */
    val current: Boolean,
    picked: Boolean?,
    /** History of the release read last, null once the entry is finished. */
    val seen: HistoryEntry?,
    /** Where [seen] is, "Page 7 of 24" or "11 min left". */
    val place: String?,
    onClick: () -> Unit,
    onSelect: (() -> Unit)?,
    menuSection: (@Composable ColumnScope.(() -> Unit) -> Unit)?,
    translated: Boolean,
) : RowItem(play, ui, menu, title, blurred, onClick, new, picked, onSelect, menuSection, translated = translated)

/** What the row of [entry] draws and does; null when the content gate hides it. */
@Composable
private fun shelfEntry(b: SeriesBody, st: ShelfState, entry: EntryTranslations, open: (PlayItem) -> Unit): ShelfEntry? {
    val play = b.play(entry.shown)
    val row = rememberEntryRow(b, st, entry, play)
    val item = row.ui.item
    val visibility = rememberVisibility(item)
    if (visibility == ContentVisibility.HIDE) return null
    val blurred = visibility == ContentVisibility.BLUR
    val text = rememberCardText(item, rememberBranded(item).title)
    val title = text.title
    val shelf = b.shelf
    val selecting = st.selected.isNotEmpty()
    // why: the button goes on from the release read last, so the row tells that one's place, and none once any release is finished
    val seen = entry.itemIds.mapNotNull { st.progress[it] }.maxByOrNull { it.lastWatchedAtMillis }.takeUnless { row.ui.status.watched || it?.finished == true }
    val place = entryPlace(seen, play.durationSeconds)
    return ShelfEntry(
        entry,
        play,
        row.ui,
        row.menu,
        if (blurred) title.masked() else title,
        blurred,
        row.new,
        current = place != null && st.continuing in entry.itemIds,
        picked = if (selecting) entry.itemIds.any { it in st.selected } else null,
        seen,
        place,
        onClick = if (shelf != null && selecting) ({ shelf.toggle(entry) }) else ({ open(play) }),
        onSelect = shelf?.takeIf { b.selectable }?.let { s -> { s.toggle(entry) } },
        languagesSection(b, entry, open),
        text.translated,
    )
}

/**
 * What every row and card of an entry is: a tap opens it, or picks it while others are picked; a long press or a right click starts a selection where the
 * page has one, else opens the menu; and it reads as one line, [title] with [meta]. It is filled with [fill], or lit under the pointer without one. [content] gets the menu to draw at its button.
 */
@Composable
internal fun EntrySurface(e: RowItem, title: String, meta: String?, shape: Shape, fill: Color?, modifier: Modifier = Modifier, content: @Composable (menu: @Composable () -> Unit, openMenu: () -> Unit) -> Unit) {
    val item = e.ui.item
    val menuState = remember { MenuState() }
    val interaction = remember { MutableInteractionSource() }
    val status = listOfNotNull(
        stringResource(CoreRes.string.ai_text_done).takeIf { e.translated },
        entryStatus(e.play) ?: stringResource(CoreRes.string.series_unavailable).takeIf { e.play.unavailable != null },
        stringResource(CoreRes.string.series_entry_new).takeIf { e.new },
        stringResource(CoreRes.string.dlmenu_waiting).takeIf { e.ui.status.downloading && !e.ui.status.downloaded },
    ).joinToString(", ").ifEmpty { null }
    Box(
        modifier.clip(shape).then(if (fill == null) Modifier else Modifier.contrastOutline(shape)).background(fill ?: hoverTone(interaction))
            .mediaGestures(menuState, interaction, e.onClick, e.onSelect)
            .mediaSemantics(item, if (e.blurred) stringResource(CoreRes.string.sfw_blurred) else title, meta.takeUnless { e.blurred }, status, e.ui.status.watched, e.ui.status.downloaded, menuState, true, e.openCreator, e.picked),
    ) {
        content({ ItemMenu(menuState.atButton, { menuState.atButton = false }, item, e.menu, e.actions, creatorLink = e.openCreator != null, menuSection = e.menuSection) }) { menuState.atButton = true }
        PointerMenu(menuState) { expanded, dismiss -> ItemMenu(expanded, dismiss, item, e.menu, e.actions, creatorLink = e.openCreator != null, menuSection = e.menuSection) }
    }
}

/** An entry's [meta] line after its flags, then why it cannot be opened and the counts its source shows. */
// why: two lines, so the languages and the release group are not cut where the row also says how far it is read
@Composable
private fun EntryLines(e: ShelfEntry, meta: String?) {
    val style = MaterialTheme.typography.bodySmall
    // why: an entry with no place is not begun, whatever fraction its history holds
    val fraction = begunFraction(e.seen?.progress?.fraction.takeIf { e.place != null })
    if (meta == null) {
        ProgressLine(fraction, text = if (e.translated) ({ AiMark() }) else null)
    } else {
        ProgressLine(fraction) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                // why: the flags stay by the first line when the text takes two
                val line = with(LocalDensity.current) { style.lineHeight.toDp() }
                val tags = e.entry.languages
                if (e.translated) Box(Modifier.height(line), contentAlignment = Alignment.Center) { AiMark() }
                if (tags.isNotEmpty()) Box(Modifier.height(line), contentAlignment = Alignment.Center) { if (tags.size > 1) LanguageFlags(tags) else LanguageFlag(tags.single()) }
                Text(if (e.blurred) meta.masked() else meta, Modifier.clearAndSetSemantics {}.sfwBlur(e.blurred), color = quietTone(), style = style, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    EntryStatusLine(e.play)
}

/** Why [play] cannot be opened and the counts its source shows. */
@Composable
internal fun EntryStatusLine(play: PlayItem) = entryStatus(play)?.let {
    Text(it, Modifier.clearAndSetSemantics {}, color = if (play.unavailable != null) MaterialTheme.colorScheme.error else quietTone(), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** The colour of what is said quietly: on a lit row its content colour, which is made for it. */
@Composable
@ReadOnlyComposable
internal fun quietTone(): Color = LocalContentColor.current.takeIf { it == MaterialTheme.colorScheme.onSecondaryContainer } ?: MaterialTheme.colorScheme.onSurfaceVariant

/** The accent on a lit row: primary, but for a scheme where that is the row's own colour (high contrast), which leaves only its content colour. */
@Composable
@ReadOnlyComposable
internal fun litAccent(): Color = with(MaterialTheme.colorScheme) { if (primary == secondaryContainer) onSecondaryContainer else primary }

@Composable
internal fun EntryTitle(e: RowItem, title: String, color: Color, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.titleSmall) = Text(title, modifier.clearAndSetSemantics {}.sfwBlur(e.blurred), color = color, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis)

/**
 * A chapter as a filled row: its number, checked once read, its title over how far it is read, its languages, release group and date, New, its download and
 * its menu. The one being read is lit and always says the page it is at.
 */
@Composable
internal fun ChapterRow(b: SeriesBody, st: ShelfState, entry: EntryTranslations, inset: Dp, open: (PlayItem) -> Unit) {
    val e = shelfEntry(b, st, entry, open) ?: return
    val scheme = MaterialTheme.colorScheme
    val shown = entry.shown
    val meta = (listOf(e.place) + shown.releaseWords(b, entry)).filterNotNull().joinToString(" · ").ifEmpty { null }
    // why: while entries are picked the light says which ones are, not which one is being read
    val lit = e.picked ?: e.current
    val read = e.ui.status.watched
    CompositionLocalProvider(LocalContentColor provides if (lit) scheme.onSecondaryContainer else scheme.onSurface) {
        EntrySurface(
            e,
            // why: the row draws the number apart from the title, where it is not read out
            if (e.leadsWithNumber) e.led else e.title,
            meta,
            MaterialTheme.shapes.medium,
            if (lit) scheme.secondaryContainer else scheme.surfaceContainer,
            Modifier.padding(horizontal = inset, vertical = Spacing.xs).fillMaxWidth().testTag(if (e.current) "chapter-current" else "chapter-row"),
        ) { menu, openMenu ->
            Row(Modifier.heightIn(min = CHAPTER_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
                val tone = if (read && !lit) scheme.onSurfaceVariant else LocalContentColor.current
                ChapterMark(e, tone)
                Column(Modifier.weight(1f).padding(start = Spacing.xs, top = Spacing.sm, bottom = Spacing.sm)) {
                    EntryTitle(e, e.title, tone)
                    EntryLines(e, meta)
                }
                if (e.new) NewBadge(Modifier.padding(start = Spacing.sm))
                DownloadMark(e)
                Box {
                    IconAction(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more), openMenu, tint = quietTone())
                    menu()
                }
            }
        }
    }
}

/** What tells this release, the one its row opens, from the others of [entry]: its source in a work of several, else its language, its group and its date. */
@Composable
private fun Item.releaseWords(b: SeriesBody, entry: EntryTranslations): List<String> = b.work?.let { listOfNotNull(it.sourceLine(entry)) } ?: listOfNotNull(language?.let(::languageName), group, publishedAtMillis?.let { relativeTime(it) })

/** What leads a chapter: its number, or a book for one without, checked once read, or the mark of a picked one. */
@Composable
private fun ChapterMark(e: ShelfEntry, tone: Color) {
    Column(Modifier.widthIn(min = CHAPTER_NUMBER).testTag("chapter-number"), horizontalAlignment = Alignment.CenterHorizontally) {
        val number = e.play.entry?.number
        when {
            e.picked == true -> Icon(Icons.Default.CheckCircle, null, tint = tone)
            number == null -> Icon(Icons.AutoMirrored.Filled.MenuBook, null, tint = tone)
            else -> Text(entryNumberText(number), color = tone, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
        if (e.ui.status.watched && e.picked != true) Icon(Icons.Default.Check, null, Modifier.size(16.dp), tint = tone)
    }
}

/** The download of an entry: the button that starts it, then a mark while it waits or runs and one once it is there. */
@Composable
internal fun DownloadMark(e: RowItem) {
    val status = e.ui.status
    // why: there is nowhere to choose a playlist from a download, which is the only thing this performs
    val perform = rememberItemPerform(e.menu.perform, e.ui.item) {}
    when {
        status.downloaded -> StateMark(Icons.Default.DownloadDone)
        status.downloading -> StateMark(Icons.Default.Downloading)
        e.play.unavailable == null && e.play.type.downloadable && !status.undownloadable -> IconAction(Icons.Default.Download, stringResource(CoreRes.string.dlmenu_download), { perform(ItemOffer.Download(DownloadOffer.AVAILABLE, keepsFormat = true)) }, tint = quietTone())
    }
}

// why: the row says the state itself, so the mark has no name of its own to say twice
@Composable
private fun StateMark(icon: ImageVector) = Box(Modifier.size(Sizes.touchTarget), contentAlignment = Alignment.Center) { Icon(icon, null, tint = quietTone()) }

/** The entry has a number its title does not hold. */
private val ShelfEntry.leadsWithNumber: Boolean get() {
    val number = play.entry?.number?.let { entryNumberText(it) } ?: return false
    return !Regex("(?<![\\d.])0*${Regex.escape(number)}(?![\\d.]*\\d)").containsMatchIn(play.title)
}

/** The title led by the entry's number: "3. Someone else's voice". */
// why: a masked title says nothing, so neither does its number
private val ShelfEntry.led: String get() = play.entry?.number?.takeUnless { blurred }?.let { "${entryNumberText(it)}. $title" } ?: title

/** An episode's title and line. */
private class EpisodeWords(val title: String, val meta: String?, val shown: String?)

/** Led by the number in its season ("3. Someone else's voice"), unless the title has it already; elsewhere the line says "S1 E3". */
@Composable
private fun episodeWords(b: SeriesBody, st: ShelfState, e: ShelfEntry): EpisodeWords {
    val ref = e.play.entry
    // why: a group of the app's or the user's may hold episodes of several seasons, whose numbers repeat
    val led = e.leadsWithNumber && (st.open?.volume?.kind == VolumeKind.SOURCE || ref?.section == null)
    val shown = e.entry.shown
    val label = ref?.takeUnless { led }?.let { entryLabel(b.terms, it.section, it.number) }
    val rest = listOfNotNull(label) + if (b.work != null) shown.releaseWords(b, e.entry) else listOfNotNull(shown.publishedAtMillis?.let { relativeTime(it) }, shown.language?.let(::languageName), shown.group)
    val line = { new: String? -> (listOfNotNull(e.place, new) + rest).joinToString(" · ").ifEmpty { null } }
    return EpisodeWords(if (led) e.led else e.title, line(null), line(stringResource(CoreRes.string.series_entry_new).takeIf { e.new }))
}

/** An episode's picture with its length, dimmed and checked once watched; a picked one has the selection's mark. */
@Composable
private fun EpisodePicture(e: ShelfEntry, modifier: Modifier, tag: String) = Box(modifier) {
    val item = e.ui.item
    val status = e.ui.status
    Thumbnail(
        rememberThumbnailCandidates(item, CardShape.LANDSCAPE), item.type, Modifier.fillMaxWidth().testTag(tag), item.durationSeconds, status.watched, status.downloaded,
        badge = if (e.play.unavailable != null) stringResource(CoreRes.string.series_unavailable) else null, membersOnly = item.membersOnly, aspect = CardShape.LANDSCAPE.aspect,
        itemSource = item.source, decorative = true, pinned = e.ui.pinnedThumbnail, blurred = e.blurred,
    )
    if (e.picked == true) {
        Box(Modifier.align(Alignment.Center).size(Sizes.avatar).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

/** An episode of the open season: a card in a grid, a row led by its picture in one column. The one being watched has its title lit and says what is left of it. */
@Composable
internal fun EpisodeEntry(b: SeriesBody, st: ShelfState, entry: EntryTranslations, layout: GridLayout, open: (PlayItem) -> Unit) {
    val e = shelfEntry(b, st, entry, open) ?: return
    val words = episodeWords(b, st, e)
    val scheme = MaterialTheme.colorScheme
    val picked = e.picked == true
    CompositionLocalProvider(LocalContentColor provides if (picked) scheme.onSecondaryContainer else scheme.onSurface) {
        val tone = if (e.current && !picked) scheme.primary else LocalContentColor.current
        val outer = if (layout.list) Modifier.padding(horizontal = (layout.inset - Spacing.sm).coerceAtLeast(0.dp)) else Modifier
        EntrySurface(e, words.title, words.meta, MaterialTheme.shapes.largeIncreased, scheme.secondaryContainer.takeIf { picked }, outer.fillMaxWidth().testTag(if (e.current) "episode-current" else "episode")) { menu, openMenu ->
            val text: @Composable () -> Unit = {
                EntryTitle(e, words.title, tone)
                Spacer(Modifier.size(2.dp))
                EntryLines(e, words.shown)
            }
            if (layout.list) {
                Row(Modifier.padding(start = Spacing.sm, top = EPISODE_GAP, bottom = EPISODE_GAP), verticalAlignment = Alignment.CenterVertically) {
                    EpisodePicture(e, Modifier.width(episodeThumbnail(layout)), "row-thumb")
                    Column(Modifier.weight(1f).padding(start = Spacing.md)) { text() }
                    Box {
                        IconAction(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more), openMenu, tint = quietTone())
                        menu()
                    }
                }
            } else {
                Column(Modifier.padding(Spacing.sm)) {
                    EpisodePicture(e, Modifier.fillMaxWidth(), "card-thumb")
                    Row(Modifier.padding(top = Spacing.sm)) {
                        Column(Modifier.weight(1f)) { text() }
                        CardMenuSlot(stringResource(CoreRes.string.common_more), Spacing.sm, openMenu, menu)
                    }
                }
            }
        }
    }
}

// why: half of the 12 dp between two pictures
private val EPISODE_GAP = 6.dp

private fun episodeThumbnail(layout: GridLayout): Dp = minOf(EPISODE_THUMBNAIL, layout.width * EPISODE_THUMBNAIL_SHARE)

/** Measures like a [ChapterRow]. */
@Composable
fun ChapterSkeleton(inset: Dp) = Row(
    Modifier.fillMaxWidth().padding(horizontal = inset, vertical = Spacing.xs).testTag("chapter-skeleton").clearAndSetSemantics {}.clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainer).heightIn(min = CHAPTER_HEIGHT),
    verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.width(CHAPTER_NUMBER), contentAlignment = Alignment.Center) { SkeletonBlock(Modifier.size(24.dp)) }
    Column(Modifier.weight(1f).padding(start = Spacing.xs, end = Spacing.lg)) {
        SkeletonLines(MaterialTheme.typography.titleSmall, Modifier, 0.6f)
        SkeletonLines(MaterialTheme.typography.bodySmall, Modifier, 0.4f)
    }
}

/** Measures like an [EpisodeEntry] in [layout]. */
@Composable
internal fun EpisodeSkeleton(layout: GridLayout) {
    if (!layout.list) return SkeletonCard()
    Row(Modifier.testTag("episode-skeleton").fillMaxWidth().clearAndSetSemantics {}.padding(start = layout.inset, end = layout.inset, top = EPISODE_GAP, bottom = EPISODE_GAP), verticalAlignment = Alignment.CenterVertically) {
        ThumbnailSkeleton(MaterialTheme.shapes.medium, Modifier.width(episodeThumbnail(layout)))
        Column(Modifier.weight(1f).padding(start = Spacing.md, end = Spacing.xxl)) {
            SkeletonLines(MaterialTheme.typography.titleSmall, Modifier, 1f)
            SkeletonLines(MaterialTheme.typography.bodySmall, Modifier.padding(top = 2.dp), 0.6f)
        }
    }
}

// why: docs/ui.md, one closer row for a list of songs, which is long and read by title, so its cover is small and nothing is drawn on it

private val SONG_COVER = 48.dp
private val SONG_HEIGHT = 64.dp

/** The width of a song's length in a [SongRow] with room for a column of them. */
private val SONG_LENGTH = 56.dp

/**
 * A song in a list: its square cover, its title over who made it, and its menu. With the room for it ([wide]) the length has a column of its own, else it follows the artist. The [current]
 * one, which the player has, is lit, and a [liked] one says so.
 */
@Composable
fun SongRow(ui: MediaItemUi, menu: ItemMenuEvents, inset: Dp, wide: Boolean, liked: Boolean, current: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val item = ui.item
    val visibility = rememberVisibility(item)
    if (visibility == ContentVisibility.HIDE) return
    val blurred = visibility == ContentVisibility.BLUR
    val text = rememberCardText(item, rememberBranded(item).title)
    val title = text.title
    val targets = remember(item) { item.channelTargets(emptyList()) }
    var channels by remember(item.source, item.itemId) { mutableStateOf<List<ChannelTarget>?>(null) }
    val openCreator = rememberItemChannelAction(item, targets) { channels = it }
    val e = RowItem(item, ui, menu, if (blurred) title.masked() else title, blurred, onClick, openCreator = openCreator, translated = text.translated)
    val scheme = MaterialTheme.colorScheme
    val length = item.durationSeconds?.takeIf { it > 0 }?.let { formatTime(it * 1000) }
    val line = listOfNotNull(item.creatorName, length.takeUnless { wide }).joinToString(" · ").ifEmpty { null }
    val likedLabel = stringResource(CoreRes.string.playlists_liked)
    CompositionLocalProvider(LocalContentColor provides if (current) scheme.onSecondaryContainer else scheme.onSurface) {
        EntrySurface(
            e,
            e.title,
            listOfNotNull(line, length.takeIf { wide }, likedLabel.takeIf { liked }).joinToString(" · ").ifEmpty { null },
            MaterialTheme.shapes.medium,
            scheme.secondaryContainer.takeIf { current },
            // why: the cover stands on the page's margin, with the row's own box around it
            modifier.padding(horizontal = (inset - Spacing.sm).coerceAtLeast(0.dp)).fillMaxWidth().testTag(if (current) "song-current" else "song-row"),
        ) { itemMenu, openMenu ->
            Row(Modifier.heightIn(min = SONG_HEIGHT).padding(start = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Thumbnail(
                    rememberThumbnailCandidates(item, CardShape.SQUARE), item.type, Modifier.width(SONG_COVER).testTag("row-thumb"), shape = MaterialTheme.shapes.small, aspect = CardShape.SQUARE.aspect,
                    itemSource = item.source, decorative = true, pinned = ui.pinnedThumbnail, blurred = blurred, typeBadge = false,
                )
                Column(Modifier.weight(1f).padding(horizontal = Spacing.md, vertical = Spacing.sm)) {
                    EntryTitle(e, e.title, if (current) litAccent() else LocalContentColor.current)
                    if (line != null) {
                        AiMarked(text.translated) {
                            Text(
                                if (blurred) line.masked() else line,
                                Modifier.channelClick(item, openCreator).sfwBlur(blurred),
                                color = quietTone(),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (ui.status.downloaded) SongMark(Icons.Default.DownloadDone)
                if (liked) SongMark(Icons.Default.Favorite)
                if (wide) Text(length.orEmpty(), Modifier.widthIn(min = SONG_LENGTH).clearAndSetSemantics {}, color = quietTone(), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
                Box {
                    IconAction(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more), openMenu, tint = quietTone())
                    itemMenu()
                }
            }
        }
    }
    channels?.let { ChannelListScreen(it, blurred, onDismiss = { channels = null }) }
}

// why: the row says the state itself, so the mark has no name of its own to say twice
@Composable
private fun SongMark(icon: ImageVector) = Icon(icon, null, Modifier.padding(horizontal = Spacing.xs).size(20.dp), tint = quietTone())
