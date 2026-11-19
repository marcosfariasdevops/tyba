package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.core.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.core.extension.setImageQuality
import io.gitlab.marcosfariasdev.tyba.core.player.AudioQuality
import io.gitlab.marcosfariasdev.tyba.core.player.Quality
import io.gitlab.marcosfariasdev.tyba.core.player.setDefaultAudioQuality
import io.gitlab.marcosfariasdev.tyba.core.player.setDefaultQuality
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DataSaverTest {
    @Test fun unsetFollowsWifiChoices() = runTest {
        val lib = testLibrary()
        lib.setDefaultQuality(Quality.Max(720))
        lib.setDefaultAudioQuality(AudioQuality.MEDIUM)
        lib.metered.value = true
        assertEquals(Quality.Max(720), lib.playbackQuality())
        assertEquals(AudioQuality.MEDIUM, lib.playbackAudioQuality())
        assertEquals(ImageQuality.MEDIUM, lib.currentImagePrefs()[ImageKind.THUMBNAIL])
    }

    @Test fun meteredOverridesApplyOnlyWhenMetered() = runTest {
        val lib = testLibrary()
        lib.setImageQuality(ImageKind.BANNER, ImageQuality.ORIGINAL)
        lib.set(MeteredQualityPref, Quality.Max(360))
        lib.set(MeteredAudioQualityPref, AudioQuality.LOW)
        lib.set(meteredImagePref(ImageKind.THUMBNAIL), ImageQuality.LOW)
        assertEquals(Quality.Max(1080), lib.playbackQuality())
        assertEquals(AudioQuality.HIGH, lib.playbackAudioQuality())
        assertEquals(ImageQuality.MEDIUM, lib.currentImagePrefs()[ImageKind.THUMBNAIL])
        lib.metered.value = true
        assertEquals(Quality.Max(360), lib.playbackQuality())
        assertEquals(AudioQuality.LOW, lib.playbackAudioQuality())
        assertEquals(ImageQuality.LOW, lib.currentImagePrefs()[ImageKind.THUMBNAIL])
        assertEquals(ImageQuality.ORIGINAL, lib.currentImagePrefs()[ImageKind.BANNER])
        lib.set(MeteredQualityPref, null)
        assertEquals(Quality.Max(1080), lib.playbackQuality())
    }

    @Test fun imagesBlockedOnlyWhenMeteredAndSwitchedOff() = runTest {
        val lib = testLibrary()
        lib.set(MeteredImagesOffPref, true)
        assertFalse(lib.networkImagesBlocked().first())
        lib.metered.value = true
        assertTrue(lib.networkImagesBlocked().first())
        lib.set(MeteredImagesOffPref, false)
        assertFalse(lib.networkImagesBlocked().first())
    }
}
