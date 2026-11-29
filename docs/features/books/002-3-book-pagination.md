---
id: 002.3
title: "#324 logic: page breaks from measured lines (pure)"
wave: 002
depends_on: [001.2]
---

## Goal
A pure, tested function that splits one chapter's measured blocks into pages of a given height (ADR 0122, "Paged and scroll"):
- a line never splits;
- an image or line taller than a page gets a page of its own;
- a heading is never the last thing on a page;
- a text position maps to its page and back.

The UI (plan 003.1) measures the lines with Compose's `TextMeasurer` and hands this function plain numbers, so the logic has no Compose dependency and can be unit-tested.

## Scope
In scope:
- `book/Paginate.kt`: `MeasuredBlock`, `PageMark`, `BookPageSlice`, `paginate`, `pageOf` and `BookPageSlice.start`.
- Unit and property tests.

Out of scope: measuring and drawing.

## Files
- `sharedLogic/src/commonMain/kotlin/book/Paginate.kt` (new)
- `sharedLogic/src/commonTest/kotlin/book/PaginateTest.kt` (new)
- `sharedLogic/src/commonTest/kotlin/book/PaginatePropertyTest.kt` (new)

## Steps
1. **Types.**
   ```kotlin
   /**
    * One block of a chapter as laid out at the page width: [lineBottoms] are the bottoms of its lines from the block's top, ascending
    * (an image or a rule is one line), [lineStarts] the character in the block each line starts at (same size), [spaceBefore] the gap
    * above it when it does not open a page, [keepWithNext] for a heading, which must share its page with the next block's first line.
    */
   public data class MeasuredBlock(val lineBottoms: List<Float>, val lineStarts: List<Int>, val spaceBefore: Float = 0f, val keepWithNext: Boolean = false)
   public data class PageMark(val block: Int, val line: Int)
   /** Lines [from] up to, not including, [to]; [to] is PageMark(blocks.size, 0) on the last page. */
   public data class BookPageSlice(val from: PageMark, val to: PageMark)
   public fun paginate(blocks: List<MeasuredBlock>, pageHeight: Float): List<BookPageSlice>
   /** The page holding character [char] of block [block]; clamps to the first and last page. */
   public fun List<BookPageSlice>.pageOf(blocks: List<MeasuredBlock>, block: Int, char: Int): Int
   /** The block and character the page starts at, for progress. */
   public fun BookPageSlice.start(blocks: List<MeasuredBlock>): Pair<Int, Int>
   ```
2. **Algorithm (greedy, top to bottom).**
   - Keep `used`, the height used on the current page. The height of line i of a block is `lineBottoms[i] - (if i == 0) 0 else lineBottoms[i - 1]`.
   - The first line of a block adds `spaceBefore`, unless it opens the page.
   - If `used + lineHeight > pageHeight` and the page is not empty, close the page before this line.
   - A line taller than `pageHeight` on an empty page takes the page alone. The UI clips or scales it; images are already scaled to at most the page height by the caller.
   - **Keep with next.** After placing the last line of a `keepWithNext` block, if the next block's first line (with its `spaceBefore`) would not fit on this page, move the whole kept block to a new page. Do this only when the kept block does not itself start the page, so it cannot loop. A run of consecutive headings moves together.
   - An empty chapter (no blocks) gives one empty page, `BookPageSlice(PageMark(0,0), PageMark(0,0))`, so a pager always has a page.
   - The pages cover every line exactly once, in order.
   - Guard against `pageHeight <= 0`: treat it as one line per page.
3. **`pageOf`:**
   - find the line of `block` whose `lineStarts` is the largest one `<= char`;
   - return the page whose range holds `(block, line)`, by binary search over the slices;
   - clamp a block past the end to the last page, and an empty list to 0.
4. **Tests (`PaginateTest`)**, with blocks built by hand from line heights:
   - all on one page;
   - an exact fit at the bottom;
   - a paragraph split between lines across two pages;
   - `spaceBefore` dropped at a page top;
   - a tall image alone;
   - a heading pushed to the next page when its next line does not fit;
   - two headings pushed together;
   - a heading at the top of a page that cannot fit with its next line stays (no loop);
   - an empty chapter;
   - `pageOf` at the start, in the middle, on a page boundary and past the end;
   - `start` of each page.
5. **Property test (`PaginatePropertyTest`)**, with `props()` from `Property.kt`. Over random blocks (1–40 blocks, 1–30 lines each, heights 1–60, page heights 50–800), check:
   - the slices are contiguous and cover every line once;
   - no page except a single-line page exceeds `pageHeight`;
   - `pageOf(start(p)) == p` for every page;
   - no page ends with a `keepWithNext` block's last line when the next block exists and the kept block did not start the page.
6. Run `tyba-gradle spotlessApply`, then commit: `feat(book): page breaks from measured lines`.

## Acceptance
```sh
tyba-gradle :sharedLogic:jvmTest --tests '*PaginateTest' --tests '*PaginatePropertyTest'
tyba-gradle :testing:jvmTest --tests '*ArchitectureTest'
tyba-gradle spotlessCheck
tyba-gradle :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
```

## Risks
- **Float comparisons.** Use a small epsilon (`0.5f` px) when checking the fit, so a line that fits exactly is not pushed off by rounding. Document it in a `why:` comment.
- **Performance.** A chapter can have thousands of blocks and tens of thousands of lines. Keep `paginate` O(lines) and `pageOf` O(log pages), with no lists copied per line.
- **Siblings in wave 002.** Only this plan creates `book/Paginate.kt`. Do not touch `Blocks.kt` or `Offsets.kt` (from 001.2); read them only.
