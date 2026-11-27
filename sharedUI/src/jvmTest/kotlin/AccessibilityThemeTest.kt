package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.animation.core.SnapSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AccessibilityThemeTest {
    @Test fun reducedMotionUsesSnap() = runComposeUiTest {
        var spec: Any? = null
        setContent { TestHost(testLibrary(), Accessibility(reduceMotion = true)) { spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>() } }
        waitForIdle()
        assertTrue(spec is SnapSpec<*>)
    }

    @Test fun normalMotionIsNotSnap() = runComposeUiTest {
        var spec: Any? = null
        setContent { TestHost(testLibrary()) { spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>() } }
        waitForIdle()
        assertFalse(spec is SnapSpec<*>)
    }

    @Test fun accessibilityIsProvided() = runComposeUiTest {
        val given = Accessibility(highContrast = true, reduceMotion = true)
        var seen: Accessibility? = null
        setContent { TestHost(testLibrary(), given) { seen = LocalAccessibility.current } }
        waitForIdle()
        assertEquals(given, seen)
    }

    private fun outlineRenders(a: Accessibility) = runComposeUiTest {
        setContent { TestHost(testLibrary(), a) { Box(Modifier.size(10.dp).contrastOutline(RectangleShape).testTag("b")) } }
        onNodeWithTag("b").assertExists()
    }

    @Test fun contrastOutlineRenders() = outlineRenders(Accessibility())

    @Test fun contrastOutlineRendersInHighContrast() = outlineRenders(Accessibility(highContrast = true))

    @Test fun parsesGnome() {
        assertEquals(true, parseGnomeAnimations("false\n"))
        assertEquals(false, parseGnomeAnimations("true"))
        assertNull(parseGnomeAnimations(""))
    }
}
