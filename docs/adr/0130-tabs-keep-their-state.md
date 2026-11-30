# 0130: Top-level tabs keep their state while another tab shows

Status: accepted, 2026-11-30. Issues #433, #434.

## Context
Every top-level destination (Feed, Library, Browse, Settings) is a `composable` in one `NavHost`. A tab switch saves the outgoing entry's saveable state and disposes its composition, so each return composed the screen from scratch: one frame without a layout (the View density and Library's start section were Room flows collected with a null start), one frame of skeletons while the lists queried, then the screen, with every image request started again. On desktop this showed as a hitch before the new screen; on a low-end tablet (Galaxy Tab S6 Lite) as dropped frames on every switch. Scrolling added queries per card: each thumbnail built its own image-quality flow over several settings rows, and each card's two closed item menus read the item's actions.

## Decision
- Each top-level route gets a `TabMemory` (`sharedUI/src/commonMain/kotlin/TabMemory.kt`) that lives as long as the app's composition. `rememberRetained(slot, params, initial) { flow }` turns a flow into a `StateFlow` held in the tab's memory: back on the tab, the first frame has the last value. The flow stops 5 s after the tab is left (`WhileSubscribed`), and the last value stays. A slot asked for with other params replaces the old one and cancels it.
- The Feed's `FeedPager` lives in the Feed tab's memory and `pause()`s its query while the Feed is not composed, so a hidden Feed does not re-read on every write.
- Values that are settings read from the rows `prefState` keeps in memory, so they are right on the first frame: `densityState` (every screen's View layout), Library's start section, and the thumbnail quality (`thumbnailQuality`, `thumbnailQualityNow`).
- An item menu reads its actions only while it is open.
- Pushed pages (a channel, a series) keep nothing: outside a tab `rememberRetained` lasts as long as the composition, as `remember` did.

## Consequences
- A return to a tab within a few seconds shows its last state at once and refreshes in place; after longer it shows the last state, then the fresh query's result.
- The app holds the last lists of up to four tabs in memory (one Feed page set, one history query, the extension list and the like).
- A screen that wants its state kept across tab switches reads its flows through `rememberRetained` with a slot name unique within its tab; two screens of one tab with the same slot share one flow.
- `verify-tyba`'s `frames` and `fling` journey commands measure a switch and a scroll per frame (`.claude/skills/verify-tyba/journeys/perf-tabs-desktop.journey` and its phone twin); `TabSwitchBenchmark` does it on Android.

## Alternatives
- Keep every tab composed (a `Box` per tab outside the `NavHost`, or `movableContentOf`): no rebuild at all, but four screens' grids, images and effects stay alive and recompose behind the shown one, which costs most on the low-end device this is for, and it means leaving Navigation's back stack for the top level.
- A `ViewModel` per back-stack entry: Navigation keeps the store of a saved entry, but it ties the state to the entry's lifetime rules and adds the lifecycle-viewmodel dependency for what a map per tab does.
- Only caching the Room flows in `Library`: fixes the queries, not the null-start frames in composition or the Feed pager's rebuild.
