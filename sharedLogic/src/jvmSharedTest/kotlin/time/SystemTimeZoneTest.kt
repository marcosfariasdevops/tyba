package io.gitlab.marcosfariasdev.tyba.sharedlogic.time

import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.screenshotName
import java.util.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

class SystemTimeZoneTest {
    // why: a system can be set to one of Java's three-letter zone ids, which java.time.ZoneId reads only through its aliases
    @Test fun aSystemZoneWithAShortIdIsRead() {
        val saved = TimeZone.getDefault()
        try {
            val names = listOf("EST", "MST", "HST").map {
                TimeZone.setDefault(TimeZone.getTimeZone(it))
                screenshotName(0)
            }
            assertEquals(listOf("tyba-19691231-190000.png", "tyba-19691231-170000.png", "tyba-19691231-140000.png"), names)
        } finally {
            TimeZone.setDefault(saved)
        }
    }
}
