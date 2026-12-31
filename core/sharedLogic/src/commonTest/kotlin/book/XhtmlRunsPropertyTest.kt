package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.props
import io.kotest.property.Arb
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/** The runs of random inline content, and so every text offset, against a plain string-by-string model of them. */
class XhtmlRunsPropertyTest {
    @Test fun runsMatchTheModel() = runTest {
        checkAll(props(2_000), Arb.long()) { seed ->
            val random = Random(seed)
            val segments = List(random.nextInt(1, 4)) { nodes(random, depth = 0, inLink = false) }
            val expected = ArrayList<Block>()
            val model = Model()
            segments.forEachIndexed { i, segment ->
                if (i > 0) expected += Block.Rule
                segment.forEach { model.read(it, emptySet(), null) }
                model.take().takeIf { it.isNotEmpty() }?.let { expected += Block.Paragraph(it) }
            }
            val html = segments.joinToString("<hr/>") { segment -> segment.joinToString("") { it.html } }
            assertEquals(expected, htmlBlocks("<body>$html</body>").blocks, html)
        }
    }

    private sealed interface Node {
        val html: String
    }

    private class Text(override val html: String) : Node

    private data object Break : Node {
        override val html = "<br/>"
    }

    private class Wrap(
        val tag: String,
        val attributes: String,
        val mark: TextMark?,
        val link: Link?,
        val children: List<Node>,
    ) : Node {
        override val html: String get() = "<$tag$attributes>" + children.joinToString("") { it.html } + "</$tag>"
    }

    private data class Link(val target: String, val note: Boolean)

    private fun nodes(random: Random, depth: Int, inLink: Boolean): List<Node> = List(random.nextInt(0, 6)) {
        when (random.nextInt(if (depth < 4) 9 else 6)) {
            0, 1 -> Break
            2, 3, 4, 5 -> Text(CharArray(random.nextInt(1, 6)) { ALPHABET[random.nextInt(ALPHABET.length)] }.concatToString())
            6 -> Wrap("i", "", TextMark.ITALIC, null, nodes(random, depth + 1, inLink))
            7 -> Wrap("b", "", TextMark.BOLD, null, nodes(random, depth + 1, inLink))
            else -> link(random, depth + 1, inLink)
        }
    }

    private fun link(random: Random, depth: Int, inLink: Boolean): Node {
        if (inLink) return Wrap("span", "", null, null, nodes(random, depth, true))
        val note = random.nextBoolean()
        val target = "#t${random.nextInt(2)}"
        val attributes = " href=\"$target\"" + if (note) " epub:type=\"noteref\"" else ""
        return Wrap("a", attributes, null, Link(target, note), nodes(random, depth, true))
    }

    private class Model {
        private val runs = ArrayList<Run>()
        private var space = true

        fun read(node: Node, marks: Set<TextMark>, link: Link?) {
            when (node) {
                is Text -> text(node.html, marks, link)

                Break -> {
                    trimEnd()
                    add("\n", marks, link)
                    space = true
                }

                is Wrap -> node.children.forEach { read(it, marks + listOfNotNull(node.mark), node.link ?: link) }
            }
        }

        fun take(): List<Run> {
            trimEnd()
            while (runs.isNotEmpty() && runs.first().text.all { it in SPACES }) runs.removeAt(0)
            if (runs.isNotEmpty()) runs[0] = runs[0].copy(text = runs[0].text.trimStart { it in SPACES })
            val out = runs.toList()
            runs.clear()
            space = true
            return out
        }

        private fun text(raw: String, marks: Set<TextMark>, link: Link?) {
            var out = ""
            for (c in raw) {
                if (c !in SPACES) {
                    out += c
                } else if (!space) {
                    out += ' '
                }
                space = c in SPACES
            }
            add(out, marks, link)
        }

        private fun trimEnd() {
            while (runs.isNotEmpty()) {
                val trimmed = runs.last().text.dropLastWhile { it in SPACES }
                if (trimmed.isNotEmpty()) {
                    runs[runs.lastIndex] = runs.last().copy(text = trimmed)
                    return
                }
                runs.removeAt(runs.lastIndex)
            }
        }

        private fun add(text: String, marks: Set<TextMark>, link: Link?) {
            if (text.isEmpty()) return
            val next = Run(text, marks, link?.target, link?.note == true)
            val last = runs.lastOrNull()
            if (last != null && last.copy(text = text) == next) {
                runs[runs.lastIndex] = last.copy(text = last.text + text)
            } else {
                runs += next
            }
        }
    }

    private companion object {
        const val SPACES = " \n\t"
        const val ALPHABET = "ab\u00a0 \n\t"
    }
}
