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

/** Frame timing of a fling down and up Library's History grid without and with the baseline profile (#486). */
@RunWith(AndroidJUnit4::class)
class LibraryScrollBenchmark {
    @get:Rule
    val rule = MacrobenchmarkRule()

    /** History scroll with no precompiled code. */
    @Test
    fun scrollWithoutProfile() = scroll(CompilationMode.None())

    /** History scroll with the baseline profile compiled. */
    @Test
    fun scrollWithProfile() = scroll(CompilationMode.Partial(BaselineProfileMode.Require))

    private fun scroll(mode: CompilationMode) = rule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = mode,
        startupMode = StartupMode.COLD,
        iterations = 5,
        setupBlock = {
            pressHome()
            startActivityAndWait()
            skipIntroduction()
            device.wait(Until.hasObject(By.desc("Library")), 10_000)
            openTab("Library")
            openTab("History")
        },
    ) {
        scrollFeed()
    }
}
