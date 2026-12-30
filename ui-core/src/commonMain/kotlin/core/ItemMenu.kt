package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorPosition
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ChannelTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.channelLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.channelTargets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.hasDuration
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.LARGE_TEXT
import io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs.ChannelListScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs.SaveToPlaylistScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs.ThumbnailVariantsScreen
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_about
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_download
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_play_next
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_artist
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_audio_only
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_author
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_later_short
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_original_file
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_queue_short
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_rate
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_thumbnail
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_disliked
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_liked
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import io.gitlab.marcosfariasdev.tyba.uicore.resources.title_language_show_original
import io.gitlab.marcosfariasdev.tyba.uicore.resources.title_language_show_translation
import io.gitlab.marcosfariasdev.tyba.uicore.resources.type_video
import kotlinx.coroutines.flow.flowOf
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction as ItemOffer

internal val MENU_WIDTH = 280.dp
private val HEADER_ART = 48.dp

/** The text size from which an item's trailing words go under its label, where both no longer fit one line. */
private const val STACKED_FONT_SCALE = 1.3f

/** Whether menus are bottom sheets here: on touch, and in a window without a rail. */
@Composable
@ReadOnlyComposable
private fun menusAreSheets(): Boolean = !LocalShell.current.rail || !LocalDesktop.current

/**
 * The one item menu: a header with the art, the title and one line, then the groups [itemMenuGroups] sorts what [menu] (a ViewModel's `ItemActions.menuEvents`)
 * offers into, with [extra] first. A menu at the pointer on desktop and a bottom sheet on touch, where a submenu opens in place. [menuSection] draws the item
 * for an entry's releases ([EntryLanguagesSection]); [blurred] masks the header of an item whose own rating would not.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    item: PlayItem,
    menu: ItemMenuEvents,
    extra: List<ItemAction> = emptyList(),
    queueActions: Boolean = true,
    creatorLink: Boolean = true,
    menuSection: (@Composable ColumnScope.(dismiss: () -> Unit) -> Unit)? = null,
    copies: List<FeedItem> = emptyList(),
    blurred: Boolean = false,
    onDialog: (Boolean) -> Unit = {},
) {
    val masked = blurred || rememberVisibility(item) == ContentVisibility.BLUR
    val targets = remember(item, copies) { item.channelTargets(copies) }
    var channelsDialog by remember(item.source, item.itemId) { mutableStateOf<List<ChannelTarget>?>(null) }
    val channel = if (creatorLink) rememberItemChannelAction(item, targets) { channelsDialog = it } else null
    var saving by remember { mutableStateOf(false) }
    val perform = rememberItemPerform(menu.perform, item) { saving = true }
    val context = ItemContext.Menu(queueActions, creatorLink)
    var variantsOpen by remember { mutableStateOf(false) }
    val titleLanguages = LocalTitleLanguages.current
    val itemKey = titleLanguageKey(item.source, item.itemId)
    val picked by remember(titleLanguages, itemKey) { titleLanguages?.picked(itemKey) ?: flowOf<String?>(null) }.collectAsStateWithLifecycle(null)
    val pickedTitle by remember(titleLanguages, itemKey) { titleLanguages?.pickedTitle(itemKey) ?: flowOf<String?>(null) }.collectAsStateWithLifecycle(null)
    var cardTitles by remember(item.source, item.itemId) { mutableStateOf<CardTitleMenu?>(null) }
    LaunchedEffect(expanded, titleLanguages, item, picked, pickedTitle) {
        cardTitles = if (expanded && titleLanguages != null) titleLanguages.cardMenu(item) else null
    }
    val translator = LocalMetadataTranslator.current
    val field = remember(item.source, item.itemId, item.kind) { titleKey(item) }
    var about by remember(item.source, item.itemId) { mutableStateOf<TranslationHistory?>(null) }
    if (expanded) {
        // why: a page that shows its originals does so for its whole list, so its items have no switch of their own
        val byAi = remember(translator, field) { translator?.state(field) ?: flowOf(null) }.collectAsStateWithLifecycle(translator?.stateNow(field)).value.takeUnless { LocalPageTitles.current.original || masked }
        val aiShown = byAi?.shown != null
        val aiHidden = byAi?.entry != null && byAi.original
        // why: read only while the menu is open; every card holds two closed menus, which ran the item's queries per card while scrolling (#434)
        val offered by remember(menu, item, context) { menu.offered(item, context) }.collectAsStateWithLifecycle(remember(menu, item, context) { menu.offeredNow(item, context) })
        val titles = cardTitles
        val actions = MenuActions(
            offer = perform,
            own = extra,
            versions = menuSection,
            showOriginal = {
                if (aiShown) {
                    translator?.showOriginal(field, true)
                } else if (titleLanguages != null && titles?.originalLanguage != null) {
                    titleLanguages.pickTitle(itemKey, titles.originalLanguage, titles.originalTitle)
                }
            },
            showTranslation = {
                if (aiHidden) {
                    translator?.showOriginal(field, false)
                } else if (titleLanguages != null && titles != null) {
                    if (titles.translationLanguage != null) titleLanguages.pickTitle(itemKey, titles.translationLanguage, titles.translationTitle) else titleLanguages.pickTitle(itemKey, null, null)
                }
            },
            thumbnail = { variantsOpen = true },
            creator = { channel?.invoke() },
            about = { about = byAi?.entry },
            dismiss = onDismiss,
        )
        // why: the dialog of thumbnails shows the pictures that the blur covers
        val extras = MenuExtras(extra.size, menuSection != null, aiShown || (!aiHidden && titles?.showOriginal == true), aiHidden || (!aiShown && titles?.showTranslation == true), thumbnail = !masked, creator = channel != null, about = aiShown)
        val groups = itemMenuGroups(item.type, offered, extras)
        val creator = remember(targets, item.creatorName) { targets.map { it.creator }.channelLabel().ifEmpty { item.creatorName.orEmpty() }.ifEmpty { null } }
        // why: a menu is a window of its own, whose input mode does not say how it was opened
        val opener = LocalInputModeManager.current
        if (menusAreSheets()) {
            ModalBottomSheet(onDismiss, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))) {
                MenuColumn(opener, onDismiss, padding = PaddingValues(start = Spacing.sm, end = Spacing.sm, bottom = Spacing.xxl)) { ItemMenuBody(item, creator, masked, groups, actions) }
            }
        } else {
            DropdownMenuPopup(true, onDismiss) { MenuColumn(opener, onDismiss, Modifier.width(MENU_WIDTH)) { ItemMenuBody(item, creator, masked, groups, actions) } }
        }
    }
    val dialog = saving || variantsOpen || about != null || channelsDialog != null
    val onDialogChange by rememberUpdatedState(onDialog)
    SideEffect(dialog) { onDialogChange(dialog) }
    if (saving) SaveToPlaylistScreen(item) { saving = false }
    if (variantsOpen) ThumbnailVariantsScreen(item, onDismiss = { variantsOpen = false })
    channelsDialog?.let { ChannelListScreen(it, masked, onDismiss = { channelsDialog = null }) }
    about?.let { AboutTranslationDialog(it) { about = null } }
}

/** What the lines of an item's menu do; [dismiss] closes it first. */
private class MenuActions(
    val offer: (ItemOffer) -> Unit,
    val own: List<ItemAction>,
    val versions: (@Composable ColumnScope.(dismiss: () -> Unit) -> Unit)?,
    val showOriginal: () -> Unit,
    val showTranslation: () -> Unit,
    val thumbnail: () -> Unit,
    val creator: () -> Unit,
    val about: () -> Unit,
    val dismiss: () -> Unit,
) {
    fun run(action: () -> Unit) {
        dismiss()
        action()
    }
}

/** The header and [groups] of an item's menu, which its column sets apart. */
@Composable
private fun ItemMenuBody(item: PlayItem, creator: String?, blurred: Boolean, groups: List<List<MenuLine>>, actions: MenuActions) {
    // why: a row of one or two tiles reads worse than the rows of a list, so fewer stay in their groups
    val quick = groups.flatten().filter { it.quick }.takeIf { it.size >= QUICK_FROM }.orEmpty()
    val rest = groups.map { it - quick.toSet() }.filter { it.isNotEmpty() }
    MenuGroup(0, rest.size + 1) { MenuHeader(item, creator, blurred) }
    if (quick.isNotEmpty()) QuickActions(quick, item, actions)
    rest.forEachIndexed { i, lines ->
        MenuGroup(i + 1, rest.size + 1) { lines.forEachIndexed { n, line -> MenuLineItem(line, item, MenuDefaults.itemShape(n, lines.size).shape, actions) } }
    }
}

/** The fewest of an item's most used actions that are drawn as tiles. */
private const val QUICK_FROM = 3

/** The actions used most on an item, which its menu has as tiles over its rows. */
private val MenuLine.quick: Boolean
    get() = when (this) {
        is MenuLine.Downloads -> true

        is MenuLine.Offer ->
            action is ItemOffer.PlayNext || action is ItemOffer.Queue || action is ItemOffer.Download ||
                (action is ItemOffer.Builtin && action.playlist == BuiltinPlaylist.WATCH_LATER)

        else -> false
    }

@Composable
private fun QuickActions(lines: List<MenuLine>, item: PlayItem, actions: MenuActions) {
    // why: as on the page, large text leaves no room for a whole word in a fourth of the width
    val perRow = if (LocalDensity.current.fontScale >= LARGE_TEXT) 2 else lines.size
    Column(verticalArrangement = Arrangement.spacedBy(TileGap)) {
        lines.chunked(perRow).forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(TileGap)) {
                row.forEachIndexed { i, line -> QuickTile(line, item, TileSlot(Modifier.weight(1f), tileShape(i, row.size)), actions) }
            }
        }
    }
}

@Composable
private fun QuickTile(line: MenuLine, item: PlayItem, slot: TileSlot, actions: MenuActions) {
    if (line is MenuLine.Downloads) {
        DownloadTile(line, item, slot, actions)
    } else if (line is MenuLine.Offer) {
        val offer = line.action
        val (label, icon) = offerLook(offer, item.type)
        val on = (offer is ItemOffer.Queue && offer.on) || (offer is ItemOffer.Builtin && offer.on)
        ActionTile(icon, stringResource(offer.short), stringResource(label), slot, { actions.run { actions.offer(offer) } }, on = on, enabled = offer !is ItemOffer.Download || offer.enabled)
    }
}

private val ItemOffer.short: StringResource
    get() = when (this) {
        ItemOffer.PlayNext -> CoreRes.string.feed_play_next
        is ItemOffer.Queue -> CoreRes.string.item_menu_queue_short
        is ItemOffer.Builtin -> CoreRes.string.item_menu_later_short
        else -> CoreRes.string.dlmenu_download
    }

/** The tile of a download with a format to choose, which opens the two. */
@Composable
private fun DownloadTile(line: MenuLine.Downloads, item: PlayItem, slot: TileSlot, actions: MenuActions) = Box(slot.modifier) {
    var open by remember { mutableStateOf(false) }
    val label = stringResource(CoreRes.string.dlmenu_download)
    ActionTile(Icons.Default.Download, label, label, TileSlot(Modifier, slot.shape), { open = true })
    DropdownMenu(open, { open = false }) {
        // why: a song or a podcast often has no picture, so its whole download is not called a video
        val (whole, icon) = if (item.type.heard) CoreRes.string.item_menu_original_file to Icons.Outlined.AudioFile else CoreRes.string.type_video to Icons.Default.Videocam
        MenuItem(stringResource(whole), icon, MenuDefaults.leadingItemShape, enabled = line.video.enabled) { actions.run { actions.offer(line.video) } }
        MenuItem(stringResource(CoreRes.string.item_menu_audio_only), Icons.Default.Headphones, MenuDefaults.trailingItemShape, enabled = line.audio.enabled) { actions.run { actions.offer(line.audio) } }
    }
}

@Composable
internal fun MenuGroup(index: Int, count: Int, content: @Composable ColumnScope.() -> Unit) = DropdownMenuGroup(
    MenuDefaults.groupShape(index, count),
    // why: a sheet has the colour of a menu's group, which would leave its groups without an edge
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    shadowElevation = if (menusAreSheets()) 0.dp else MenuDefaults.ShadowElevation,
    content = content,
)

@Composable
private fun MenuHeader(item: PlayItem, creator: String?, blurred: Boolean) {
    val shown = rememberBranded(item)
    val context = LocalPlatformContext.current
    val title = rememberCardText(item, shown.title, visible = !blurred).title
    val blurredLabel = stringResource(CoreRes.string.sfw_blurred)
    Row(Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Box(Modifier.height(HEADER_ART).aspectRatio(item.cardShape.aspect).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            shown.thumbnail?.let {
                val art = sourceImageModel(context, it, item.source)
                if (blurred) MaskedArt(art, Modifier.fillMaxSize()) else AsyncImage(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            if (blurred) Box(Modifier.matchParentSize().background(sfwScrim()))
        }
        Column(Modifier.weight(1f)) {
            Text(
                if (blurred) title.masked() else title,
                if (blurred) Modifier.clearAndSetSemantics { contentDescription = blurredLabel }.sfwBlur(true) else Modifier,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleSmall,
            )
            headerLine(item, creator)?.let {
                Text(if (blurred) it.masked() else it, Modifier.sfwBlur(blurred), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** "S2 E2 · 24:00" for an entry, "Creator · 3:34" for anything else, by what is known. */
@Composable
private fun headerLine(item: PlayItem, creator: String?): String? {
    val from = item.entry?.let { entryLabel(Terms.of(item.type), it.section, it.number) ?: it.seriesTitle } ?: creator
    val length = item.durationSeconds?.takeIf { it > 0 && item.type.hasDuration && item.type != ContentType.LIVE }
    return listOfNotNull(from, length?.let(::duration)).joinToString(" · ").ifEmpty { null }
}

/** The words for the way to who made an item: the series of an entry, else by what makers of its type of media are called. */
private fun creatorLabel(item: PlayItem): StringResource = when {
    item.entry != null -> CoreRes.string.series_open
    item.type == ContentType.MUSIC -> CoreRes.string.item_menu_artist
    item.type == ContentType.BOOK || item.type == ContentType.AUDIOBOOK || item.type == ContentType.COMIC -> CoreRes.string.item_menu_author
    else -> CoreRes.string.channel_open
}

/** Whether the item is something to listen to. */
private val ContentType.heard: Boolean get() = this == ContentType.MUSIC || this == ContentType.PODCAST || this == ContentType.AUDIOBOOK

private fun creatorIcon(item: PlayItem): ImageVector = when {
    item.entry == null -> Icons.Outlined.Person
    item.type.readable -> Icons.AutoMirrored.Filled.MenuBook
    else -> Icons.Outlined.VideoLibrary
}

@Composable
private fun ColumnScope.MenuLineItem(line: MenuLine, item: PlayItem, shape: Shape, actions: MenuActions) {
    when (line) {
        MenuLine.Versions -> actions.versions?.invoke(this, actions.dismiss)

        is MenuLine.Own -> actions.own.getOrNull(line.index)?.let { own -> MenuItem(own.label, own.icon, shape, enabled = own.enabled) { actions.run(own.onClick) } }

        is MenuLine.Offer -> OfferItem(line.action, item.type, shape, actions)

        is MenuLine.Downloads -> Submenu(stringResource(CoreRes.string.dlmenu_download), Icons.Default.Download, shape) {
            // why: a song or a podcast often has no picture, so its whole download is not called a video
            val (whole, icon) = if (item.type.heard) CoreRes.string.item_menu_original_file to Icons.Outlined.AudioFile else CoreRes.string.type_video to Icons.Default.Videocam
            MenuItem(stringResource(whole), icon, MenuDefaults.leadingItemShape, enabled = line.video.enabled) { actions.run { actions.offer(line.video) } }
            MenuItem(stringResource(CoreRes.string.item_menu_audio_only), Icons.Default.Headphones, MenuDefaults.trailingItemShape, enabled = line.audio.enabled) { actions.run { actions.offer(line.audio) } }
        }

        is MenuLine.Rate -> {
            val given = line.votes.firstOrNull { it.on }?.playlist
            val state = given?.let { if (it == BuiltinPlaylist.LIKED) CoreRes.string.playlists_liked else CoreRes.string.playlists_disliked }
            Submenu(stringResource(CoreRes.string.item_menu_rate), if (given == null) Icons.Outlined.ThumbUp else offerLook(ItemOffer.Builtin(given, on = true)).second, shape, detail = state?.let { stringResource(it) }) {
                line.votes.forEachIndexed { i, vote -> OfferItem(vote, item.type, MenuDefaults.itemShape(i, line.votes.size).shape, actions) }
            }
        }

        MenuLine.ShowOriginal -> MenuItem(stringResource(CoreRes.string.title_language_show_original), Icons.Default.Translate, shape) { actions.run(actions.showOriginal) }

        MenuLine.ShowTranslation -> MenuItem(stringResource(CoreRes.string.title_language_show_translation), Icons.Default.Translate, shape) { actions.run(actions.showTranslation) }

        MenuLine.AboutTranslation -> MenuItem(stringResource(CoreRes.string.ai_text_about), Icons.Outlined.Info, shape) { actions.run(actions.about) }

        MenuLine.Thumbnail -> MenuItem(stringResource(CoreRes.string.item_menu_thumbnail), Icons.Outlined.Image, shape) { actions.run(actions.thumbnail) }

        MenuLine.Creator -> MenuItem(stringResource(creatorLabel(item)), creatorIcon(item), shape) { actions.run(actions.creator) }
    }
}

@Composable
private fun OfferItem(action: ItemOffer, type: ContentType, shape: Shape, actions: MenuActions) {
    val (label, icon) = offerLook(action, type)
    MenuItem(stringResource(label), icon, shape, enabled = action !is ItemOffer.Download || action.enabled) { actions.run { actions.offer(action) } }
}

/** One item of a menu: [label], then [detail] and [trailing] at its end, or the detail under it in large text. [lit] marks the one whose submenu is open. */
@Composable
internal fun MenuItem(
    label: String,
    icon: ImageVector?,
    shape: Shape,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    lit: Boolean = false,
    detail: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val under = LocalDensity.current.fontScale >= STACKED_FONT_SCALE
    val colors = MaterialTheme.colorScheme
    val beside = detail.takeUnless { under }
    DropdownMenuItem(
        onClick = onClick,
        text = { Text(label) },
        shape = shape,
        modifier = modifier,
        leadingIcon = icon?.let { { Icon(it, null, Modifier.size(MenuDefaults.LeadingIconSize)) } },
        trailingContent = if (beside == null && trailing == null) {
            null
        } else {
            {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Spacing.sm, Alignment.End), Alignment.CenterVertically) {
                    if (beside != null) Text(beside, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    trailing?.invoke()
                }
            }
        },
        supportingText = detail?.takeIf { under }?.let { { Text(it) } },
        enabled = enabled,
        colors = if (lit) MenuDefaults.itemColors().copy(containerColor = colors.secondaryContainer, textColor = colors.onSecondaryContainer, leadingIconColor = colors.onSecondaryContainer, trailingIconColor = colors.onSecondaryContainer) else MenuDefaults.itemColors(),
    )
}

/**
 * An item that opens more items: beside it in a menu, or under it in a sheet. [detail] says how many or which one is set. The arrow key that points into the
 * submenu opens it and the other closes it.
 */
@Composable
internal fun Submenu(label: String, icon: ImageVector, shape: Shape, modifier: Modifier = Modifier, detail: String? = null, content: @Composable ColumnScope.() -> Unit) {
    var open by remember { mutableStateOf(false) }
    val sheet = menusAreSheets()
    val opener = LocalInputModeManager.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val opens = if (rtl) Key.DirectionLeft else Key.DirectionRight
    val closes = if (rtl) Key.DirectionRight else Key.DirectionLeft
    val item = @Composable {
        MenuItem(
            label,
            icon,
            shape,
            modifier.onKeyEvent {
                val to = when (it.key) {
                    opens -> true
                    closes -> false
                    else -> return@onKeyEvent false
                }
                if (it.type != KeyEventType.KeyDown || to == open) return@onKeyEvent false
                open = to
                true
            }.semantics {
                if (open) {
                    collapse {
                        open = false
                        true
                    }
                } else {
                    expand {
                        open = true
                        true
                    }
                }
            },
            lit = open && !sheet,
            detail = detail,
            trailing = { if (sheet) SplitArrow(open) else Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(MenuDefaults.TrailingIconSize)) },
        ) { open = !open }
    }
    if (sheet) {
        Column {
            item()
            if (open) Column(Modifier.padding(start = Spacing.xl), content = content)
        }
    } else {
        Box {
            item()
            DropdownMenuPopup(open, { open = false }, popupPositionProvider = MenuDefaults.rememberDropdownMenuPopupPositionProvider(MenuAnchorPosition.End)) {
                // why: the gap is on both sides, as the submenu opens on the other one where the window ends
                MenuColumn(opener, { open = false }, Modifier.padding(horizontal = Spacing.xs).width(MENU_WIDTH), closes) { MenuGroup(0, 1, content) }
            }
        }
    }
}

/**
 * The groups of a menu or sheet opened from the window of [opener]: they scroll where the window is shorter, Up and Down walk their items, and Escape
 * closes it, as does [back], which leads to the menu it opened from.
 */
// why: M3's popup of groups and its sheet leave the keys to their content
@Composable
internal fun MenuColumn(opener: InputModeManager, onClose: () -> Unit, modifier: Modifier = Modifier, back: Key? = null, padding: PaddingValues = PaddingValues(), content: @Composable ColumnScope.() -> Unit) {
    val focus = LocalFocusManager.current
    val input = LocalInputModeManager.current
    val menu = remember { FocusRequester() }
    var placed by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    var onItem by remember { mutableStateOf(false) }

    fun step(direction: FocusDirection) {
        input.requestInputMode(InputMode.Keyboard)
        focus.moveFocus(direction)
        if (!focused) {
            // why: a sheet has a handle beside its items, where the arrow keys would end
            menu.requestFocus()
            focus.moveFocus(FocusDirection.Next)
        } else if (!onItem) {
            // why: the menu itself is between its last item and its first one
            focus.moveFocus(direction)
        }
    }
    // why: the window of a menu refuses the focus before its first layout, and the first key would then do nothing
    SideEffect(placed) {
        if (placed) {
            menu.requestFocus()
            // why: a menu opened by mouse or touch lights no item, and one opened by key starts at its first (MENU-11)
            if (opener.inputMode == InputMode.Keyboard) step(FocusDirection.Next)
        }
    }
    Column(
        modifier.onPlaced { placed = true }.onKeyEvent {
            if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
            when (it.key) {
                Key.DirectionDown -> step(FocusDirection.Next)
                Key.DirectionUp -> step(FocusDirection.Previous)
                Key.Escape, back -> onClose()
                else -> return@onKeyEvent false
            }
            true
        }.focusRequester(menu).onFocusChanged {
            focused = it.hasFocus
            onItem = it.hasFocus && !it.isFocused
        }
            // why: the menu holds the focus until a key is pressed, and is no stop among its items after that
            .focusProperties { canFocus = !onItem }.focusTarget().verticalScroll(rememberScrollState()).padding(padding),
        verticalArrangement = Arrangement.spacedBy(MenuDefaults.GroupSpacing),
        content = content,
    )
}
