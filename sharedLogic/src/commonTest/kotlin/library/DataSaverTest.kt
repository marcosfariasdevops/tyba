package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.imageQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Quality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.QualityPref
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DataSaverTest {
    @Test fun unsetFollowsWifiChoices() = runTest {
        val lib = testLibrary()
        lib.set(QualityPref, Quality.Max(720))
        lib.set(AudioQualityPref, AudioQuality.MEDIUM)
        lib.device.metered.value = true
        assertEquals(Quality.Max(720), lib.playbackQuality())
        assertEquals(AudioQuality.MEDIUM, lib.playbackAudioQuality())
        assertEquals(ImageQuality.MEDIUM, lib.currentImagePrefs()[ImageKind.THUMBNAIL])
    }

    @Test fun meteredOverridesApplyOnlyWhenMetered() = runTest {
        val lib = testLibrary()
        lib.set(imageQualityPref(ImageKind.BANNER), ImageQuality.ORIGINAL)
        lib.set(MeteredQualityPref, Quality.Max(360))
        lib.set(MeteredAudioQualityPref, AudioQuality.LOW)
        lib.set(meteredImagePref(ImageKind.THUMBNAIL), ImageQuality.LOW)
        assertEquals(Quality.Max(1080), lib.playbackQuality())
        assertEquals(AudioQuality.HIGH, lib.playbackAudioQuality())
        assertEquals(ImageQuality.MEDIUM, lib.currentImagePrefs()[ImageKind.THUMBNAIL])
        lib.device.metered.value = true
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
        lib.device.metered.value = true
        assertTrue(lib.networkImagesBlocked().first())
        lib.set(MeteredImagesOffPref, false)
        assertFalse(lib.networkImagesBlocked().first())
    }
}
