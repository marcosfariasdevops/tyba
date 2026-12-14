package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.imageQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MeteredAudioQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MeteredImagesOffPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MeteredQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.currentImagePrefs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.meteredImagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.playbackAudioQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.playbackQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Quality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.QualityPref
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DataSaverTest {
    @Test fun unsetFollowsWifiChoices() = runTest {
        val lib = testGraph()
        lib.prefs.set(QualityPref, Quality.Max(720))
        lib.prefs.set(AudioQualityPref, AudioQuality.MEDIUM)
        lib.device.metered.value = true
        assertEquals(Quality.Max(720), lib.prefs.playbackQuality(lib.device.metered.value))
        assertEquals(AudioQuality.MEDIUM, lib.prefs.playbackAudioQuality(lib.device.metered.value))
        assertEquals(ImageQuality.MEDIUM, lib.prefs.currentImagePrefs(lib.device.metered.value)[ImageKind.THUMBNAIL])
    }

    @Test fun meteredOverridesApplyOnlyWhenMetered() = runTest {
        val lib = testGraph()
        lib.prefs.set(imageQualityPref(ImageKind.BANNER), ImageQuality.ORIGINAL)
        lib.prefs.set(MeteredQualityPref, Quality.Max(360))
        lib.prefs.set(MeteredAudioQualityPref, AudioQuality.LOW)
        lib.prefs.set(meteredImagePref(ImageKind.THUMBNAIL), ImageQuality.LOW)
        assertEquals(Quality.Max(1080), lib.prefs.playbackQuality(lib.device.metered.value))
        assertEquals(AudioQuality.HIGH, lib.prefs.playbackAudioQuality(lib.device.metered.value))
        assertEquals(ImageQuality.MEDIUM, lib.prefs.currentImagePrefs(lib.device.metered.value)[ImageKind.THUMBNAIL])
        lib.device.metered.value = true
        assertEquals(Quality.Max(360), lib.prefs.playbackQuality(lib.device.metered.value))
        assertEquals(AudioQuality.LOW, lib.prefs.playbackAudioQuality(lib.device.metered.value))
        assertEquals(ImageQuality.LOW, lib.prefs.currentImagePrefs(lib.device.metered.value)[ImageKind.THUMBNAIL])
        assertEquals(ImageQuality.ORIGINAL, lib.prefs.currentImagePrefs(lib.device.metered.value)[ImageKind.BANNER])
        lib.prefs.set(MeteredQualityPref, null)
        assertEquals(Quality.Max(1080), lib.prefs.playbackQuality(lib.device.metered.value))
    }

    @Test fun imagesBlockedOnlyWhenMeteredAndSwitchedOff() = runTest {
        val lib = testGraph()
        lib.prefs.set(MeteredImagesOffPref, true)
        assertFalse(lib.networkPolicy.networkImagesBlocked().first())
        lib.device.metered.value = true
        assertTrue(lib.networkPolicy.networkImagesBlocked().first())
        lib.prefs.set(MeteredImagesOffPref, false)
        assertFalse(lib.networkPolicy.networkImagesBlocked().first())
    }
}
