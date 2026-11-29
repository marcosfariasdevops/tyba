---
id: 002.1
title: One chapter or episode row per entry, every language's flag, a Languages section in the item menu
wave: 002
depends_on: [001.1]
---

## Goal
Finish issue #388 in the UI. The series shelf draws one `ChapterRow` or `EpisodeRow` per entry, using the `ShelfVolume.entries` model from plan 001.1, instead of one row per translation. The row shows every language's flag (the first 3, then "+N"). A tap opens the translation listed first. The item menu gains a "Languages" section that lists every translation (flag, language name, scanlation group, read mark) and opens the one picked. Selecting a row selects all its translations. The selection bar counts rows.

## Scope
In scope:
- `SeriesShelf.kt` (sharedUI):
  - `volumeChapters` iterates `v.entries`;
  - `ChapterRow` and `EpisodeRow` take an `EntryTranslations`;
  - selection goes through `shelf.toggle(entry)`.
- `Media.kt`: an optional menu section slot on `ItemMenu` and `MediaRow`.
- A new `EntryLanguages.kt` with the flag strip and the Languages menu section.
- `SeriesScreen.kt`: the selection bar count uses `selectedEntries`.
- New strings in `strings_langrows.xml` (values, values-pt, values-zh).
- A new Compose UI test class.

Out of scope:
- Any sharedLogic change (done in 001.1).
- The gesture rules: on the series page, long-press and right-click on a chapter row still start a selection (`onSelect`), as today. There the menu, and so the Languages section, opens from the row's overflow button. On a non-selectable shelf (a media link's tab), long-press and right-click open it.
- `docs/adr/README.md` (plan 003.1).
- Screenshot goldens: `ScreenshotTest` renders Feed, Library, Browse and Subscriptions, not the series page.

## Files
- `sharedUI/src/commonMain/kotlin/EntryLanguages.kt` (new)
- `sharedUI/src/commonMain/kotlin/Media.kt` (`ItemMenu`, `ItemMenuBody`, `MediaRow`: one new optional parameter)
- `sharedUI/src/commonMain/kotlin/SeriesShelf.kt` (`volumeChapters`, `ChapterRow`, `EpisodeRow`)
- `sharedUI/src/commonMain/kotlin/SeriesScreen.kt` (the `ChapterSelectionBar` count, one line)
- `sharedUI/src/commonMain/composeResources/values/strings_langrows.xml` (new)
- `sharedUI/src/commonMain/composeResources/values-pt/strings_langrows.xml` (new)
- `sharedUI/src/commonMain/composeResources/values-zh/strings_langrows.xml` (new)
- `sharedUI/src/jvmTest/kotlin/LangRowsTest.kt` (new)

## Steps
In a worktree, export `ANDROID_HOME=$HOME/.local/opt/android-sdk` before running Gradle.

Background from plan 001.1, already merged. In package `io.gitlab.marcosfariasdev.tyba.sharedlogic.library`:
- `EntryTranslations(key, translations)` has `shown` (first translation, the one a tap opens), `itemIds` and `languages` (distinct non-blank tags in translation order).
- `ShelfVolume.entries: List<EntryTranslations>`.
- `ShelfState.selectedEntries: Int`.
- `SeriesShelf.toggle(entry: EntryTranslations)` selects or unselects all of an entry's translations.

1. **`strings_langrows.xml` (new, in values, values-pt, values-zh).** Same keys in all three, real translations, no `\'` escapes (`StringResourcesTest`):
   - `langrows_languages`: "Languages" / "Idiomas" / "语言"
   - `langrows_more_flags`: "+%1$d" (the same text in all three)
   - `langrows_flags`: "Languages: %1$s" / "Idiomas: %1$s" / "语言：%1$s"
   - `langrows_read`: "Read" / "Lido" / "已读"
   - `langrows_watched`: "Watched" / "Assistido" / "已看"

   Every key must be used (Android Lint fails on unused resources).
2. **`Media.kt`.** Add `menuSection: (@Composable ColumnScope.(dismiss: () -> Unit) -> Unit)? = null` as the last parameter of `ItemMenu`, and pass it to `ItemMenuBody` (a new parameter there).
   - In `ItemMenuBody`, right after `HorizontalDivider(Modifier.padding(vertical = Spacing.xs))` and before `extra.forEach`, add `menuSection?.let { it(onDismiss); HorizontalDivider(Modifier.padding(vertical = Spacing.xs)) }`.
   - Add the same `menuSection` parameter to `MediaRow`, after `selected`, with the KDoc "Extra rows in the item menu, under the quick actions (a chapter's translations)". Pass it to both `ItemMenu(...)` calls inside `MediaRow`: the overflow button's and the `PointerMenu`'s.
   - Do not change `MediaCard` or any other caller. The default `null` keeps every other menu as it is.
3. **`EntryLanguages.kt` (new, package `io.gitlab.marcosfariasdev.tyba.sharedui`).**
   - `@Composable internal fun LanguageFlags(tags: List<String>, modifier: Modifier = Modifier, max: Int = 3)`:
     - a `Row(modifier.semantics { contentDescription = <langrows_flags with tags.joinToString(", ") { languageName(it) }> }.testTag("entry-flags"), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = CenterVertically)`;
     - inside it, `LanguageFlag(it)` for `tags.take(max)`;
     - when `tags.size > max`, a `Text(stringResource(langrows_more_flags, tags.size - max), style = labelSmall, color = onSurfaceVariant, modifier = Modifier.testTag("entry-flags-more"))`.
   - `@Composable internal fun ColumnScope.EntryLanguagesSection(entry: EntryTranslations, source: String, comic: Boolean, onDismiss: () -> Unit, onOpen: (PlayItem) -> Unit)`:
     - a header `Text(stringResource(langrows_languages), Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs).semantics { heading() }, style = labelLarge, color = onSurfaceVariant)`;
     - then one `DropdownMenuItem` per translation:
       - `text` = `listOfNotNull(t.language?.let(::languageName), t.group).joinToString(" · ")`, falling back to `t.title` when that is empty;
       - `leadingIcon` = `LanguageFlag(t.language, height = 16.dp)`;
       - `trailingIcon` shows an `Icons.Default.Check` with description `langrows_read` (comic) or `langrows_watched` (video) when the translation's status is watched. Read the status as `ChapterRow` does: `library.itemStatus(source, t.id)` collected with `itemStatusNow` as the initial value, `library` from `LocalPlayerUi.current.library`;
       - `enabled = t.unavailable == null`;
       - `onClick = { onDismiss(); onOpen(t.toPlayItem(source)) }`;
       - `Modifier.testTag("entry-language-${t.id}")`.
     - Mark the translation a tap opens (`t.id == entry.shown.id`) with `Modifier.semantics { selected = true }`.
4. **`SeriesShelf.kt`.**
   - **`volumeChapters`:** use `v.entries` in place of `v.chapters` for the empty check and the items: `items(v.entries, key = { "${v.id}/${it.key}" }, contentType = { "chapter" }) { entry -> ... }`. Pass `entry` and `open` to the rows. Keep `DisposableEffect(v.chapters.size)` on the "more" footer keyed on `v.chapters.size`, not `v.entries.size`, because a page that only adds translations to rows already shown leaves the row count unchanged. Keep `v.complete == null` and the error items.
   - **`ChapterRow(b, st, entry: EntryTranslations, open: (PlayItem) -> Unit)`:**
     - `val shown = entry.shown`, `val play = shown.toPlayItem(b.source)`; the status, `seen`, read and tone are computed from `play` as today.
     - `picked = entry.itemIds.any { it in st.selected }`. The tap while selecting and `onSelect` call `shelf.toggle(entry)`.
     - Meta stays `listOfNotNull(shown.language?.let(::languageName), shown.group, pageProgress(seen), shown.publishedAtMillis?.let { relativeTime(it) })`.
     - `metaLeading`: when `entry.languages.size > 1`, `{ LanguageFlags(entry.languages) }`; else today's `shown.language?.let { { LanguageFlag(it) } }`.
     - `menuSection = if (entry.translations.size > 1) ({ dismiss -> EntryLanguagesSection(entry, b.source, comic = true, dismiss, open) }) else null`.
     - Everything else unchanged.
   - **`EpisodeRow(b, st, entry, open)`:** the same pattern (meta keeps the entry label first, `comic = false`).
   - A single-translation entry must render exactly as today: same meta, one flag, no section.
5. **`SeriesScreen.kt`.** Line ~237: `ChapterSelectionBar(body.words, shelfState.selectedEntries, ...)`. Change nothing else there.
6. **`LangRowsTest` (new, `sharedUI/src/jvmTest/kotlin`, `@OptIn(ExperimentalTestApi::class)`).**
   - Setup: build the library like `LanguageFlagTest.aChapterRowShowsItsFlagAndGroup`, with `testLibrary(testDatabase())`, `installUnsigned` of a JS fake and `lib.set(ReadingLanguagesPref, "pt,en,ja")`, then `TestHost(lib, shell = testShell()) { SeriesScreen(lib, SeriesRoute("c.ext", "m"), onBack = {}) }` at `runDesktopComposeUiTest(420, 2000)`.
   - Fake: one series of type `comic` with two source sections, so pages are not walked. `v1` returns, on its first page, `c1-ja` (ja), `c1-en` (en, group "EN Scans"), `c1-pt` (pt-BR, group "Scans BR"), `c1-ko` (ko) and `c2-ja`, with `nextCursor`. The second page returns `c2-en`. Every item has title "Ch 01" or "Ch 02" and `entry { sectionId: "v1", section: 1, number: n }`. `v2` has one chapter. Add `ko` to the reading pref for this fixture (`"pt,en,ja,ko"`), so it is not filtered and chapter 1 has 4 languages (3 flags plus "+1").
   - Tests:
     - `oneRowPerChapterWithEveryFlag`: exactly one merged node with `hasContentDescription("Ch 01", substring = true)`. Its description contains "Portuguese (Brazil)" (the shown translation) and "English" (from the flag strip). `entry-flags-more` exists (unmerged tree) with text "+1".
     - `aLaterPageJoinsTheRow`: scroll to the end so the footer pulls page 2 (or wait for it). Then still one "Ch 02" node, and its description contains "English".
     - `theMenuListsEveryTranslation`: click the overflow button of the "Ch 01" row (`hasContentDescription("More")` inside that row, `useUnmergedTree` if needed). The "Languages" heading shows, with `entry-language-c1-pt`, `-c1-en`, `-c1-ja` and `-c1-ko`, and "English · EN Scans" is shown.
     - `aSingleTranslationLooksAsBefore`: the `v2` chapter row has no `entry-flags` and its menu has no "Languages".
     - `selectingARowSelectsEveryTranslation`: long-click the "Ch 01" row and wait for "1 selected". Then "Move to volume" → "New volume" → type a title → Save, as in `ComicOwnVolumesTest.movingFromABlockToANewVolumeCreatesAnOwnVolumeHoldingTheSelection`. Assert `runBlocking { lib.customVolumes("c.ext", "m").first() }.single().itemIds` contains all four `c1-*` ids.
   - Assert right after `setContent` and `waitForIdle()` where Room is the only source. Waits for the JS source's first load use `waitUntilAtLeastOneExists(..., 10_000)` with a `why:` comment, as the existing tests do. Use no mocks.
7. Run `./gradlew spotlessApply`. Commit per step, for example:
   - `feat(series): item menu takes a section of rows`
   - `feat(series): one row per chapter with every language's flag`
   - `test(series): one row per entry`

   The last commit's message body ends with `Closes #388`.

## Acceptance
```sh
./gradlew :sharedUI:jvmTest --tests '*LangRowsTest' --tests '*ComicOwnVolumesTest' --tests '*SeasonShelfTest' --tests '*LanguageFlagTest' --tests '*ItemMenuTest' --tests '*MediaSemanticsTest' --tests '*StringResourcesTest' --tests '*SeriesLanguagesTest'
./gradlew :testing:jvmTest --tests '*ArchitectureTest'
./gradlew spotlessCheck
./gradlew :sharedUI:detektMainJvm :sharedUI:detektTestJvm
./gradlew :sharedUI:lintAndroidMain
grep -q 'langrows_languages' sharedUI/src/commonMain/composeResources/values-pt/strings_langrows.xml
grep -q 'langrows_languages' sharedUI/src/commonMain/composeResources/values-zh/strings_langrows.xml
grep -q 'v.entries' sharedUI/src/commonMain/kotlin/SeriesShelf.kt
grep -q 'selectedEntries' sharedUI/src/commonMain/kotlin/SeriesScreen.kt
git diff --quiet origin/feat/430-lang-rows -- docs/adr/README.md
```

## Risks
- **Gesture.** On the series page (`selectable = true`), long-press and right-click start a selection, so there the Languages section is reached through the row's overflow button. This plan does not change that rule. If the orchestrator wants right-click to open the menu on multi-language rows while selecting stays on long-press, that is a separate decision.
- **Semantics merge.** The row's `mediaSemantics` merges descendants, so the flag strip's `contentDescription` is appended to the row's. If a test cannot see it, check the merged tree, not `useUnmergedTree`, and do not put the strip inside a `clearAndSetSemantics` node (`channelClick` is on the meta text only).
- **Paging footer.** Keying the paging `DisposableEffect` on `v.entries.size` would stall paging when a page only adds translations. Keep `v.chapters.size`.
- **Detekt Compose rules** (ADR 0108): the new composables take `modifier: Modifier = Modifier` only where they emit a root layout. Do not reuse a content slot (`ContentSlotReused`). `menuSection` is invoked once per menu.
- **Android Lint.** Unused strings, and missing pt or zh translations, fail `lintAndroidMain`.
- **ItemMenu layout.** `ItemMenu` is shared by every screen. The default `null` must change nothing, which `ItemMenuTest` and `MediaSemanticsTest` cover.
- **Ownership.** Only this plan touches sharedUI in this wave; no siblings.
