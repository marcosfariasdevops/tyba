package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class XhtmlBlocksTest {
    private fun blocks(body: String, resolve: (String) -> String? = { it }) = htmlBlocks("<html><body>$body</body></html>", resolve)

    private fun para(text: String, indent: Int = 0, centered: Boolean = false) = Block.Paragraph(listOf(Run(text)), indent, centered)

    @Test fun headingsKeepTheirLevel() {
        val b = blocks("<h1>One</h1><h3>Three</h3>").blocks
        assertEquals(listOf(Block.Heading(1, listOf(Run("One"))), Block.Heading(3, listOf(Run("Three")))), b)
    }

    @Test fun nestedEmphasisMergesIntoRuns() {
        val b = blocks("<p>a <em>b <strong>c</strong></em><em> d</em> e</p>").blocks.single() as Block.Paragraph
        assertEquals(
            listOf(
                Run("a "),
                Run("b ", setOf(TextMark.ITALIC)),
                Run("c", setOf(TextMark.ITALIC, TextMark.BOLD)),
                Run(" d", setOf(TextMark.ITALIC)),
                Run(" e"),
            ),
            b.runs,
        )
    }

    @Test fun everyInlineTagAddsItsMark() {
        val marks = mapOf(
            "u" to TextMark.UNDERLINE,
            "s" to TextMark.STRIKE,
            "code" to TextMark.CODE,
            "sup" to TextMark.SUPERSCRIPT,
            "sub" to TextMark.SUBSCRIPT,
            "small" to TextMark.SMALL,
        )
        for ((tag, mark) in marks) {
            val p = blocks("<p><$tag>x</$tag></p>").blocks.single() as Block.Paragraph
            assertEquals(listOf(Run("x", setOf(mark))), p.runs, tag)
        }
    }

    @Test fun brIsALineBreak() {
        assertEquals(listOf(para("a\nb")), blocks("<p>a<br/>b</p>").blocks)
    }

    @Test fun whitespaceCollapsesAndTrims() {
        assertEquals(listOf(para("a b c")), blocks("<p>  a \n\t b   <span> c </span> </p>").blocks)
    }

    @Test fun nestedListsKeepMarkersAndDepth() {
        val b = blocks("<ul><li>one<ol start=\"3\"><li>x</li><li>y</li></ol></li><li>two</li></ul>").blocks
        assertEquals(
            listOf(
                Block.ListItem(listOf(Run("one")), "•", 0),
                Block.ListItem(listOf(Run("x")), "3.", 1),
                Block.ListItem(listOf(Run("y")), "4.", 1),
                Block.ListItem(listOf(Run("two")), "•", 0),
            ),
            b,
        )
    }

    @Test fun orderedListStartsAtOne() {
        val b = blocks("<ol><li>a</li><li>b</li></ol>").blocks
        assertEquals(listOf("1.", "2."), b.map { (it as Block.ListItem).marker })
    }

    @Test fun blockquoteIndents() {
        assertEquals(listOf(para("q", 1), para("r", 2), para("s")), blocks("<blockquote><p>q</p><blockquote>r</blockquote></blockquote><p>s</p>").blocks)
    }

    @Test fun preKeepsWhitespace() {
        assertEquals(listOf(Block.Preformatted("a  b\n  c")), blocks("<pre>a  b\n  c</pre>").blocks)
    }

    @Test fun rulesBecomeRuleBlocks() {
        assertEquals(listOf(para("a"), Block.Rule, para("b")), blocks("<p>a</p><hr/><p>b</p>").blocks)
    }

    @Test fun imagesAreResolvedAndDroppedWhenResolveReturnsNull() {
        val html = "<img src=\"a.png\" alt=\"A\" width=\"10\" height=\"2em\"/>"
        assertEquals(listOf(Block.Image("/x/a.png", "A", 10, null)), blocks(html) { "/x/$it" }.blocks)
        assertTrue(blocks(html) { null }.blocks.isEmpty())
    }

    @Test fun anSvgCoverImageIsRead() {
        val html = "<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:xlink=\"http://www.w3.org/1999/xlink\"><image xlink:href=\"cover.jpg\" width=\"600\" height=\"800\"/></svg>"
        assertEquals(listOf(Block.Image("cover.jpg", null, 600, 800)), blocks(html).blocks)
    }

    @Test fun anImageBetweenTextSplitsTheParagraph() {
        assertEquals(listOf(para("a"), Block.Image("i.png"), para("b")), blocks("<p>a<img src=\"i.png\"/>b</p>").blocks)
    }

    @Test fun figcaptionIsACaption() {
        val b = blocks("<figure><img src=\"i.png\"/><figcaption>Cap</figcaption></figure>").blocks
        assertEquals(listOf(Block.Image("i.png"), Block.Paragraph(listOf(Run("Cap")), caption = true)), b)
    }

    @Test fun tablesFlattenOneParagraphPerRow() {
        val b = blocks("<table><tr><th>A</th><th>B</th></tr><tr><td>1</td><td></td><td>2</td></tr></table>").blocks
        assertEquals(listOf(para("A · B"), para("1 · 2")), b)
    }

    @Test fun definitionListsBoldTheTermAndIndentTheDefinition() {
        val b = blocks("<dl><dt>Term</dt><dd>Meaning</dd></dl>").blocks
        assertEquals(listOf(Block.Paragraph(listOf(Run("Term", setOf(TextMark.BOLD)))), para("Meaning", 1)), b)
    }

    @Test fun mathIsInlineOrBlock() {
        assertEquals(listOf(para("x=1 ok")), blocks("<p><math><mi>x</mi><mo>=</mo><mn>1</mn></math> ok</p>").blocks)
        assertEquals(listOf(para("y")), blocks("<math display=\"block\"><mi>y</mi></math>").blocks)
    }

    @Test fun scriptStyleAndHiddenContentIsDropped() {
        val b = blocks(
            "<script>var x</script><style>p{}</style><noscript>n</noscript><p hidden=\"\">h</p><p style=\"display: none\">d</p><p>keep</p>",
        ).blocks
        assertEquals(listOf(para("keep")), b)
    }

    @Test fun pageBreakMarkersAreDropped() {
        val b = blocks("<p>a<span epub:type=\"pagebreak\" id=\"p1\">12</span>b<span role=\"doc-pagebreak\">13</span></p>").blocks
        assertEquals(listOf(para("ab")), b)
    }

    @Test fun centeredFromTheCenterTagAndFromStyle() {
        val b = blocks("<center><p>a</p></center><p style=\"color:red; Text-Align : Center\">b</p><h2 style=\"text-align:center\">c</h2><p>d</p>").blocks
        assertEquals(
            listOf(para("a", centered = true), para("b", centered = true), Block.Heading(2, listOf(Run("c")), true), para("d")),
            b,
        )
    }

    @Test fun anchorsPointAtBlocksContainersAndTheEnd() {
        val r = blocks("<p id=\"a\">x</p><div id=\"c\"><p>y</p><p><a name=\"n\"></a>z</p></div><span id=\"end\"></span>")
        assertEquals(mapOf("a" to 0, "c" to 1, "n" to 2, "end" to 2), r.anchors)
    }

    @Test fun anchorsInsideTextBelongToTheirBlock() {
        val r = blocks("<p>x</p><p>y<span id=\"m\">z</span></p>")
        assertEquals(1, r.anchors["m"])
    }

    @Test fun linksAreResolvedAndDroppedWhenResolveReturnsNull() {
        val html = "<p>see <a href=\"b.xhtml#x\">here</a> and <a href=\"mailto:a@b\">mail</a></p>"
        val r = blocks(html) { if (it.startsWith("mailto")) null else "OEBPS/$it" }
        assertEquals(listOf(Run("see "), Run("here", link = "OEBPS/b.xhtml#x"), Run(" and mail")), (r.blocks.single() as Block.Paragraph).runs)
    }

    @Test fun malformedMarkupDoesNotThrow() {
        assertEquals(listOf(para("a"), para("b")), blocks("<p>a<p>b").blocks)
        assertEquals(listOf(para("t")), blocks("<p/><p>t</p>").blocks)
        htmlBlocks("<<<>>><p <b>>&&;")
        htmlBlocks("")
    }

    @Test fun textDirectlyInTheBodyBecomesAParagraph() {
        assertEquals(listOf(para("loose"), para("p")), blocks("loose<p>p</p>").blocks)
    }

    @Test fun anEmptyBodyGivesNoBlocks() {
        val r = blocks("  <div> <p> </p> </div> ")
        assertTrue(r.blocks.isEmpty())
        assertTrue(r.anchors.isEmpty())
    }

    @Test fun theTitleIsTheFirstHeadingThenTheTitleElement() {
        assertEquals("Chapter", htmlBlocks("<html><head><title>T</title></head><body><p>x</p><h2>Chapter</h2></body></html>").title)
        assertEquals("T", htmlBlocks("<html><head><title>T</title></head><body><p>x</p></body></html>").title)
        assertNull(blocks("<p>x</p>").title)
    }
}
