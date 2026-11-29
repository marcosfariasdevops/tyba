---
id: 002.2
title: "#324 logic: book progress in history and per-work book reader settings"
wave: 002
depends_on: [001.4]
---

## Goal
Record and read a book entry's place in history as a text offset of a text length (ADR 0122, "Progress and position"). Add the book reader settings with their defaults and per-work values on the ADR 0104 mechanism (ADR 0122, "Reader settings per work").

## Scope
In scope:
- **`History.kt`:**
  - `recordBookProgress(item, offset, length, atEnd)` and `resumeOffset(item)`;
  - the history run grouping covers books;
  - `markWatched` uses `hasDuration` instead of `paged`.
- **`book/BookPrefs.kt`:** the enums `BookFlow`, `BookFont`, `BookTextSize`, `BookLineSpacing`, `BookMargins` and `BookTheme`, and their `Pref`s.
- **`Reader.kt`:** `WorkReaderPrefs` gains the book prefs.
- `PrefRegistry` (tests).
- Tests.

Out of scope:
- the UI;
- the tracker push (books are skipped already).

## Files
- `sharedLogic/src/commonMain/kotlin/library/History.kt`
- `sharedLogic/src/commonMain/kotlin/book/BookPrefs.kt` (new)
- `sharedLogic/src/commonMain/kotlin/library/Reader.kt` (`WorkReaderPrefs` only)
- `sharedLogic/src/commonTest/kotlin/library/PrefRegistry.kt` (`AllPrefs` only)
- `sharedLogic/src/commonTest/kotlin/book/BookProgressTest.kt` (new)
- `sharedLogic/src/commonTest/kotlin/book/BookPrefsTest.kt` (new)

## Steps
1. **Progress (`History.kt`).**
   ```kotlin
   /**
    * Records that the book entry [item] is open at text offset [offset] of its [length] (ADR 0122): the row's position and duration hold
    * them ([HistoryEntry.textOffset]). [atEnd]: the end of the text is on screen, which finishes the entry. Same rules as [recordProgress].
    */
   public suspend fun Library.recordBookProgress(item: PlayItem, offset: Int, length: Int, atEnd: Boolean) {
       val at = offset.coerceIn(0, (length - 1).coerceAtLeast(0)).toLong()
       writeProgress(item, at, length.toLong(), atEnd || (length > 0 && Progress.reached(ContentType.BOOK, at, length.toLong())))
   }
   /** The offset to open [item] at: the last one recorded, or 0 for an entry never opened or already finished. */
   public suspend fun Library.resumeOffset(item: PlayItem): Int = db.history().get(item.source, item.itemId)?.progress?.resumeOffset ?: 0
   ```
   - In the run grouping (`e.type != ContentType.COMIC || ref == null`), use `!e.type.readable`, so consecutive chapters of one book group like a comic's.
   - In `markWatched`, replace `val comic = item.type.paged` with `val timed = item.type.hasDuration`, and keep the behaviour:
     - a timed item takes its duration from seconds;
     - a comic's position is its last page (`duration - 1`);
     - a book's position is `duration - 1` too, so the row reads finished.
     Update the `why:` comment to name books (ADR 0122).
2. **Prefs (`book/BookPrefs.kt`).** Package `io.gitlab.marcosfariasdev.tyba.sharedlogic.book`. Each enum carries its value so the UI does not invent numbers:
   ```kotlin
   public enum class BookFlow { PAGED, SCROLL }
   public enum class BookFont { SERIF, SANS }
   public enum class BookTextSize(public val sp: Int) { XS(14), S(16), M(18), L(20), XL(24), XXL(28) }
   public enum class BookLineSpacing(public val multiplier: Float) { TIGHT(1.3f), NORMAL(1.5f), LOOSE(1.8f) }
   public enum class BookMargins(public val dp: Int) { NARROW(12), NORMAL(24), WIDE(48) }
   public enum class BookTheme { APP, LIGHT, SEPIA, DARK }
   public val BookFlowPref: Pref<BookFlow> = enumPref("reader.book.flow", PrefScope.SYNCED, BookFlow.PAGED)
   public val BookFontPref: Pref<BookFont> = enumPref("reader.book.font", PrefScope.SYNCED, BookFont.SERIF)
   public val BookTextSizePref: Pref<BookTextSize> = enumPref("reader.book.size", PrefScope.SYNCED, BookTextSize.M)
   public val BookLineSpacingPref: Pref<BookLineSpacing> = enumPref("reader.book.lineSpacing", PrefScope.SYNCED, BookLineSpacing.NORMAL)
   public val BookMarginsPref: Pref<BookMargins> = enumPref("reader.book.margins", PrefScope.SYNCED, BookMargins.NORMAL)
   public val BookThemePref: Pref<BookTheme> = enumPref("reader.book.theme", PrefScope.SYNCED, BookTheme.APP)
   /** The book settings a work can hold its own value of (ADR 0122, ADR 0104); [TapZonesPref] is shared with comics. */
   public val BookReaderPrefs: List<Pref<*>> = listOf(BookFlowPref, BookFontPref, BookTextSizePref, BookLineSpacingPref, BookMarginsPref, BookThemePref, TapZonesPref)
   ```
   Import `Pref`, `PrefScope`, `enumPref` and `TapZonesPref` from `library`.
3. **Per work (`Reader.kt`).** Append the six book prefs (not `TapZonesPref`, which is already there) to `WorkReaderPrefs`. `workReaderPref`, `workReaderSetting`, `workReaderOverridden` and `resetWorkReader` then cover them with keys like `reader.work.<source>.<series>.book.flow`. Update the KDoc of `WorkReaderPrefs` to say it holds the comic and the book settings.
4. **`PrefRegistry.kt`.** Add the six prefs to `AllPrefs` next to the reader prefs. `ReaderKt.workReaderPref` is already a family, so the per-work keys need nothing.
5. **Tests.**
   - **`BookProgressTest`**, with `testLibrary()` and a `PlayItem(…, ContentType.BOOK, …, entry = EntryRef(...))`:
     - the offset and length are stored and read through `textOffset`/`textLength`;
     - an offset past the length is clamped;
     - `atEnd` finishes;
     - 95% finishes;
     - `resumeOffset` returns the offset, and 0 once finished;
     - paused history records nothing (use `HistoryPausedPref`);
     - a finished entry of a tracked work bumps its tracked progress (as comics do; see `TrackingTest` for a tracked work fixture);
     - `markWatched` on a book row with a length gives a finished row with position `length - 1`;
     - the run grouping puts two chapters of one book work in one run.
   - **`BookPrefsTest`:**
     - defaults;
     - `workReaderPref(BookTextSizePref, s, w)` overrides only that work;
     - `workReaderOverridden` becomes true;
     - `resetWorkReader` drops it;
     - `workReaderSetting` follows the default after a reset;
     - every book pref is `SYNCED`.
6. Run `tyba-gradle spotlessApply`, then commit: `feat(book): book progress in history and per-work book settings`.

## Acceptance
```sh
tyba-gradle :sharedLogic:jvmTest --tests '*BookProgressTest' --tests '*BookPrefsTest' --tests '*HistoryTest' --tests '*HistoryRunsTest' --tests '*ComicTest' --tests '*PrefTest' --tests '*PrefRoutingTest' --tests '*TrackingTest'
tyba-gradle :sharedUI:jvmTest --tests '*ReaderSettingsTest' --tests '*HistoryRunsUiTest'
tyba-gradle :testing:jvmTest --tests '*ArchitectureTest'
tyba-gradle spotlessCheck
tyba-gradle :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
```

## Risks
- **`ArchitectureTest.noFunctionOnlyForwardsToAPublicPref`.** Do not add helpers such as `fun Library.bookFlow() = pref(BookFlowPref)`. Callers use `pref`, `set` and `rememberPref`.
- **`ReaderSettingsTest` (sharedUI)** may count `WorkReaderPrefs` or iterate it to draw the comic sheet. If it fails because the list grew, change the comic sheet's source of truth to the comic prefs only: a new `internal val ComicReaderPrefs` in `Reader.kt` equal to the old list, with `WorkReaderPrefs = ComicReaderPrefs + book prefs`. Keep the UI change out of this plan unless a test forces it.
- **Offsets are a sync format.** Do not round or scale the offset. Store it as it is.
- **Siblings in wave 002.** 002.1 owns `Library.kt`, `Offline.kt`, `book/Load.kt`, `book/Document.kt` and `download/BookFiles.kt`. 002.3 owns `book/Paginate.kt`. 002.4 owns `ItemActions.kt`, `Bookmarks.kt`, `LinkSuggestions.kt` and sharedUI. Stay out of them.
