package io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class SubtitleConvertTest {
    private val srt = "1\r\n00:00:01,000 --> 00:00:02,500 X1:1\r\n{\\an8}Hi <i>you</i> & me\r\n\r\n2\r\n00:00:03.000 --> 00:00:04,000\r\nBye\r\n"
    private val ass = """
        [Script Info]
        Title: x

        [Events]
        Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
        Dialogue: 0,0:00:01.00,0:00:02.50,Default,,0,0,0,,{\i1}Hello, world\Nline two
        Comment: 0,0:00:05.00,0:00:06.00,Default,,0,0,0,,ignored
    """.trimIndent()
    private val ttml = """<?xml version="1.0"?><tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttp="http://www.w3.org/ns/ttml#parameter" ttp:frameRate="25" ttp:tickRate="1000"><body><div>
        <p begin="00:00:01.000" end="00:00:02.500">One<br/><span>Two</span></p>
        <p begin="1s" dur="2s">Off</p>
        <p begin="00:00:10:12" end="10050t">Frames</p></div></body></tt>"""
    private val bcc = """{"body":[{"from":1.2,"to":3.4,"content":"A\nB"},{"from":0.5,"to":0.5,"content":"<x>"}]}"""

    @Test fun prefixedTtmlConverts() = assertEquals(
        "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nOne\nTwo\n\n",
        toWebVtt(
            """<tt:tt xmlns:tt="http://www.w3.org/ns/ttml"><tt:body><tt:div><tt:p begin="1s" end="2s">One<tt:br/><tt:span>Two</tt:span></tt:p></tt:div></tt:body></tt:tt>""",
            SubtitleFormat.TTML,
        ),
    )

    @Test fun srtConverts() = assertEquals(
        "WEBVTT\n\n00:00:01.000 --> 00:00:02.500\nHi <i>you</i> &amp; me\n\n00:00:03.000 --> 00:00:04.000\nBye\n\n",
        toWebVtt(srt, SubtitleFormat.SRT),
    )

    @Test fun assConvertsAndKeepsCommas() = assertEquals(
        "WEBVTT\n\n00:00:01.000 --> 00:00:02.500\nHello, world\nline two\n\n",
        toWebVtt(ass, SubtitleFormat.ASS),
    )

    @Test fun ttmlConvertsWithFramesAndTicks() = assertEquals(
        "WEBVTT\n\n00:00:01.000 --> 00:00:02.500\nOne\nTwo\n\n00:00:01.000 --> 00:00:03.000\nOff\n\n" +
            "00:00:10.480 --> 00:00:10.481\nFrames\n\n",
        toWebVtt(ttml, SubtitleFormat.TTML),
    )

    @Test fun bccConvertsAndFixesEnd() = assertEquals(
        "WEBVTT\n\n00:00:00.500 --> 00:00:00.501\n&lt;x&gt;\n\n00:00:01.200 --> 00:00:03.400\nA\nB\n\n",
        toWebVtt(bcc, SubtitleFormat.BCC),
    )

    @Test fun emptyBccFails() {
        assertFailsWith<SubtitleConversionFailed> { toWebVtt("""{"body":[]}""", SubtitleFormat.BCC) }
    }

    @Test fun sniffs() {
        assertEquals(SubtitleFormat.VTT, sniffSubtitle("WEBVTT\n\n"))
        assertEquals(SubtitleFormat.SRT, sniffSubtitle(srt))
        assertEquals(SubtitleFormat.ASS, sniffSubtitle(ass))
        assertEquals(SubtitleFormat.TTML, sniffSubtitle(ttml))
        assertEquals(SubtitleFormat.BCC, sniffSubtitle(bcc))
        assertEquals(SubtitleFormat.SRT, sniffSubtitle("\uFEFF\n\n" + srt))
        assertNull(sniffSubtitle("just some words"))
        assertNull(sniffSubtitle("""{"body":[{"x":1}]}"""))
    }

    @Test fun urlFormats() {
        assertEquals(SubtitleFormat.SRT, subtitleFormatFromUrl("https://h/a.srt?x=1"))
        assertEquals(SubtitleFormat.VTT, subtitleFormatFromUrl("https://h/timedtext?fmt=vtt"))
        assertNull(subtitleFormatFromUrl("https://h/a.json"))
        assertEquals(SubtitleFormat.BCC, resolveSubtitleFormat("bcc", "https://h/a.json", null))
        assertEquals(SubtitleFormat.BCC, resolveSubtitleFormat(null, "https://h/a.json", bcc))
    }

    @Test fun forEngineDecides() {
        val same = forEngine(ass, null, "https://h/a.ass", STORED_AS_IS)
        assertEquals(EngineSubtitle(ass, SubtitleFormat.ASS), same)
        val conv = forEngine(ass, null, "https://h/a.ass", setOf(SubtitleFormat.VTT))
        assertEquals(SubtitleFormat.VTT, conv.format)
        assertEquals(toWebVtt(ass, SubtitleFormat.ASS), conv.text)
        assertFailsWith<SubtitleConversionFailed> { forEngine("junk", null, "https://h/x", STORED_AS_IS) }
    }

    @Test fun jsonTranscriptWithABomConverts() = assertEquals(
        "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHi\n\n",
        transcriptJsonToWebVtt("\uFEFF" + """{"segments":[{"startTime":1,"endTime":2,"body":"Hi"}]}"""),
    )

    @Test fun srtCueWithoutABlankLineKeepsTheNextIndexOutOfItsText() = assertEquals(
        "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHello\n\n00:00:03.000 --> 00:00:04.000\nBye\n\n",
        toWebVtt("1\n00:00:01,000 --> 00:00:02,000\nHello\n2\n00:00:03,000 --> 00:00:04,000\nBye\n", SubtitleFormat.SRT),
    )

    @Test fun deeplyNestedTtmlReturnsWithTheTextCut() {
        val depth = 100_000
        val doc = """<tt xmlns="http://www.w3.org/ns/ttml"><body><div><p begin="1s" end="2s">""" + "<span>".repeat(depth) + "deep" + "</span>".repeat(depth) + "</p></div></body></tt>"
        val out = try {
            toWebVtt(doc, SubtitleFormat.TTML)
        } catch (e: SubtitleConversionFailed) {
            e.message
        }
        assertEquals(false, out?.contains("deep"))
    }

    @Test fun anHourTooLargeToReadSkipsTheCue() {
        val huge = "07777777777777777777777777777777777777777770"
        val expected = "WEBVTT\n\n00:00:03.000 --> 00:00:04.000\nBye\n\n"
        assertEquals(expected, toWebVtt("$huge:00:01,000 --> $huge:00:02,000\nHi\n\n00:00:03,000 --> 00:00:04,000\nBye\n", SubtitleFormat.SRT))
        assertEquals(expected, toWebVtt("[Events]\nDialogue: 0,$huge:00:01.00,0:00:02.00,D,,0,0,0,,Hi\nDialogue: 0,0:00:03.00,0:00:04.00,D,,0,0,0,,Bye", SubtitleFormat.ASS))
        val doc = """<tt><body><div><p begin="$huge:00:01" end="2s">Hi</p><p begin="$huge:00:01:00" end="2s">Hi</p><p begin="3s" end="4s">Bye</p></div></body></tt>"""
        assertEquals(expected, toWebVtt(doc, SubtitleFormat.TTML))
    }

    @Test fun aTtmlRateOfZeroFallsBackToTheDefault() = assertEquals(
        "WEBVTT\n\n00:00:00.000 --> 00:00:01.000\nHi\n\n",
        toWebVtt(
            """<tt xmlns:ttp="http://www.w3.org/ns/ttml#parameter" ttp:frameRate="0" ttp:tickRate="0"><body><div><p begin="0f" end="1s">Hi</p></div></body></tt>""",
            SubtitleFormat.TTML,
        ),
    )
}
