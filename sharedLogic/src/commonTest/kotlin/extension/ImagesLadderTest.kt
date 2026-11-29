package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import kotlin.test.Test
import kotlin.test.assertEquals

class ImagesLadderTest {
    private fun s(w: List<Int?>) = w.map { SizedImage("u${it ?: "x"}", it) }
    private val three = s(listOf(320, 640, 1280)).map { it }

    @Test fun mediumPicksThenNarrower() = assertEquals(listOf("u640", "u320"), imageLadder(three, ImageKind.THUMBNAIL, ImageQuality.MEDIUM))

    @Test fun originalTakesAllWidestFirst() = assertEquals(listOf("u1280", "u640", "u320"), imageLadder(three, ImageKind.THUMBNAIL, ImageQuality.ORIGINAL))

    @Test fun lowHasNothingNarrower() = assertEquals(listOf("u320"), imageLadder(three, ImageKind.THUMBNAIL, ImageQuality.LOW))

    @Test fun noWidthsKeepsListOrder() = assertEquals(
        listOf("a", "b"),
        imageLadder(listOf(SizedImage("a", null), SizedImage("b", null)), ImageKind.THUMBNAIL, ImageQuality.HIGH),
    )

    @Test fun emptyGivesEmpty() = assertEquals(emptyList(), imageLadder(emptyList(), ImageKind.THUMBNAIL, ImageQuality.HIGH))

    @Test fun duplicatesAppearOnce() = assertEquals(
        listOf("u640", "u320"),
        imageLadder(listOf(SizedImage("u640", 640), SizedImage("u320", 320), SizedImage("u320", 320), SizedImage("u640", 640)), ImageKind.THUMBNAIL, ImageQuality.MEDIUM),
    )
}
