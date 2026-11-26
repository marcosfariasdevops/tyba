package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MusicPlayerTest {
    private fun np(type: ContentType, audioOnly: Boolean, category: String? = null) = NowPlaying(
        PlayItem("s", "1", type, "T", "https://x/1"),
        audioOnly = audioOnly,
        detail = category?.let { Detail(Item("1", ContentType.VIDEO, "T", "https://x/1"), category = it) },
    )

    @Test fun musicAudioOnlyGetsTheMusicPlayer() {
        assertTrue(np(ContentType.MUSIC, audioOnly = true).showsMusicPlayer)
        assertTrue(np(ContentType.VIDEO, audioOnly = true, category = "music").showsMusicPlayer)
    }

    @Test fun videoOrNonMusicKeepsTheVideoPlayer() {
        assertFalse(np(ContentType.MUSIC, audioOnly = false).showsMusicPlayer)
        assertFalse(np(ContentType.PODCAST, audioOnly = true).showsMusicPlayer)
        assertFalse(np(ContentType.VIDEO, audioOnly = true, category = "Gaming").showsMusicPlayer)
    }
}
