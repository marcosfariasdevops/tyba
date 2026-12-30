package io.gitlab.marcosfariasdev.tyba.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.Until

/** The package of the app under test. */
const val TARGET_PACKAGE = "io.gitlab.marcosfariasdev.tyba"

private const val WAIT_MS = 10_000L
private const val INTRODUCTION_WAIT_MS = 3_000L
private const val STALE_ATTEMPTS = 3

/**
 * Cold start, then every tab through the navigation bar twice (the second round is the return to a kept tab, #433), a fling down and up
 * Library's list and the Feed, and the first item the Feed shows. Every step tolerates an empty library (a fresh install has no subscriptions).
 */
fun MacrobenchmarkScope.coldStartAndBrowse() {
    pressHome()
    startActivityAndWait()
    skipIntroduction()
    device.wait(Until.hasObject(By.desc("Library")), WAIT_MS)
    repeat(2) {
        for (tab in listOf("Library", "Browse", "Settings", "Feed")) openTab(tab)
    }
    openTab("Library")
    scrollFeed()
    openTab("Feed")
    scrollFeed()
    openFirstItem()
}

/** Skips the introduction a fresh install opens with; nothing after the first time. */
fun MacrobenchmarkScope.skipIntroduction() = retryingStale {
    device.wait(Until.hasObject(By.text("Skip")), INTRODUCTION_WAIT_MS)
    device.findObject(By.text("Skip"))?.click()
    device.waitForIdle()
}

/** Clicks the navigation item [tab] and waits for the screen to settle. */
fun MacrobenchmarkScope.openTab(tab: String) = retryingStale {
    val item = device.wait(Until.findObject(By.desc(tab)), WAIT_MS) ?: device.findObject(By.text(tab)) ?: return@retryingStale
    item.click()
    device.waitForIdle()
}

/** Flings the shown screen's scrollable list down and up when it has one (the Feed's, or Library's section). */
fun MacrobenchmarkScope.scrollFeed() = retryingStale {
    val list = device.findObject(By.scrollable(true)) ?: return@retryingStale
    list.setGestureMargin(device.displayWidth / 5)
    list.fling(Direction.DOWN)
    device.waitForIdle()
    list.fling(Direction.UP)
    device.waitForIdle()
}

/** Opens the first clickable item inside the Feed's list and goes back, when there is one. */
fun MacrobenchmarkScope.openFirstItem() = retryingStale {
    val item = device.findObject(By.scrollable(true))?.children?.firstOrNull { it.isClickable } ?: return@retryingStale
    item.click()
    device.waitForIdle()
    device.pressBack()
    device.waitForIdle()
}

/**
 * Runs [action], again from the start when a found node went stale: the screen recomposes while it loads, so a node can disappear
 * between its lookup and the gesture. The last attempt lets the exception through, so a journey that never lands fails the run.
 */
private fun MacrobenchmarkScope.retryingStale(action: () -> Unit) {
    repeat(STALE_ATTEMPTS - 1) {
        try {
            return action()
        } catch (_: StaleObjectException) {
            device.waitForIdle()
        }
    }
    action()
}
