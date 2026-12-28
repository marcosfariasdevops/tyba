package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem

/** This item with the stricter of its own rating and the one its [detail] gives, which may come only once it plays. */
internal fun PlayItem.ratedBy(detail: Detail?): PlayItem = copy(contentRating = listOfNotNull(contentRating, detail?.item?.contentRating).maxOrNull())

/** What plays as the content gate judges it: the item with the stricter of its ratings. */
public fun NowPlaying.rated(): PlayItem = item.ratedBy(detail)

/** The rating that a queue masks [row] by: the stricter of its own and that of what plays, when it is that item. */
public fun NowPlaying?.ratingOf(row: ItemRow): ContentRating? {
    val same = this?.takeIf { it.item.source == row.source && it.item.itemId == row.itemId }
    return listOfNotNull(row.contentRating, same?.rated()?.contentRating).maxOrNull()
}

/**
 * Whether what stands over the app's tabs (the mini players, the reader's player bar) or outside the app (the media session, the lock screen) may
 * name what plays (docs/ui.md, "SFW toggle"): not when this gate blurs or hides it. The open player shows it all the same, but its item menu,
 * its row in the player's lists and what AI translates of it go by this.
 */
public fun ContentGate.mayName(playing: NowPlaying): Boolean = mayName(playing.rated())
