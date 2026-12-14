package io.gitlab.marcosfariasdev.tyba.sharedlogic.reader

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderOrientation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderOrientationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.VolumeKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.VolumeKeysPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.WorkReaderPrefs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.volumeKeyTurn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReaderInputTest {
    @Test fun volumeDownTurnsForwardAndVolumeUpBack() {
        assertEquals(1, volumeKeyTurn(VolumeKeys.ON, up = false, mediaPlaying = false))
        assertEquals(-1, volumeKeyTurn(VolumeKeys.ON, up = true, mediaPlaying = false))
    }

    @Test fun invertedSwapsTheKeys() {
        assertEquals(-1, volumeKeyTurn(VolumeKeys.INVERTED, up = false, mediaPlaying = false))
        assertEquals(1, volumeKeyTurn(VolumeKeys.INVERTED, up = true, mediaPlaying = false))
    }

    @Test fun offLeavesTheKeysToTheSystem() {
        assertNull(volumeKeyTurn(VolumeKeys.OFF, up = true, mediaPlaying = false))
        assertNull(volumeKeyTurn(VolumeKeys.OFF, up = false, mediaPlaying = false))
    }

    @Test fun playingMediaKeepsTheKeysForTheVolume() {
        for (keys in VolumeKeys.entries) {
            assertNull(volumeKeyTurn(keys, up = true, mediaPlaying = true))
            assertNull(volumeKeyTurn(keys, up = false, mediaPlaying = true))
        }
    }

    @Test fun theDefaultsFollowTheSystemAndLeaveTheKeysOff() {
        assertEquals(ReaderOrientation.SYSTEM, ReaderOrientationPref.default)
        assertEquals(VolumeKeys.OFF, VolumeKeysPref.default)
    }

    @Test fun bothAreSavedPerWork() {
        assertEquals(true, ReaderOrientationPref in WorkReaderPrefs)
        assertEquals(true, VolumeKeysPref in WorkReaderPrefs)
    }
}
