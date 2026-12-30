package io.gitlab.marcosfariasdev.tyba.sharedui.screenshots

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The rules of [layoutProblems] find what they are there for, so a change that silences one fails here instead of passing every screen. */
@OptIn(ExperimentalTestApi::class)
class LayoutCheckTest {
    private val label = runBlocking { getString(CoreRes.string.common_cancel) }

    private fun problems(rules: LayoutRules = LayoutRules.ALL, content: @Composable () -> Unit): List<String> {
        var found = emptyList<String>()
        runComposeUiTest {
            // why: as the App draws it, in a theme that names the text styles
            setContent { MaterialTheme { content() } }
            found = layoutProblems(rules)
        }
        return found
    }

    private fun assertFinds(problem: String, content: @Composable () -> Unit) {
        val found = problems(content = content)
        assertTrue(found.any { it.startsWith(problem) }, "no \"$problem\" in $found")
    }

    @Test fun findsTextWiderThanItsBox() = assertFinds("text wider than its box") {
        Text("W", Modifier.width(4.dp))
    }

    @Test fun findsTextTallerThanItsBox() = assertFinds("text taller than its box") {
        Text("a line far longer than its box", Modifier.width(60.dp).height(12.dp))
    }

    @Test fun findsTextCutByAParent() = assertFinds("text cut at the side") {
        Box(Modifier.width(30.dp).clipToBounds()) { Text("a line far longer than its box", Modifier.requiredWidth(300.dp)) }
    }

    @Test fun findsAWordOfALabelSplit() = assertFinds("word split over two lines") { Text(label, Modifier.width(20.dp)) }

    @Test fun findsALabelShortened() = assertFinds("label shortened") {
        Text(label, Modifier.width(20.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

    @Test fun allowsALabelShortenedAtALargerFont() {
        val found = problems(LayoutRules.LARGE_FONT) { Text(label, Modifier.width(20.dp), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        assertTrue(found.none { it.startsWith("label shortened") }, "$found")
    }

    @Test fun findsTextsOverEachOther() = assertFinds("texts over each other") {
        Box {
            Text("the first text")
            Text("the second text")
        }
    }

    @Test fun findsAButtonLabelOffCenter() = assertFinds("label off center") {
        Box(Modifier.size(200.dp, 40.dp).clickable(role = Role.Button) {}) { Text("Go", Modifier.align(Alignment.TopCenter)) }
    }

    @Test fun findsNothingInACenteredButton() = assertEquals(
        emptyList(),
        problems { Box(Modifier.size(200.dp, 40.dp).clickable(role = Role.Button) {}) { Text("Go", Modifier.align(Alignment.Center)) } },
    )
}
