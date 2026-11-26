package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedui.player.playerCreatorAvatar
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlayerCreatorAvatarTest {
    private val play = PlayItem("s", "i", ContentType.VIDEO, "t", "u", creatorId = "c", creatorName = "Chan")
    private val subs = listOf(Subscription("s", "c", "Chan", avatar = "https://img/sub.png"), Subscription("s", "other", "X", avatar = "https://img/x.png"))

    @Test fun fallsBackToTheSubscriptionAvatarBeforeTheDetailLoads() =
        assertEquals("https://img/sub.png", playerCreatorAvatar(NowPlaying(play), subs))

    @Test fun prefersTheDetailsOwnCreatorAvatar() {
        val detail = Detail(Item("i", ContentType.VIDEO, "t", "u", creator = CreatorRef("c", "Chan", "https://img/detail.png")))
        assertEquals("https://img/detail.png", playerCreatorAvatar(NowPlaying(play, detail = detail), subs))
    }

    @Test fun noAvatarWhenNeitherKnowsTheChannel() =
        assertNull(playerCreatorAvatar(NowPlaying(play), emptyList()))
}
