---
id: 002.1
title: Refresh and categorize writes never poison later rounds (findings 1, 2)
wave: 002
depends_on: []
---

## Goal
Issue #198, findings 1 and 2. A refresh round must never fail forever because of one bad batch:
1. A stored smart-playlist rule whose regex is invalid (it can arrive by restore or device sync, which skip `SmartRules.validate()`) makes `SmartMatcher` throw inside `storeFeed`; `RefreshWrites` keeps its buffer after the exception, so every later write of the round, and every later round, fails.
2. A subscription removed while its fetched items sit in the `RefreshWrites` buffer (or its filing sits in the `CategoryWrites` buffer of auto-grouping) fails the foreign key of `feed_items` (or `group_members`), rolls back the batch, and the buffer is retried forever.

## Scope
In:
- `SmartMatcher` (`library/SmartPlaylists.kt`): an invalid regex condition matches nothing (whatever its `negate`), so the playlist collects nothing; the same rule as `GroupRule` in `Groups.kt` (`regexOrNull`, `pattern?.containsMatchIn(value) == true`). Restore and sync keep the stored rule as is; no validation error at restore. `SmartRules.validate()` keeps refusing invalid regexes for the editor.
- `RefreshWrites` (`library/Refresh.kt`): before each write, drop buffered items whose subscription no longer exists; empty the buffers after every write attempt (success or failure) so one failure never repeats.
- `CategoryWrites` (`library/AutoCategory.kt`): inside the flush transaction, skip filings of subscriptions that no longer exist; empty the buffers after every attempt.
Not in: `FeedStore.kt` (`storeFeed` keeps its signature), the smart-playlist editor/UI, sync or restore code, `Groups.kt`.

## Files
- `core/src/commonMain/kotlin/library/SmartPlaylists.kt`
- `core/src/commonMain/kotlin/library/Refresh.kt`
- `core/src/commonMain/kotlin/library/AutoCategory.kt`
- `core/src/commonTest/kotlin/library/SmartPlaylistsTest.kt`
- `core/src/commonTest/kotlin/library/RefreshTest.kt`
- `core/src/commonTest/kotlin/library/AutoCategoryTest.kt`

## Steps
Ground rules (every step):
- Work only in your feature worktree. Read `AGENTS.md` first. Never add source or scraping code (ADR 0003).
- Gradle is shared with parallel agents: always run it as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew ...` (worktrees have no `local.properties`). Never run `./gradlew --stop` or kill Kotlin daemons: other agents use them.
- Tests first: write the test, run it and see it fail for the reason the finding names, then fix. Tests use real in-memory libraries (`testLibrary()`, the `:testing` module) and hand-written fakes like the neighbouring tests; no mocking libraries (`mstack check` runs `no-mocks`).
- Comments: only `// why: ...` comments, KDoc on public items; no other comments. `:core` uses explicit API mode (`public`/`internal` on every declaration).
- Settings only through `pref`/`prefValue`/`set` on a `Pref`; never a function that only forwards to a public `Pref`.
- Commit per step with Conventional Commits (`fix(<area>): ...`), and end every commit message with a line `Refs #198` (your branch name may not carry the issue number, so the hook will not add it). Run `mstack check` before each commit.

Context: package `io.gitlab.marcosfariasdev.tyba.core.library`. Read `FeedStore.kt` (`storeFeed`: one immediate transaction that upserts items, runs `collectSmart`, upload gaps, rematch, then `alongside`), `SmartPlaylists.kt` (`SmartRules`, `SmartMatcher`, `collectSmart`), `Refresh.kt` (`RefreshWrites`, lines ~39-70), `AutoCategory.kt` (`CategoryWrites`, `fileNow`), `Groups.kt` (`regexOrNull`), `Entities.kt` (`FeedItem` has a FK to `subscriptions`, `GroupMember` too).

1. Finding 1, test first. In `SmartPlaylistsTest.kt` add a test: a library with one subscription; insert a smart playlist straight through the DAO, bypassing `validate()` (`lib.db.playlists().insert(Playlist(name = "Bad", createdAtMillis = 0, rules = SmartRules(title = listOf(TitleCondition(TitleOp.REGEX, "(")))))`), and a valid smart playlist (e.g. CONTAINS "a") created with `createSmartPlaylist`; then `lib.storeFeed(listOf(<feed item titled "a">))` must not throw, the valid playlist holds the item and the bad one holds nothing. Also assert `SmartRules(title = listOf(TitleCondition(TitleOp.REGEX, "(", negate = true))).matcher().matches(...)` is false. Run it: it fails with `PatternSyntaxException`.
   Fix: in `SmartMatcher`, compile REGEX conditions with `try { Regex(c.text, RegexOption.IGNORE_CASE) } catch (e: IllegalArgumentException) { null }`; a null regex gives a test that is always false and is not negated. Add a `// why:` line (a stored rule can come from restore or sync unvalidated; it matches nothing, like `GroupRule`). Update the KDoc of `SmartMatcher`/`SmartRules` to say so. Commit.
2. Finding 2 in refresh, test first. Make `RefreshWrites` `internal` (it stays file-level in `Refresh.kt`) so a test can drive it. In `RefreshTest.kt` add a test: `testLibrary()`, two subscriptions A and B upserted with `db.subscriptions().upsert`; `val w = RefreshWrites(lib)`; `w.add(A, listOf(itemOfA), null)`; `w.add(B, listOf(itemOfB), null)`; delete B (`db.subscriptions().delete(B.source, B.creatorId)`); `w.flush()` must not throw; A's item is in `db.feed()`, B's is not; A's `lastRefreshMillis` is set; a second `w.flush()` writes nothing and does not throw. (If `add` flushes early because the 1 s `FlushRule` elapsed, the test still holds: keep it fast.) Run it: it fails with a FOREIGN KEY constraint error.
   Fix in `RefreshWrites.write()`: read the existing subscription keys (`lib.db.subscriptions().list()`, which `write` already reads when its caches are empty; reuse that list) and keep only items whose `SubKey(source, creatorId)` exists; compute `fresh` from the kept items; wrap the store/record/announce part in `try { ... } finally { items.clear(); results.clear(); rule.flushed() }` with a `// why:` (a failed batch must not be retried by every later write). Results of a removed subscription are harmless (`setRefreshed` is an UPDATE) and may stay. Commit.
3. Finding 2 in auto-grouping, test first. Make `CategoryWrites` `internal`. In `AutoCategoryTest.kt` add a test: two subscriptions A, B; `val w = CategoryWrites(lib)`; `w.file(A, "Music")`; `w.file(B, "Music")`; delete B; `w.flush()` must not throw; A is a member of the "Music" category group (`db.groups().byAutoCategory("Music")` and its members), B is not; `w.filed == 1`; a second flush is a no-op. Run it: FOREIGN KEY failure.
   Fix in `CategoryWrites.flush()`: inside the transaction, skip a filing whose subscription is gone (`lib.db.subscriptions().get(sub.source, sub.creatorId) == null`); clear `categories` and `filings` and call `rule.flushed()` in a `finally` after the transaction, with a `// why:`. Commit.
4. Run the acceptance commands.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew -q :core:jvmTest --tests '*SmartPlaylistsTest*' --tests '*RefreshTest*' --tests '*AutoCategoryTest*' --tests '*FeedTest*' --tests '*SmartUpdatesTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew -q :core:compileAndroidMain
```

## Risks
- A subscription removed between the key read and the transaction still fails that one batch; the `finally` empties the buffer, so it never repeats. Acceptable (grill).
- Dropping a failed batch loses that batch's items until the next refresh; they are fetched again then.
- `RefreshWrites`/`CategoryWrites` become `internal` only for the tests; keep them file-level and undocumented beyond the existing `// why:`.
