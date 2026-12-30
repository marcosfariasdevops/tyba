package io.gitlab.marcosfariasdev.tyba.baselineprofile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Frame timing of switching through every tab twice without and with the baseline profile (#433, #434). */
@RunWith(AndroidJUnit4::class)
class TabSwitchBenchmark {
    @get:Rule
    val rule = MacrobenchmarkRule()

    /** Tab switches with no precompiled code. */
    @Test
    fun switchWithoutProfile() = switch(CompilationMode.None())

    /** Tab switches with the baseline profile compiled. */
    @Test
    fun switchWithProfile() = switch(CompilationMode.Partial(BaselineProfileMode.Require))

    private fun switch(mode: CompilationMode) = rule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = mode,
        startupMode = StartupMode.COLD,
        iterations = 5,
        setupBlock = {
            pressHome()
            startActivityAndWait()
            skipIntroduction()
            device.wait(Until.hasObject(By.desc("Feed")), 10_000)
        },
    ) {
        repeat(2) {
            for (tab in listOf("Library", "Browse", "Settings", "Feed")) openTab(tab)
        }
    }
}
