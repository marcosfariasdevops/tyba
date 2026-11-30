package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ApiV16Test {
    private fun sz(w: List<Int?>) = w.map { SizedImage("u${it ?: "x"}", it) }
    private val sizes = sz(listOf(120, 320, 480, 640, 1280))

    @Test fun minApi() {
        requireLoadable(manifest(minApi = "1.16.0"))
        requireLoadable(manifest(minApi = "1.15.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.35.0")) }
    }

    @Test fun pick() {
        val t = ImageKind.THUMBNAIL
        assertEquals("u320", pickImage(sizes, t, ImageQuality.LOW))
        assertEquals("u640", pickImage(sizes, t, ImageQuality.MEDIUM))
        assertEquals("u1280", pickImage(sizes, t, ImageQuality.HIGH))
        assertEquals("u1280", pickImage(sizes, t, ImageQuality.ORIGINAL))
        // tie: AVATAR LOW target 88 is 48 from both 40 and 136
        assertEquals("u136", pickImage(sz(listOf(40, 136)), ImageKind.AVATAR, ImageQuality.LOW))
        assertEquals("ux", pickImage(sz(listOf(null, null)), t, ImageQuality.HIGH))
        assertNull(pickImage(emptyList(), t, ImageQuality.HIGH))
    }

    private val code = """
    globalThis.extension = {
      uploads: () => ({ items: [
        { id: "a", type: "video", title: "t", url: "https://example.org/a", thumbnail: "single",
          thumbnails: [{ url: "t320", width: 320 }, { url: "t1280", width: 1280 }],
          creator: { id: "c", name: "n", avatars: [{ url: "a88", width: 88 }, { url: "a176", width: 176 }] } },
        { id: "b", type: "video", title: "t", url: "https://example.org/b", thumbnail: "only" } ] }),
      creator: () => ({ id: "c", name: "n", url: "https://example.org/c", banner: "b", banners: [{ url: "b1060", width: 1060 }, { url: "b2560", width: 2560 }] }),
    };
    """

    private suspend fun rt(p: ImagePrefs = ImagePrefs()) = ExtensionRuntime.load(VerifiedExtension(manifest(minApi = "1.16.0"), code), { error("no http") }, MemoryStore(), images = p)

    @Test fun runtimePicks() = runTest {
        rt().use { r ->
            val (a, b) = r.uploads("c").items
            assertEquals("t320", a.thumbnail)
            assertEquals("a176", a.creator?.avatar)
            assertEquals("only", b.thumbnail)
            assertEquals("b2560", r.creator("c").banner)
        }
        rt(ImagePrefs(mapOf(ImageKind.THUMBNAIL to ImageQuality.ORIGINAL, ImageKind.BANNER to ImageQuality.LOW))).use { r ->
            assertEquals("t1280", r.uploads("c").items.first().thumbnail)
            assertEquals("b1060", r.creator("c").banner)
        }
    }

    @Test fun prefsRoundTrip() = runTest {
        val lib = testLibrary()
        assertEquals(ImageQuality.MEDIUM, lib.imagePrefs().first()[ImageKind.THUMBNAIL])
        lib.set(imageQualityPref(ImageKind.THUMBNAIL), ImageQuality.ORIGINAL)
        assertEquals(ImageQuality.ORIGINAL, lib.imagePrefs().first()[ImageKind.THUMBNAIL])
        lib.set(imageQualityPref(ImageKind.THUMBNAIL), ImageQuality.MEDIUM)
        assertEquals(ImageQuality.MEDIUM, lib.imagePrefs().first()[ImageKind.THUMBNAIL])
    }
}
