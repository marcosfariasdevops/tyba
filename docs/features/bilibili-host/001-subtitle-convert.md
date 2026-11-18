---
id: 001.2
title: Subtitle format detection and conversion to WebVTT (pure core library)
wave: 001
depends_on: []
---

## Goal
Grill 6, the converter half. A pure, well-tested core library that names a subtitle's format (declared name, URL suffix, or content sniffing) and converts SRT, ASS/SSA, TTML and Bilibili BCC JSON to WebVTT. Later plans call it from downloads (002.4) and playback (003.2). No I/O, no networking, no API change here.

## Scope
In: a new package `io.gitlab.marcosfariasdev.tyba.core.subtitle` under `core/src/commonMain/kotlin/subtitle/` and its tests.
Not in: `Api.kt` (`Subtitle.format` arrives in 001.1; this code takes the format as a plain `String?`), engines, the controller, downloads, the harness.

## Files
- `core/src/commonMain/kotlin/subtitle/Formats.kt` (new)
- `core/src/commonMain/kotlin/subtitle/Convert.kt` (new)
- `core/src/commonTest/kotlin/subtitle/SubtitleConvertTest.kt` (new)

## Steps
1. `Formats.kt`:
   ```kotlin
   public enum class SubtitleFormat(public val extension: String) { VTT("vtt"), SRT("srt"), ASS("ass"), TTML("ttml"), BCC("json") }
   /** "vtt"/"webvtt", "srt"/"subrip", "ass"/"ssa", "ttml"/"dfxp"/"xml", "bcc"; case-insensitive; null for anything else. */
   public fun subtitleFormatOf(name: String?): SubtitleFormat?
   /** From the URL path's suffix (query ignored): .vtt .srt .ass .ssa .ttml .dfxp; also a `fmt=`/`format=` query value via subtitleFormatOf. Never .json/.xml (too vague). */
   public fun subtitleFormatFromUrl(url: String): SubtitleFormat?
   /** Sniffs the text (BOM and leading blank lines skipped): WEBVTT -> VTT; "[Script Info]" or "[Events]" -> ASS; an XML root `<tt` (optionally after `<?xml`) -> TTML; a JSON object with a "body" array of objects that have from/to/content -> BCC; a block "N\n00:00:01,000 --> ..." -> SRT; else null. */
   public fun sniffSubtitle(text: String): SubtitleFormat?
   /** declared (when known) > URL > sniff (when text given). */
   public fun resolveSubtitleFormat(declared: String?, url: String, text: String?): SubtitleFormat?
   /** Formats every engine reads; downloads keep these as they are (ADR 0012). */
   public val STORED_AS_IS: Set<SubtitleFormat> = setOf(SubtitleFormat.VTT, SubtitleFormat.SRT, SubtitleFormat.ASS)
   ```
2. `Convert.kt`:
   ```kotlin
   public class SubtitleConversionFailed(message: String) : Exception(message)
   /** WebVTT for [text] in [format]; VTT is returned unchanged. Throws SubtitleConversionFailed when nothing parses. */
   public fun toWebVtt(text: String, format: SubtitleFormat): String
   public data class EngineSubtitle(val text: String, val format: SubtitleFormat)
   /** [text] as is when its resolved format is in [readable], else converted to VTT. A format that does not resolve throws SubtitleConversionFailed (callers then pass the original track through). */
   public fun forEngine(text: String, declared: String?, url: String, readable: Set<SubtitleFormat>): EngineSubtitle
   ```
   Output shape: `WEBVTT\n\n` then cues `HH:MM:SS.mmm --> HH:MM:SS.mmm\n<text>\n\n`, sorted by start; drop cues with blank text; an end not after the start becomes start + 1 ms; escape `&`, `<`, `>` in plain text (keep `<i>`, `<b>`, `<u>` from SRT).
   - SRT: tolerate `\r\n`, missing index lines, `.` or `,` before the milliseconds, positional suffixes after the end time (dropped); strip `{\an8}`-style tags.
   - ASS/SSA: read `[Events]`, its `Format:` line (field order varies; default `Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text`), `Dialogue:` lines split into exactly that many fields (Text is the rest, commas included); times `H:MM:SS.cc`; remove `{...}` override blocks; `\N` and `\n` -> newline, `\h` -> space; ignore `Comment:` lines.
   - TTML: parse with Ksoup's XML parser (`Ksoup.parse(text, Parser.xmlParser())`, already a core dependency); every `p` element with `begin` and `end` or `dur`; times: clock `HH:MM:SS(.fff)`, `HH:MM:SS:FF` (frames, `ttp:frameRate` on `tt`, default 30), offsets with `h`/`m`/`s`/`ms`/`f`/`t` (`ttp:tickRate`, default 1); `<br/>` -> newline; text of nested `span`s concatenated. `begin` on ancestor `div`/`body` is ignored (note it with a `// shortcut:` comment).
   - BCC (Bilibili): `{"body":[{"from":1.2,"to":3.4,"content":"..."}...]}` via `kotlinx.serialization.json` (`Json.parseToJsonElement`); `content` newlines kept.
3. Tests (`SubtitleConvertTest`): one small inline sample per format converts to the exact expected VTT; sniffing of each format, of a BOM-prefixed file and of junk (null); `subtitleFormatFromUrl` (`a.srt?x=1`, `.../timedtext?fmt=vtt`, `.json` -> null); `forEngine` passes ASS through when ASS is readable and converts it when not; BCC with 0 cues throws `SubtitleConversionFailed`; ASS Text with commas survives; TTML frames and ticks.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*SubtitleConvertTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:compileAndroidMain
grep -q 'fun toWebVtt' core/src/commonMain/kotlin/subtitle/Convert.kt
grep -q 'fun forEngine' core/src/commonMain/kotlin/subtitle/Convert.kt
grep -q 'fun sniffSubtitle' core/src/commonMain/kotlin/subtitle/Formats.kt
grep -q 'STORED_AS_IS' core/src/commonMain/kotlin/subtitle/Formats.kt
```

## Risks
- Real BCC/TTML files vary; keep parsers lenient (skip a bad cue, fail only when no cue parses).
- ASS styling (positions, karaoke, colours) is lost in WebVTT; that only happens where the engine cannot read ASS (Android), which the grill accepts.
- Keep this package free of `java.io` and HTTP so the harness (002.4) and both engines can call it.
