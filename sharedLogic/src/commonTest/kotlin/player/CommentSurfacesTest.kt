package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.commentsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CommentsBelowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CommentSurfacesTest {
    private val full = setOf(Capability.CHAT, Capability.TIMED_COMMENTS)
    private val withComments = "globalThis.extension = { comments() { return { items: [] }; } };"
    private val without = "globalThis.extension = { search() { return { items: [] }; } };"

    private suspend fun library(id: String = "src", caps: Set<Capability> = full, code: String = withComments): Library {
        val l = testLibrary()
        val keys = Keys()
        val repo = "https://repo.test/index.json"
        l.db.extensions().insertRepos(listOf(Repo(repo, Base64.encode(keys.public))))
        val mb = lenientJson.encodeToString(Manifest(id, id, "1.0.0", "2.0.0", listOf("example.org"), caps, audience = Audience.GENERAL))
        l.db.extensions().upsertInstalled(InstalledExtension(id, repo, id, "1.0.0", mb, code, keys.sign(mb.encodeToByteArray(), code.encodeToByteArray()), installedAtMillis = 10L))
        return l
    }

    private suspend fun Library.surfaces(live: Boolean = false, source: String = "src") = streams.commentSurfaces(source, null, live).first()

    @Test fun onDemandItemGetsBelowAndTimedButNotChat() = runTest {
        val s = library().surfaces()
        assertTrue(s.below.on && s.timed.on)
        assertEquals(SurfaceOff.LIVE, s.chat.off)
    }

    @Test fun liveItemGetsChatOnly() = runTest {
        val s = library().surfaces(live = true)
        assertTrue(s.chat.on)
        assertEquals(SurfaceOff.LIVE, s.below.off)
        assertEquals(SurfaceOff.LIVE, s.timed.off)
    }

    @Test fun aSourceThatCannotHasNothingOn() = runTest {
        val s = library(caps = emptySet(), code = without).surfaces()
        assertEquals(listOf(SurfaceOff.UNSUPPORTED), listOf(s.below.off, s.chat.off, s.timed.off).distinct())
        assertEquals(SurfaceOff.UNSUPPORTED, library(caps = emptySet(), code = without).surfaces(live = true).chat.off)
    }

    @Test fun anUninstalledSourceHasNothing() = runTest {
        val s = library().surfaces(source = "other")
        assertEquals(listOf(SurfaceOff.UNSUPPORTED), listOf(s.below.off, s.chat.off, s.timed.off).distinct())
    }

    @Test fun theSourceSwitchTurnsOffBelowOnly() = runTest {
        val l = library()
        l.set(commentsPref("src"), false)
        val s = l.surfaces()
        assertEquals(SurfaceOff.SOURCE_SWITCH, s.below.off)
        assertTrue(s.timed.on)
        assertTrue(l.surfaces(live = true).chat.on)
    }

    @Test fun theGlobalSwitchTurnsOffBelowOnly() = runTest {
        val l = library()
        l.set(CommentsBelowPref, false)
        val s = l.surfaces()
        assertEquals(SurfaceOff.GLOBAL_SWITCH, s.below.off)
        assertTrue(s.timed.on)
        assertTrue(l.surfaces(live = true).chat.on)
    }

    @Test fun theGlobalSwitchWinsOverTheSourceSwitchAndRestoresIt() = runTest {
        val l = library()
        l.set(commentsPref("src"), false)
        l.set(CommentsBelowPref, false)
        assertEquals(SurfaceOff.GLOBAL_SWITCH, l.surfaces().below.off)
        l.set(CommentsBelowPref, true)
        assertEquals(SurfaceOff.SOURCE_SWITCH, l.surfaces().below.off)
        l.set(commentsPref("src"), true)
        assertTrue(l.surfaces().below.on)
    }

    @Test fun theGlobalSwitchLeavesTheSourcesChoiceAlone() = runTest {
        val l = library()
        l.set(CommentsBelowPref, false)
        val s = l.surfaces()
        assertTrue(s.sourceSwitch)
        assertEquals(false, s.belowSwitch)
    }

    @Test fun liveBeatsTheSwitches() = runTest {
        val l = library()
        l.set(CommentsBelowPref, false)
        assertEquals(SurfaceOff.LIVE, l.surfaces(live = true).below.off)
    }

    @Test fun liveIsTheEnginesFlagOrTheItemsType() {
        fun np(type: ContentType, live: Boolean = false) = NowPlaying(PlayItem("s", "i", type, "t", "u"), live = live)
        assertTrue(isLive(np(ContentType.LIVE)))
        assertTrue(isLive(np(ContentType.VIDEO, live = true)))
        assertFalse(isLive(np(ContentType.VIDEO)))
    }
}
