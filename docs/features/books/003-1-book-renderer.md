---
id: 003.1
title: "#324 UI: render book blocks in Compose, measure and draw pages, scroll column"
wave: 003
depends_on: [002.1, 002.2, 002.3]
---

## Goal
Draw a book's blocks with Compose, in `:sharedUI` (package `io.gitlab.marcosfariasdev.tyba.sharedui.book`). This plan adds the building blocks of the reader, not the reader screen (plan 004.1):
- the reader's text style from the book settings;
- blocks to `AnnotatedString`, with clickable links;
- images from an `OpenedBook`;
- a measurer that feeds `paginate`;
- one composable that draws a page slice;
- one that draws a block in scroll mode.

This follows ADR 0122, "The renderer" and "Paged and scroll".

## Scope
In scope:
- `BookStyle.kt`: settings to `BookStyle` (a `TextStyle` per block kind, colours per theme, margins, column width).
- `BlockText.kt`: `Block` to `AnnotatedString` with `SpanStyle`s and `LinkAnnotation`s.
- `BookImage.kt`: a composable that shows `OpenedBook.image(src)` through Coil, sized to the column and capped at a max height.
- `PageMeasure.kt`: builds `MeasuredBlock`s with a `TextMeasurer`.
- `BookPage.kt`: draws a `BookPageSlice`.
- `BookBlock.kt`: draws one whole block for the scroll column.
- Tests.

Out of scope: the screen, the chrome, settings sheets, and opening.

## Files
- `sharedUI/src/commonMain/kotlin/book/BookStyle.kt` (new)
- `sharedUI/src/commonMain/kotlin/book/BlockText.kt` (new)
- `sharedUI/src/commonMain/kotlin/book/BookImage.kt` (new)
- `sharedUI/src/commonMain/kotlin/book/PageMeasure.kt` (new)
- `sharedUI/src/commonMain/kotlin/book/BookPage.kt` (new)
- `sharedUI/src/commonMain/kotlin/book/BookBlock.kt` (new)
- `sharedUI/src/jvmTest/kotlin/book/BlockTextTest.kt` (new)
- `sharedUI/src/jvmTest/kotlin/book/BookPageTest.kt` (new)

## Steps
1. **`BookStyle.kt`.**
   ```kotlin
   @Immutable internal data class BookStyle(
       val body: TextStyle, val headings: List<TextStyle> /* h1..h6 */, val caption: TextStyle, val mono: TextStyle,
       val background: Color, val content: Color, val link: Color, val margin: Dp, val maxColumn: Dp = 680.dp,
       val paragraphGap: Dp, val indentStep: Dp = 24.dp,
   )
   @Composable internal fun bookStyle(font: BookFont, size: BookTextSize, spacing: BookLineSpacing, margins: BookMargins, theme: BookTheme): BookStyle
   ```
   - **Font:** `FontFamily.Serif` or `FontFamily.SansSerif`. The body size is `size.sp.sp`, and the line height is `size.sp * spacing.multiplier`. Headings scale 1.6, 1.4, 1.25, 1.15, 1.05 and 1.0 of the body size, in bold.
   - **Colours by theme:**
     - APP uses `MaterialTheme.colorScheme.surface`/`onSurface` and `primary` for links;
     - LIGHT is `#FFFFFF`/`#1C1B1F`;
     - SEPIA is `#F4ECD8`/`#5B4636`;
     - DARK is `#121212`/`#E6E1E5`.
     Put the colours in private `val`s with a `why:` comment ("reading surfaces, not theme colours").
   - **Spacing:** the margin is `margins.dp.dp`, and `paragraphGap` is 0.6 of the body line height.
2. **`BlockText.kt`.**
   ```kotlin
   internal fun Block.annotated(style: BookStyle, onLink: (String) -> Unit): AnnotatedString
   ```
   - **Marks to `SpanStyle`:**
     - BOLD is `FontWeight.Bold`;
     - ITALIC is `FontStyle.Italic`;
     - UNDERLINE and STRIKE are `TextDecoration`s (combined);
     - CODE is `FontFamily.Monospace`;
     - SUPERSCRIPT and SUBSCRIPT are a `BaselineShift` with font size 0.75em;
     - SMALL is 0.85em.
   - **Links:** `withLink(LinkAnnotation.Clickable(tag = link, styles = TextLinkStyles(SpanStyle(color = style.link, textDecoration = Underline))) { onLink(link) })`.
   - **Block kinds:** a `ListItem` prefixes `"${marker} "`; a `Preformatted` uses `style.mono`; images and rules give an empty string. Centred blocks are handled by the caller through `TextAlign.Center`.
   - **Text must match offsets.** The resulting text must equal `block.text` (from 001.2), except for the list marker prefix. Expose `internal fun Block.prefixLength(): Int`, so offsets map to and from characters in the `AnnotatedString`.
3. **`BookImage.kt`.**
   - The composable is `BookImage(book: OpenedBook, block: Block.Image, width: Dp, maxHeight: Dp, modifier)`.
   - Load the image model in `produceState` on `Dispatchers.IO` through an injected `dispatcher` parameter (detekt's `InjectDispatcher` rule). `BookImage.Bytes` gives a `ByteArray` model. `BookImage.Url` gives an `ImageRequest` with the headers, built the way the comic reader sends `Pages.headers`; read `sharedUI/src/commonMain/kotlin/reader/PageRequests.kt` and reuse its helper.
   - Size it with the block's `width`/`height` when known, scaled to fit the width, at most `maxHeight`, with `ContentScale.Fit`.
   - Respect the data saver as the comic reader does: see `ImageGate.kt`/`DataSaver` usage in `reader/`.
   - On error, show the alt text in a caption style, or nothing.
   - Use `block.alt` as the content description.
4. **`PageMeasure.kt`.**
   ```kotlin
   internal fun measureChapter(chapter: BookChapter, style: BookStyle, measurer: TextMeasurer, widthPx: Int, pageHeightPx: Float, density: Density): List<MeasuredBlock>
   ```
   - **Text blocks:** call `measurer.measure(annotated, style = <its style>, constraints = Constraints(maxWidth = widthPx - indentPx))` with the same `TextAlign` the drawing uses. `lineBottoms[i] = layout.getLineBottom(i)`, `lineStarts[i] = layout.getLineStart(i) - prefixLength` (clamped at 0). `spaceBefore` is `paragraphGap` in pixels (a heading gets twice that).
   - `keepWithNext = block is Block.Heading`.
   - **Images:** one line whose height is the scaled image height (from its width and height, else a 3:2 placeholder of the column width), at most `pageHeightPx`.
   - **Rules:** one line of `paragraphGap` height.
   - Links are not needed for measuring, so pass a no-op `onLink`.
5. **`BookPage.kt`.**
   - The composable is `BookPage(book: OpenedBook, chapter: BookChapter, measured: List<MeasuredBlock>, slice: BookPageSlice, style: BookStyle, onLink: (String) -> Unit, modifier)`.
   - Draw a `Column` of the blocks the slice touches. For a block cut by the slice, draw the full `Text(annotated, style, textAlign)` inside a `Box` of height `lineBottoms[last] - lineTop(first)`, with `Modifier.clipToBounds()`, and the text offset up by `lineTop(first)` (`Modifier.layout`, or `offset { IntOffset(0, -top) }`). A whole block is drawn plainly.
   - Use the same width constraint and `TextAlign` as `measureChapter`, so the lines match.
   - Images go through `BookImage`, and rules are a `HorizontalDivider`.
   - The page fills its width up to `style.maxColumn`, centred, with `style.margin` padding.
6. **`BookBlock.kt`.** `BookBlock(book, block, style, onLink, modifier)` draws one whole block for the scroll column, with the same styles, indents (`indent` and list `depth` times `indentStep`) and gaps.
7. **Tests.**
   - **`BlockTextTest`** (plain JVM tests, no compose rule needed for `annotated`):
     - marks produce the expected `SpanStyle` ranges;
     - a link carries a `LinkAnnotation.Clickable` over its range;
     - the text equals `block.text` with the marker prefix;
     - `prefixLength`;
     - an image gives empty text.
   - **`BookPageTest` (`runComposeUiTest`):**
     - **The slice cuts a paragraph.** Measure a chapter of one long paragraph at a fixed size (`setContent` with a fixed-size `Box`, and `rememberTextMeasurer()` inside the composition), paginate it with `paginate` from 002.3, render page 0 and page 1, and check that each page shows text (`onNodeWithText(substring = true)`), the first page's opening words on page 0, and the later words on page 1.
     - **Headings.** A heading and its paragraph stay on one page when the heading would end the previous page.
     - **Links.** A link click calls `onLink` with the stored target: `performClick` on the text node at the link. Use `onNodeWithText(...).performTouchInput { click(...) }` at the link's position, or assert on the `LinkAnnotation` through semantics if a click is flaky. Keep a `why:` comment.
     - **Images.** An image block from a `testEpub(images = mapOf("img/a.png" to TINY_PNG))` opened with `readEpub(openEpubPackage(file))` shows its content description. Wrap the `OpenedBook` with the internal constructor, or open it with `library.openBook("@device", hash)` after copying the bytes to `library.localBookFile(hash)`, which is simpler.
     - **Themes.** SEPIA gives the sepia background colour (`bookStyle(...)` inside a test composition).
8. Run `tyba-gradle spotlessApply`, then commit: `feat(book): render book blocks and pages in Compose`.

## Acceptance
```sh
tyba-gradle :sharedUI:jvmTest --tests '*BlockTextTest' --tests '*BookPageTest'
tyba-gradle :testing:jvmTest --tests '*ArchitectureTest'
tyba-gradle spotlessCheck
tyba-gradle :sharedUI:detekt :sharedUI:detektMainJvm :sharedUI:detektTestJvm
tyba-gradle :sharedUI:lintAndroidMain
```

## Risks
- **The measured lines must equal the drawn lines.** The `TextMeasurer` and `Text` must get the same style (font, size, line height, `LineHeightStyle`), the same `TextAlign`, the same width constraint, and no `softWrap`/`maxLines` differences. Build both from one private `textStyleFor(block)` and one width.
- **Links open through `openWeb` only** (`ArchitectureTest.onlyOpenWebOpensAUri`). This plan only calls `onLink(target)`. Do not call `LocalUriHandler.openUri`; with `LinkAnnotation.Url` Compose would open it itself, so use `LinkAnnotation.Clickable`.
- **Compose detekt rules** (ADR 0108): composables take a `modifier: Modifier = Modifier` as their first optional parameter and pass it to the root, and state is hoisted.
- **Coil and `ByteArray`.** Coil 3 accepts a `ByteArray` model. Key the request on the src, so a recomposition does not re-decode.
- **Siblings in wave 003.** 003.2 (downloads) and 003.3 (local import) do not touch `sharedUI/.../book/`. Do not edit `App.kt`, `Overlay.kt` or `PlayerUi.kt` (004.1).
