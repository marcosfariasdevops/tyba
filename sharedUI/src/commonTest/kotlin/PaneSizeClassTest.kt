package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastLarge
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneAdaptiveInfo
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PaneSizeClassTest {
    @Test fun aPaneIsClassedWithMaterialsWidthBreakpoints() {
        assertFalse(paneSizeClass(599.dp).atLeastMedium)
        assertTrue(paneSizeClass(600.dp).atLeastMedium)
        assertFalse(paneSizeClass(839.dp).atLeastExpanded)
        assertTrue(paneSizeClass(840.dp).atLeastExpanded)
        assertFalse(paneSizeClass(1199.dp).atLeastLarge)
        assertTrue(paneSizeClass(1200.dp).atLeastLarge)
    }

    @Test fun aWiderClassIncludesTheNarrowerOnes() {
        val large = paneSizeClass(1300.dp)
        assertTrue(large.atLeastMedium && large.atLeastExpanded && large.atLeastLarge)
    }

    @Test fun theAdaptiveInfoOfAPaneCarriesItsClass() {
        assertEquals(paneSizeClass(900.dp), paneAdaptiveInfo(900.dp).windowSizeClass)
    }
}
