package io.gitlab.marcosfariasdev.tyba.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class EpisodesTest {
    @Test fun wholeNumbersLoseTheirDecimal() = assertEquals("3", episodeNumberText(3.0))

    @Test fun specialsKeepTheirDecimal() = assertEquals("12.5", episodeNumberText(12.5))
}
