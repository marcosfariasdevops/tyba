package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import kotlin.test.Test
import kotlin.test.assertEquals

class KeepAwakeTest {
    @Test fun videoKeepsTheScreenOn() = assertEquals(Awake.SCREEN, awakeFor(on = true, playing = true, audioOnly = false))

    @Test fun audioOnlyStopsSuspendOnly() = assertEquals(Awake.SYSTEM, awakeFor(on = true, playing = true, audioOnly = true))

    @Test fun pausedNeedsNothing() = assertEquals(Awake.NONE, awakeFor(on = true, playing = false, audioOnly = false))

    @Test fun offNeedsNothing() = assertEquals(Awake.NONE, awakeFor(on = false, playing = true, audioOnly = false))

    @Test fun anOpenChapterKeepsTheScreenOnWithNothingPlaying() = assertEquals(Awake.SCREEN, awakeFor(on = true, playing = false, audioOnly = true, reading = true))

    @Test fun anOpenChapterStaysOffWhenTheSettingIs() = assertEquals(Awake.NONE, awakeFor(on = false, playing = false, audioOnly = true, reading = true))
}
