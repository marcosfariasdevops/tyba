package io.gitlab.marcosfariasdev.tyba.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until

/** The package of the app under test. */
const val TARGET_PACKAGE = "io.gitlab.marcosfariasdev.tyba"

private const val WAIT_MS = 10_000L

/**
 * Cold start, then every tab through the navigation bar twice (the second round is the return to a kept tab, #433), a fling down and up
 * Library's list and the Feed, and the first item the Feed shows. Every step tolerates an empty library (a fresh install has no subscriptions).
 */
fun MacrobenchmarkScope.coldStartAndBrowse() {
    pressHome()
    startActivityAndWait()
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

/** Clicks the navigation item [tab] and waits for the screen to settle. */
fun MacrobenchmarkScope.openTab(tab: String) {
    (device.findObject(By.desc(tab)) ?: device.findObject(By.text(tab)))?.click()
    device.waitForIdle()
}

/** Flings the shown screen's scrollable list down and up when it has one (the Feed's, or Library's section). */
fun MacrobenchmarkScope.scrollFeed() {
    val list = device.findObject(By.scrollable(true)) ?: return
    list.setGestureMargin(device.displayWidth / 5)
    list.fling(Direction.DOWN)
    device.waitForIdle()
    list.fling(Direction.UP)
    device.waitForIdle()
}

/** Opens the first clickable item inside the Feed's list and goes back, when there is one. */
fun MacrobenchmarkScope.openFirstItem() {
    val item = device.findObject(By.scrollable(true))?.children?.firstOrNull { it.isClickable } ?: return
    item.click()
    device.waitForIdle()
    device.pressBack()
    device.waitForIdle()
}
