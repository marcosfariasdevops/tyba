---
id: 003.2
title: "LinkedTextTest: wait for the link dialog on a cold JVM"
wave: 003
depends_on: []
---

## Goal
Issue #384. `LinkedTextTest.anUnclaimedLinkAsksAndCanTrustTheDomain` failed locally when run alone with `--rerun` (it could not find the node with `Res.string.link_dont_ask` for "elsewhere.test"), and passed in CI. The cause is the test environment, not `LinkedText` (grill decision 5): the dialog only appears after the link resolver gives up, and on a cold JVM that takes the full wall-clock cap. Commit `18d1f2a6` ("test(ui): wait for the link dialog before clicking in LinkedTextTest", `Refs #384`, already in this branch) added the wait. This plan verifies that the fix holds in the worst case (the test alone, in a fresh JVM), records the real cause in the test's comment, and closes the issue. `LinkedText` behaviour does not change.

## Scope
In: `LinkedTextTest.kt` comments (and, only if the verification below still fails, the waits).
Not in: `LinkedText.kt`, `LinkResolver` (`Links.kt`), the 3 s cap `LINK_RESOLVE_MILLIS`, the `sharedUI` Gradle config, locale or font pinning (not the cause, see below).

## Files
- `sharedUI/src/jvmTest/kotlin/LinkedTextTest.kt`

## Steps
Rules for every step:
- Work only in the worktree and branch the batch gave you; never switch branches or merge.
- Commit after each step. End every commit message with `Refs #384`, except the last commit of this plan, which ends with `Closes #384`.
- Before each commit run `tyba-gradle spotlessApply` (the gate holds every touched Kotlin file to ktlint).
- Comments: KDoc on new declarations; an inline comment only as `// why: <reason>` when the reason is not obvious. No commented-out code, no TODOs.
- Strings: this plan adds none.
- Settings are read and written with `pref`, `set` or `rememberPref` on a `Pref`; never add a function that only forwards to a public Pref (`ArchitectureTest.noFunctionOnlyForwardsToAPublicPref`).
- Do not edit STATE.md, CHANGELOG.md, ARCHITECTURE.md or anything in `docs/features/`.
- Run Gradle only as `tyba-gradle <args>` (a wrapper that takes the lock), with targeted tasks; never `./gradlew`, never the full `check`.

### Where things are today (verified)
- `sharedUI/src/jvmTest/kotlin/LinkedTextTest.kt`, class `LinkedTextTest` (after `FindLinksTest`). Helpers: `s(r, vararg a) = runBlocking { getString(r, *a) }`; `library()` installs an unsigned extension "c.ext" (domain `claims.test`, `resolveUrl` claims `claims.test/c/<id>` and `/v/<id>`); `awaitText(text) = waitUntil(timeoutMillis = 15_000) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }` with the comment `// why: a click resolves the link through the extension's QuickJS runtime, which waitForIdle does not wait for (#384)`; `show(lib, text, uris, opened)` sets `TestHost(lib, shell = testShell(openChannel = ...)) { CompositionLocalProvider(LocalUriHandler provides uris) { LinkedText(text, LinkContext(null)) } }`.
- The test as it stands (lines ~118-131): click the link text, `awaitText(s(Res.string.link_dont_ask, "elsewhere.test"))`, click that checkbox row, click `link_open`, assert `uris.opened == listOf(url)`, click the link again, `waitUntil(15_000) { uris.opened.size == 2 }`, assert the dialog title is gone. `cancelOpensNothing` also awaits `common_cancel`. Before `18d1f2a6` the two awaits were missing and the clicks ran straight after `performClick`.
- `LinkedText.kt` `open(url)`: `scope.launch { when (val r = player.links.resolve(url, context)) { Claimed -> ...; Failed -> notices...; Unclaimed -> if (library.isTrustedLink(url)) openOutside(url) else confirming = url } }`. The `ExternalLinkDialog` (with the `link_dont_ask` row via `stringResource(Res.string.link_dont_ask, domain)`, `domain = linkDomain(url)` = "elsewhere.test" for `www.elsewhere.test`) is composed only once `confirming` is set.
- `sharedLogic/.../library/Links.kt` `LinkResolver.resolve`: `withContext(library.defaultDispatcher) { withTimeoutOrNull(limitMillis) { lookup.await() } }` with `LINK_RESOLVE_MILLIS = 3_000` (wall-clock, also under a test's virtual clock). `lookup` starts the installed extension's QuickJS runtime (`callSourceOrNull`) to ask `resolveUrl`. A cold JVM (first QuickJS start, class loading) can take up to the whole 3 s; at the cap the result is `Unclaimed` and the dialog shows.
- Environment: `sharedUI/build.gradle.kts` pins locale, zone and fonts only for the screenshot tasks (`jvmArgs("-Duser.timezone=UTC", "-Duser.language=en", ...)`, `FONTCONFIG_FILE`, lines ~84-89), not for `jvmTest`. That is not the cause: the test and the UI both resolve `link_dont_ask` through the same default locale (`getString` in the test, `stringResource` in the UI), strings exist in en, pt and zh with the same `%1$s` placeholder (`strings_links.xml`), and the failing text was looked up by exact string from the same resource. Font does not matter to semantics text.
- Observation (run once on this branch, 2026-11-29, `tyba-gradle :sharedUI:jvmTest --tests '*LinkedTextTest*' --rerun`, build 1m22s): all four tests pass; `anUnclaimedLinkAsksAndCanTrustTheDomain` took 3.6 s, the other three 0.06-0.7 s. The 3.6 s is the cold start plus the 3 s resolver cap, which is why a click-then-immediately-look test failed when it ran first in a fresh JVM (run alone) and passed in CI, where earlier tests in the same JVM had already warmed QuickJS and the resolver answered in milliseconds.

Root cause: a timing dependency, not locale or fonts. `waitForIdle()` (inside `performClick` and the node lookups) does not wait for work on `library.defaultDispatcher` and QuickJS, so the dialog was not composed yet when `onNodeWithText` ran; only a cold JVM makes the gap long enough to lose the race. The fix is the `waitUntil` already present.

### 1. Verify the worst case (no code change yet)
Run each of these and note the result in the commit body:
- `tyba-gradle :sharedUI:jvmTest --tests '*LinkedTextTest*' --rerun` (whole class, cold JVM).
- `tyba-gradle :sharedUI:jvmTest --tests '*LinkedTextTest.anUnclaimedLinkAsksAndCanTrustTheDomain' --rerun` (the test alone: the exact failing scenario of the issue).
- `tyba-gradle :sharedUI:jvmTest --tests '*LinkedTextTest.cancelOpensNothing' --rerun` (the other test that waits for the dialog, alone).
If all three pass, go to step 2. If one still fails, read the failure in `sharedUI/build/reports/tests/jvmTest` and fix the test only: wait on the exact node the next line uses, keep `timeoutMillis` at least 5 s above `LINK_RESOLVE_MILLIS` (15 s today), and add no `Thread.sleep`. Do not touch `LinkedText.kt` or `Links.kt`.

### 2. Record the cause in the test
Replace the comment above `awaitText` with the real reason, e.g.:
`// why: the dialog is composed only after LinkResolver answers, which on a cold JVM (the test run alone) takes up to LINK_RESOLVE_MILLIS (3 s) of wall-clock time; waitForIdle does not wait for it (#384)`
Keep the 15 s timeout (5x the resolver cap, so a slow runner does not flake). Nothing else changes.
Run the three commands of step 1 again and `tyba-gradle spotlessApply`.
Commit `test(ui): say why LinkedTextTest waits for the link dialog` with a body noting the three runs and `Closes #384` as the last line of the message (this is the only commit of the plan, so it ends with `Closes #384`).

## Acceptance
```sh
tyba-gradle :sharedUI:jvmTest --tests '*LinkedTextTest*' --rerun
tyba-gradle :sharedUI:jvmTest --tests '*LinkedTextTest.anUnclaimedLinkAsksAndCanTrustTheDomain' --rerun
tyba-gradle :sharedUI:jvmTest --tests '*FindLinksTest*' --tests '*StringResourcesTest*'
```

## Risks
- The fix (`18d1f2a6`) was already on `dev` before this plan, so this plan may end as a comment change plus the closing commit; that is intended: the issue stays open until the verification is recorded.
- A runner much slower than the one measured could still exceed 15 s; unlikely (the resolver caps itself at 3 s), and the fix then is a larger timeout, not a behaviour change.
- The 3.6 s first-test cost comes from the extension's QuickJS start; moving it out of the assertion path (warming the runtime in `library()`) would hide the race instead of waiting for it, so it is not done.
