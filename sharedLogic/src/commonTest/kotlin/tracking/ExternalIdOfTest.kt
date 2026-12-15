package io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ExternalRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LocalKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.externalIdOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.hashPrefix
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ExternalIdOfTest {
    private val uc = "UC_x5XG1OV2P6uZZ5FSM9Ttw"

    @Test fun aYouTubeChannelUrlGivesItsId() {
        val want = ExternalRef("youtube", uc)
        for (u in listOf(
            "https://www.youtube.com/channel/$uc",
            "http://youtube.com/channel/$uc",
            "https://m.youtube.com/channel/$uc",
            "https://www.youtube.com/channel/$uc/videos",
            "https://www.youtube.com/channel/$uc?si=abc",
            "https://www.youtube.com/channel/$uc/",
        )) {
            assertEquals(want, externalIdOf(u), u)
        }
    }

    @Test fun otherYouTubeShapesGiveNothing() {
        for (u in listOf(
            "https://www.youtube.com/@name", "https://www.youtube.com/user/name", "https://www.youtube.com/c/name", "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://youtu.be/dQw4w9WgXcQ", "https://www.youtube.com/channel/UCshort", "https://www.youtube.com/channel/XX_x5XG1OV2P6uZZ5FSM9Ttw", "https://www.youtube.com/channel/",
            "https://example.com/channel/$uc",
        )) {
            assertNull(externalIdOf(u), u)
        }
    }

    @Test fun aTwitchLoginIsLowercased() {
        for (u in listOf("https://www.twitch.tv/Shroud", "http://twitch.tv/shroud", "https://m.twitch.tv/SHROUD/", "https://www.twitch.tv/shroud/videos", "https://www.twitch.tv/shroud?sr=a", "https://www.twitch.tv/shroud/clip/FunnySlug")) {
            assertEquals(ExternalRef("twitch", "shroud"), externalIdOf(u), u)
        }
        assertEquals(ExternalRef("twitch", "a_b_1"), externalIdOf("https://twitch.tv/A_B_1"))
    }

    @Test fun reservedTwitchPathsAndBadLoginsGiveNothing() {
        for (p in listOf("directory", "videos", "settings", "p", "search", "downloads", "jobs", "store", "turbo", "subscriptions", "inventory", "wallet", "friends", "messages", "drops", "prime", "login", "signup", "privacy", "legal", "team", "moderator", "popout")) {
            assertNull(externalIdOf("https://www.twitch.tv/$p"), p)
        }
        assertNull(externalIdOf("https://www.twitch.tv/directory/game/Art"))
        assertNull(externalIdOf("https://clips.twitch.tv/FunnySlug"))
        assertNull(externalIdOf("https://www.twitch.tv/"))
        assertNull(externalIdOf("https://www.twitch.tv/" + "a".repeat(26)))
        assertNull(externalIdOf("https://www.twitch.tv/bad-login"))
    }

    @Test fun anythingElseGivesNothing() {
        for (u in listOf("", "not a url", "https://example.org/feed.xml", "ftp://www.twitch.tv/shroud", "https://nottwitch.tv/shroud", "https://twitch.tv.evil.com/shroud")) assertNull(externalIdOf(u), u)
    }

    @Test fun hashPrefixIsTheFirstFiveHexOfSha256() {
        assertEquals("cc724", hashPrefix("youtube", uc))
        assertEquals("7acf5", hashPrefix("twitch", "shroud"))
        assertEquals(5, hashPrefix("mal", "1").length)
    }

    @Test fun parseSplitsAtTheFirstColon() {
        assertEquals(ExternalRef("mal", "1"), ExternalRef.parse("mal:1"))
        assertEquals(ExternalRef("isbn", "978:0"), ExternalRef.parse("isbn:978:0"))
        assertNull(ExternalRef.parse("nocolon"))
        assertNull(ExternalRef.parse(":1"))
        assertNull(ExternalRef.parse("mal:"))
        assertNull(ExternalRef.parse(" :1"))
        assertEquals("mal:1", ExternalRef("mal", "1").toString())
    }

    @Test fun localKeysAreStableStrings() {
        assertEquals("tracked|src|s1", LocalKeys.tracked("src", "s1"))
        assertEquals("entry|src|i1", LocalKeys.entry("src", "i1"))
        assertEquals("member|CHANNEL|youtube|UCa", LocalKeys.member(MemberKey("youtube", SubscriptionKind.CHANNEL, "UCa")))
        assertEquals("member|SERIES|x.ext|m", LocalKeys.member(MemberKey("x.ext", SubscriptionKind.SERIES, "m")))
    }
}
