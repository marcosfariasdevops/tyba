package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction as ItemOffer

/** One line of the item menu: an action, or a few behind a submenu. */
sealed interface MenuLine {
    /** The releases of an entry to pick from. */
    data object Versions : MenuLine

    /** The action at [index] of those the list adds. */
    data class Own(val index: Int) : MenuLine

    data class Offer(val action: ItemOffer) : MenuLine

    /** A download with a format to choose. */
    data class Downloads(val video: ItemOffer.Download, val audio: ItemOffer.Download) : MenuLine

    /** Like and dislike. */
    data class Rate(val votes: List<ItemOffer.Builtin>) : MenuLine

    data object ShowOriginal : MenuLine

    data object ShowTranslation : MenuLine

    /** Who translated the title and when. */
    data object AboutTranslation : MenuLine

    data object Thumbnail : MenuLine

    /** Who made the item, or the series of an entry. */
    data object Creator : MenuLine
}

/** What a menu has besides the actions offered on its item: how many the list adds ([own]), and which of the other lines it can show. */
data class MenuExtras(
    val own: Int = 0,
    val versions: Boolean = false,
    val original: Boolean = false,
    val translation: Boolean = false,
    val thumbnail: Boolean = false,
    val creator: Boolean = false,
    val about: Boolean = false,
)

/**
 * The groups of the item menu, by [type] of media (docs/ui.md): what the list adds, what a person does with the item now, what keeps it, and where it leads.
 * Every offer has a place in every type; a group with nothing in it is left out.
 */
fun itemMenuGroups(type: ContentType, offered: List<ItemOffer>, extras: MenuExtras): List<List<MenuLine>> {
    val votes = offered.filterIsInstance<ItemOffer.Builtin>().filter { it.playlist != BuiltinPlaylist.WATCH_LATER }
    val downloads = offered.filterIsInstance<ItemOffer.Download>()

    fun offers(pick: (ItemOffer) -> Boolean): List<MenuLine> = offered.filter(pick).map { MenuLine.Offer(it) }

    fun extra(line: MenuLine, shown: Boolean): List<MenuLine> = if (shown) listOf(line) else emptyList()

    val queue = offers { it is ItemOffer.PlayNext } + offers { it is ItemOffer.Queue } + offers { it is ItemOffer.WatchQueue } +
        offers { it is ItemOffer.Builtin && it.playlist == BuiltinPlaylist.WATCH_LATER }
    val video = downloads.singleOrNull { !it.audioOnly }
    val audio = downloads.singleOrNull { it.audioOnly }
    val download = if (video != null && audio != null) listOf(MenuLine.Downloads(video, audio)) else offers { it is ItemOffer.Download }
    val watched = offers { it is ItemOffer.Watched }
    val save = offers { it is ItemOffer.SaveToPlaylist } + offers { it is ItemOffer.AddToLibrary }
    // why: a song is liked often, so its votes stay a step closer than a video's
    val rate = if (votes.size > 1 && type != ContentType.MUSIC) listOf(MenuLine.Rate(votes)) else votes.map { MenuLine.Offer(it) }
    val versions = extra(MenuLine.Versions, extras.versions)
    val leads = extra(MenuLine.ShowOriginal, extras.original) + extra(MenuLine.ShowTranslation, extras.translation) + extra(MenuLine.AboutTranslation, extras.about) +
        extra(MenuLine.Thumbnail, extras.thumbnail && (type == ContentType.VIDEO || type == ContentType.LIVE)) +
        extra(MenuLine.Creator, extras.creator) + offers { it is ItemOffer.HideChannel } + offers { it is ItemOffer.OpenInBrowser }
    val media = when {
        type.readable -> listOf(versions + download + watched + queue, save + rate + leads)
        type == ContentType.MUSIC -> listOf(versions + queue, rate + save + download + watched, leads)
        else -> listOf(versions + queue, download + watched + save + rate, leads)
    }
    return (listOf(List(extras.own) { MenuLine.Own(it) }) + media).filter { it.isNotEmpty() }
}
