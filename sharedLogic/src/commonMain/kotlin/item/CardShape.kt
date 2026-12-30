package io.gitlab.marcosfariasdev.tyba.sharedlogic.item

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind

/** The shape of an item's art on a card or row, and of the skeleton that stands in for it while it loads. */
public enum class CardShape(
    /** Width over height. */
    public val aspect: Float,
) {
    /** A 16:9 frame: videos and live streams. */
    LANDSCAPE(16f / 9f),

    /** A 2:3 cover: comics, books, and any series or whole work (a film) that is not audio. */
    PORTRAIT(2f / 3f),

    /** Square cover art: music, podcasts and audiobooks, as items and as series. */
    SQUARE(1f),
}

/**
 * The one rule that maps an item to its card shape, so the same media looks the same on every screen. Square art wins even for a series (an
 * album or a podcast show has a square cover); a series or a whole work of any other type gets a portrait cover, like comics and books.
 */
public fun cardShape(type: ContentType, kind: ItemKind = ItemKind.MEDIA): CardShape = when {
    type.squareArt -> CardShape.SQUARE
    type.portraitArt || kind != ItemKind.MEDIA -> CardShape.PORTRAIT
    else -> CardShape.LANDSCAPE
}

/** This item's card shape ([cardShape]). */
public val Item.cardShape: CardShape get() = cardShape(type, kind)

/** This item's card shape ([cardShape]). */
public val PlayItem.cardShape: CardShape get() = cardShape(type, kind)
