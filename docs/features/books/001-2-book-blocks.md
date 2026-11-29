---
id: 001.2
title: "#324 logic: book document model, XHTML to blocks, text offsets"
wave: 001
depends_on: []
---

## Goal
Build the pure core of the book reader in `:sharedLogic`, in the new package `io.gitlab.marcosfariasdev.tyba.sharedlogic.book`:
- the document model (blocks, runs and marks; chapters; the table of contents; the document);
- a converter from an HTML or XHTML string to blocks;
- the text-offset arithmetic that history progress uses.

ADR 0122 (`docs/adr/0122-books-and-the-epub-reader.md`, sections "The book model", "The renderer" and "Progress and position") is the spec. It may land in the same wave; if it is not in your tree yet, this plan restates everything you need. No UI, no Compose, no EPUB zip handling (plan 001.3 does that), no network.

## Scope
In scope:
- `Blocks.kt`: the model. `TextMark`, `Run`, `Block` (sealed), `BookChapter`, `TocEntry`, `BookDocument`, `BookPosition`.
- `Xhtml.kt`: `htmlBlocks(html, resolve)`, which returns a `ChapterBlocks` (blocks, anchor ids to block index, a title guess).
- `Offsets.kt`: chapter lengths, document length, `offsetOf(position)`, `positionOf(offset)`, and `chapterStart(chapter)`.
- Unit tests and a kotest-property test.

Out of scope:
- reading zips or OPF (001.3);
- pagination (002.3);
- rendering (003.1).

## Files
- `sharedLogic/src/commonMain/kotlin/book/Blocks.kt` (new)
- `sharedLogic/src/commonMain/kotlin/book/Xhtml.kt` (new)
- `sharedLogic/src/commonMain/kotlin/book/Offsets.kt` (new)
- `sharedLogic/src/commonTest/kotlin/book/XhtmlBlocksTest.kt` (new)
- `sharedLogic/src/commonTest/kotlin/book/BookOffsetsTest.kt` (new)
- `sharedLogic/src/commonTest/kotlin/book/BookOffsetsPropertyTest.kt` (new)

## Steps
1. **Model (`Blocks.kt`).** `:sharedLogic` uses `explicitApi()`, so every declaration needs `public` or `internal`.
   ```kotlin
   package io.gitlab.marcosfariasdev.tyba.sharedlogic.book
   public enum class TextMark { BOLD, ITALIC, UNDERLINE, STRIKE, CODE, SUPERSCRIPT, SUBSCRIPT, SMALL }
   /** A stretch of text with the same marks; [link] is a resolved target (an http(s) URL, or "<chapterHref>#<id>" inside the book). */
   public data class Run(val text: String, val marks: Set<TextMark> = emptySet(), val link: String? = null)
   public sealed interface Block {
       /** Characters this block counts in a text offset (ADR 0122): its text length; 1 for an image or a rule. */
       public val length: Int
       public data class Heading(val level: Int, val runs: List<Run>, val centered: Boolean = false) : Block
       public data class Paragraph(val runs: List<Run>, val indent: Int = 0, val centered: Boolean = false, val caption: Boolean = false) : Block
       public data class ListItem(val runs: List<Run>, val marker: String, val depth: Int) : Block
       public data class Preformatted(val text: String) : Block
       public data class Image(val src: String, val alt: String? = null, val width: Int? = null, val height: Int? = null) : Block
       public data object Rule : Block
   }
   public val Block.text: String  // runs joined; Preformatted.text; "" for Image and Rule
   public data class BookChapter(val href: String, val title: String?, val blocks: List<Block>, val anchors: Map<String, Int> = emptyMap())
   public data class TocEntry(val title: String, val chapter: Int, val block: Int = 0, val depth: Int = 0)
   public data class BookDocument(
       val title: String, val authors: List<String> = emptyList(), val language: String? = null, val description: String? = null,
       val chapters: List<BookChapter>, val toc: List<TocEntry> = emptyList(), val rightToLeft: Boolean = false,
   )
   /** A place in a document: [chapter] and [block] indexes and a character [char] inside the block (0 for an image or a rule). */
   public data class BookPosition(val chapter: Int, val block: Int, val char: Int = 0)
   ```
   `length` is the length of `text` for the text blocks and 1 for `Image` and `Rule`. Implement it as an overriding `val` in each class (`get()`), not as a stored constructor field.
2. **XHTML to blocks (`Xhtml.kt`).** Signature:
   ```kotlin
   public data class ChapterBlocks(val blocks: List<Block>, val anchors: Map<String, Int>, val title: String?)
   /** [resolve] maps an href or src as written to the stored target, or null to drop the link or image. */
   public fun htmlBlocks(html: String, resolve: (String) -> String? = { it }): ChapterBlocks
   ```
   - Parse with `Ksoup.parse(html)`, the HTML parser, which tolerates broken XHTML. ksoup is already a `commonMain` dependency; see `library/Opml.kt` for its imports. Walk `body` (or the whole document when there is no body).
   - **Dropped:** `head`, `script`, `style`, `noscript`, `template`; any element with the `hidden` attribute or with `display:none` in its `style`; and `epub:type`/`role` page-break markers (`epub:type~=pagebreak`, `role=doc-pagebreak`).
   - **Block elements:**
     - `h1`–`h6` give a `Heading(level)`.
     - `p`, and a `div` or `section` whose children are only inline content, give a `Paragraph`. Any other `div`, `section`, `article`, `aside`, `header`, `footer`, `main`, `nav`, `figure`, `body` or unknown block tag is a container: recurse into it, and wrap stray inline text as a `Paragraph`.
     - `blockquote` recurses with `indent + 1`.
     - `ul`/`ol`/`li` give a `ListItem`. The marker is `•` for `ul`, and `"$n."` for `ol`, where n starts at the `start` attribute or 1. `depth` counts nested lists from 0, and a nested list inside an `li` gives its own items after the parent's text.
     - `pre` gives `Preformatted`, keeping its whitespace.
     - `hr` gives `Rule`.
     - `img` gives `Image(src = resolve(src))`; the same for SVG `<image href|xlink:href>`. Skip the image when `resolve` returns null. `alt`, and the `width`/`height` attributes when they are plain integers.
     - `figcaption` gives `Paragraph(caption = true)`.
     - `dt` gives a `Paragraph` with `BOLD` on every run; `dd` gives `Paragraph(indent + 1)`.
     - A table gives one `Paragraph` per `tr`, with the cell texts joined by `" · "`.
     - `math` gives its text content as a `Paragraph` when it is a block, or as a run when it is inline.
   - **Inline elements:**
     - `em`/`i`/`cite`/`var`/`dfn` add `ITALIC`;
     - `strong`/`b` add `BOLD`;
     - `u`/`ins` add `UNDERLINE`;
     - `s`/`strike`/`del` add `STRIKE`;
     - `code`/`kbd`/`samp`/`tt` add `CODE`;
     - `sup` adds `SUPERSCRIPT`, `sub` adds `SUBSCRIPT`, `small` adds `SMALL`;
     - `a[href]` sets `link = resolve(href)`;
     - `br` adds a `"\n"`;
     - every other inline tag adds its text.
     Adjacent runs with the same marks and link are merged.
   - **Whitespace.** Outside `pre`, collapse runs of whitespace to one space as HTML does, and trim each block's start and end. Drop text blocks that end up empty.
   - **Centred.** A block is centred when it or an ancestor is `<center>`, or has `text-align: center` (case- and space-insensitive) in its `style` attribute. Only `Heading` and `Paragraph` carry it.
   - **Anchors.** For every element with an `id` (and every `a[name]`), map the id to the index of the block that holds it. When the element is a container, that is the index of the next block emitted. When the id comes after the last block, clamp it to the last block.
   - **Title.** The first `Heading`'s text, else `<title>`, else null.
3. **Offsets (`Offsets.kt`).** Each block takes `block.length + 1` characters: its text plus one break after it.
   ```kotlin
   public val BookChapter.length: Int            // sum of (block.length + 1)
   public val BookDocument.length: Int           // sum of chapter lengths
   public fun BookDocument.chapterStart(chapter: Int): Int
   public fun BookDocument.offsetOf(p: BookPosition): Int     // clamps p.char to the block's length
   public fun BookDocument.positionOf(offset: Int): BookPosition // clamps to [0, length - 1]; an empty document gives BookPosition(0, 0)
   ```
   Use a cumulative array computed once per call path, so `positionOf` is a binary search and not a scan for large books. A lazily built private cache per document is fine.
4. **Tests**, with `kotlin.test` in `commonTest`.
   - **`XhtmlBlocksTest`**, one test per bullet of step 2:
     - headings and levels;
     - nested emphasis merged into runs;
     - `br` as a line break;
     - nested lists, `ol start`;
     - `blockquote` indent;
     - `pre` whitespace kept;
     - images resolved, and dropped when `resolve` returns null;
     - an SVG cover `<image xlink:href>`;
     - a table flattened with `·`;
     - `dl`;
     - script, style and hidden content dropped;
     - a page-break span dropped;
     - centred from `<center>` and from `style`;
     - anchors on a block, on a container and at the end;
     - links resolved, and dropped when `resolve` returns null;
     - malformed XHTML (unclosed `p`, a self-closing `<p/>`) does not throw;
     - an empty body gives no blocks;
     - the title guess.
   - **`BookOffsetsTest`:**
     - lengths on a hand-made document;
     - `offsetOf`/`positionOf` at chapter starts and ends;
     - an image counts as 1;
     - clamping below 0 and past the end;
     - an empty document.
   - **`BookOffsetsPropertyTest`:** use `props()` from `sharedLogic/src/commonTest/kotlin/Property.kt` with `checkAll`, and an `Arb` that builds documents of 1–5 chapters of 0–20 random blocks. Check that `offsetOf(positionOf(o)) == o` for every `o` in range, that `positionOf` is monotonic, and that `htmlBlocks` on `Arb.string()` never throws. Keep the iteration count at the `props()` default.
5. Run `tyba-gradle spotlessApply`, then commit: `feat(book): document model, XHTML blocks and text offsets`.

## Acceptance
```sh
tyba-gradle :sharedLogic:jvmTest --tests '*XhtmlBlocksTest' --tests '*BookOffsetsTest' --tests '*BookOffsetsPropertyTest'
tyba-gradle :testing:jvmTest --tests '*ArchitectureTest'
tyba-gradle spotlessCheck
tyba-gradle :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
```

## Risks
- **Konsist package rule.** The file `sharedLogic/src/commonMain/kotlin/book/Blocks.kt` must declare package `io.gitlab.marcosfariasdev.tyba.sharedlogic.book` (ADR 0077), and the same holds for the tests under `commonTest/kotlin/book/`.
- **No Compose in sharedLogic.** `ArchitectureTest.sharedLogicNeverImportsCompose` fails on any `androidx.compose` import. The name `TextMark` avoids clashing with Compose's `SpanStyle` in the UI later.
- **ksoup and namespaces.** The HTML parser keeps prefixed tag names such as `svg:image` or `epub:switch`. Match tags with `normalName()` and accept both `image` and `svg:image`. Read `xlink:href` as an attribute name.
- **Offsets are a sync format.** History rows from two devices must agree on them, so keep the counting rule exactly "text length, 1 for an image or a rule, plus 1 after every block". Do not count list markers or the `" · "` table separators differently from how they appear in `text`: the separators are part of the text, and markers are not.
- **Detekt.** Recursion over the DOM is fine. Avoid a broad `catch (e: Exception)`, because ksoup does not throw on bad HTML.
- **Siblings.** Plan 001.3 adds `book/Epub.kt` in the same package and plan 001.4 edits `ItemTraits.kt`/`Progress.kt`. Do not create or edit those files.
