package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import java.time.ZoneOffset
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class ScreenshotNameTest {
    private val at = 1_795_011_753_000L // 2026-11-18T14:22:33Z

    @Test fun exactName() = assertEquals("tyba-20261118-142233.png", screenshotName(at, ZoneOffset.UTC))

    @Test fun freeNameAppendsCounter() {
        val taken = mutableSetOf("tyba-20261118-142233.png", "tyba-20261118-142233-1.png")
        assertEquals("tyba-20261118-142233-2.png", freeScreenshotName(at, ZoneOffset.UTC) { it in taken })
        assertEquals("tyba-20261118-142233.png", freeScreenshotName(at, ZoneOffset.UTC) { false })
    }

    @Test fun sameDigitsUnderArabicLocale() {
        val old = Locale.getDefault()
        try {
            Locale.setDefault(Locale.of("ar"))
            assertEquals("tyba-20261118-142233.png", screenshotName(at, ZoneOffset.UTC))
        } finally {
            Locale.setDefault(old)
        }
    }
}
