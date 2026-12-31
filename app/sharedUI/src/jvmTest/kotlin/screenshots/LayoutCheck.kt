package io.gitlab.marcosfariasdev.tyba.sharedui.screenshots

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.text.TextLayoutResult
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs

/** How much a check asks of a screen. */
internal enum class LayoutRules {
    /** Everything: at the default font size, a label of the app is also never shortened. */
    ALL,

    /** At a larger font: a long label may end in an ellipsis, but nothing is cut off, split inside a word or drawn over other text. */
    LARGE_FONT,
}

/**
 * The text and alignment problems of what is on screen, read from the semantics tree, one line each:
 * text cut off by its box or a parent, a word of a label split over two lines, a label shortened, two texts over each other and
 * a text button whose label is off center vertically.
 */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.layoutProblems(rules: LayoutRules): List<String> {
    val roots = onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes()
    return runOnIdle { roots.flatMap { problemsIn(it, rules) } }.distinct()
}

private class Shown(val node: SemanticsNode, val layout: TextLayoutResult) {
    val text = layout.layoutInput.text.text
    val label = text in appLabels().words || appLabels().counted.any { it.matches(text) }

    /** A short button's one line is its action, whatever data it names. */
    val buttonLabel = generateSequence(node) { it.parent }.any { it.config.getOrNull(SemanticsProperties.Role) == Role.Button && it.size.height <= BUTTON_MAX_HEIGHT }

    /** Where the letters are, which is less than the node where a touch target or a wide box surrounds them. */
    val ink: Rect
        get() {
            val lines = 0 until layout.lineCount
            val left = node.positionInRoot.x + lines.minOf { layout.getLineLeft(it) }
            val right = node.positionInRoot.x + lines.maxOf { layout.getLineRight(it) }
            val height = layout.getLineBottom(layout.lineCount - 1)
            val top = node.positionInRoot.y + ((node.size.height - height) / 2).coerceAtLeast(0f)
            return Rect(left, top, right, top + height).intersect(node.boundsInRoot)
        }
}

private fun problemsIn(root: SemanticsNode, rules: LayoutRules): List<String> {
    val all = listOf(root) + root.descendants()
    val texts = all.mapNotNull { node ->
        val results = mutableListOf<TextLayoutResult>()
        val _ = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        results.firstOrNull()?.takeIf { it.layoutInput.text.isNotBlank() && it.lineCount > 0 && node.placed() }?.let { Shown(node, it) }
    }
    return texts.flatMap { cutOff(it, rules) } + overlaps(texts.filter { it.node.boundsInRoot.width > 1 && it.node.boundsInRoot.height > 1 }) + all.mapNotNull(::offCenter)
}

private fun cutOff(shown: Shown, rules: LayoutRules): List<String> {
    val node = shown.node
    val layout = shown.layout
    val found = mutableListOf<String>()
    fun report(what: String) = found.add("$what: \"${shown.text.replace('\n', ' ').take(90)}\" at ${node.boundsInRoot.describe()}")
    // why: not hasVisualOverflow, which the semantics' own layout pass also reports for text that fits
    val widest = (0 until layout.lineCount).maxOf { layout.getLineRight(it) - layout.getLineLeft(it) }
    if (widest > node.size.width + SLACK) report("text wider than its box")
    if (layout.getLineBottom(layout.lineCount - 1) > node.size.height + SLACK) report("text taller than its box")
    val bounds = node.boundsInRoot
    if (bounds.width > 1 && bounds.height > 1) {
        // why: what a scroll holds is meant to be partly out of sight
        if (node.size.width - bounds.width > SLACK && !node.scrolls(SemanticsProperties.HorizontalScrollAxisRange)) report("text cut at the side")
        if (node.size.height - bounds.height > SLACK && !node.scrolls(SemanticsProperties.VerticalScrollAxisRange)) report("text cut at the top or bottom")
    }
    if (shown.label) {
        val split = (0 until layout.lineCount - 1).any { line ->
            val end = layout.getLineEnd(line)
            end in 1 until shown.text.length && shown.text[end - 1].splits() && shown.text[end].splits()
        }
        if (split) report("word split over two lines")
    }
    if (rules == LayoutRules.ALL && (shown.label || shown.buttonLabel) && layout.multiParagraph.didExceedMaxLines) report("label shortened")
    return found
}

private fun overlaps(texts: List<Shown>): List<String> = texts.flatMapIndexed { i, a ->
    texts.drop(i + 1).mapNotNull { b ->
        val both = a.ink.intersect(b.ink)
        if (both.width <= OVERLAP_SLACK || both.height <= OVERLAP_SLACK || a.node.isAncestorOf(b.node) || b.node.isAncestorOf(a.node)) {
            null
        } else {
            "texts over each other: \"${a.text.take(40)}\" and \"${b.text.take(40)}\" at ${both.describe()}"
        }
    }
}

/** A button with room on both sides of its one text is a text button, whose label sits in the middle of it. */
private fun offCenter(button: SemanticsNode): String? {
    val role = button.config.getOrNull(SemanticsProperties.Role)
    if (role != Role.Button && role != Role.Checkbox && role != Role.DropdownList) return null
    if (button.size.height !in 1..BUTTON_MAX_HEIGHT || !button.placed()) return null
    val label = button.descendants().singleOrNull { it.config.getOrNull(SemanticsActions.GetTextLayoutResult) != null } ?: return null
    val around = button.boundsInRoot
    val inside = label.boundsInRoot
    val left = inside.left - around.left
    val right = around.right - inside.right
    if (inside.height <= 1 || button.size.height - around.height > SLACK || left < SIDE_ROOM || right < SIDE_ROOM || abs(left - right) > 2 * SLACK) return null
    val off = inside.center.y - around.center.y
    val text = label.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty()
    return if (abs(off) > CENTER_SLACK) "label off center by ${"%.1f".format(Locale.ROOT, off)} px: \"$text\" at ${around.describe()}" else null
}

private const val SLACK = 1.5f

// why: line boxes carry room above and below the letters, which two lines set close may share
private const val OVERLAP_SLACK = 6f
private const val CENTER_SLACK = 2.5f
private const val SIDE_ROOM = 12f
private const val BUTTON_MAX_HEIGHT = 48

private class Labels(val words: Set<String>, val counted: List<Regex>)

private val labels = mutableMapOf<String, Labels>()

private val COUNT = Regex("%\\d\\\$d")

/**
 * The app's own words in the language on screen: its strings and plurals that take no argument, and those that only count something
 * ("Season %1$d"). A text equal to one is a label; anything else may name content, which may be long.
 */
private fun appLabels(): Labels = labels.getOrPut(Locale.getDefault().language) {
    val folder = when (val language = Locale.getDefault().language) {
        "pt", "zh" -> "values-$language"
        else -> "values"
    }
    val modules = listOf(File(".."), File("../feature")).flatMap { it.listFiles().orEmpty().asList() }
    val files = modules.flatMap { File(it, "src/commonMain/composeResources/$folder").listFiles().orEmpty().filter { f -> f.extension == "xml" } }
    check(files.isNotEmpty()) { "no strings under ${File("..").absolutePath}" }
    val all = files.flatMap { file ->
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        listOf("string", "item").flatMap { tag ->
            val found = document.getElementsByTagName(tag)
            (0 until found.length).map { found.item(it).textContent.replace("\\'", "'").replace("\\\"", "\"").replace("\\n", "\n") }
        }
    }
    val (counting, words) = all.filter { "%" !in it.replace(COUNT, "") }.partition { COUNT.containsMatchIn(it) }
    Labels(words.toHashSet(), counting.map { pattern -> Regex(pattern.split(COUNT).joinToString("\\d+") { Regex.escape(it) }) })
}

private fun Char.splits() = isLetter() && Character.UnicodeScript.of(code) != Character.UnicodeScript.HAN

private fun Rect.describe() = "[${left.toInt()},${top.toInt()} ${right.toInt()},${bottom.toInt()}]"

private fun SemanticsNode.descendants(): List<SemanticsNode> = children.flatMap { listOf(it) + it.descendants() }

private fun SemanticsNode.placed() = generateSequence(layoutInfo) { it.parentInfo }.all { it.isPlaced }

private fun SemanticsNode.isAncestorOf(other: SemanticsNode) = generateSequence(other.parent) { it.parent }.any { it.id == id }

private fun <T> SemanticsNode.scrolls(key: SemanticsPropertyKey<T>) = generateSequence(parent) { it.parent }.any { it.config.getOrNull(key) != null }
