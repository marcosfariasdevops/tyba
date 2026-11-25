---
id: 001.1
title: Build pattern alignment - ADRs for the deliberate deviations, explicit API, previews, hygiene
wave: 001
depends_on: []
---

## Goal
Close the four open items of the KMP/Compose Multiplatform audit of 2026-11-23 without changing behaviour: record with ADRs the three deviations tyba keeps on purpose (JVM-only shared modules, flat source dirs, no DI), enforce the explicit-API style the repo already writes by hand, add the Compose previews the shared UI never had, and clean the leftovers of the `:android`/`:desktop` rename.

Context: [ADR 0064](../../adr/0064-kmp-recommended-module-layout.md) already made the module layout follow the [recommended KMP structure](https://kotlinlang.org/docs/multiplatform/multiplatform-project-recommended-structure.html) (#137). The audit found the layout right and flagged what is left: `java.*` in `commonMain` of `:core` (43 files) and `:ui` (13), source dirs that omit the package prefix, Koin listed in [ADR 0001](../../adr/0001-stack.md) but absent from the build, no `@Preview`, no `explicitApi()`, and stale build output under `android/`.

## Scope
In: three new ADRs, `explicitApi()` on `:extension-api` and `:core`, the `expect object LocalAppLocale` removal, Compose previews, one small `App` parameter consolidation, housekeeping.
Not in: moving `java.*` out of `commonMain`, renaming modules or variables, moving UI tests to `commonTest`, changing `:testing` dependencies, `targetSdk`, the Material 3 alpha line. Each has a reason under "Out of scope".

## Decisions (do not reopen)
| Item | Decision | Where |
|---|---|---|
| `java.*` in shared `commonMain` | keep; the shared modules are JVM + Android by design, recorded in an ADR | ADR 0076 |
| source dirs without the package prefix | keep; recorded in an ADR, new files follow it | ADR 0077 |
| Koin in ADR 0001 | supersede with "no DI framework", `Library` passed down | ADR 0078 |
| explicit API | enforce with `explicitApi()` in `:extension-api` and `:core`; measured cost is 5 + 1 error | Step 4 |

## Files
- `docs/adr/0076-shared-modules-are-jvm-and-android.md` (new)
- `docs/adr/0077-source-dirs-omit-the-package-prefix.md` (new)
- `docs/adr/0078-no-di-framework-the-library-is-passed-down.md` (new)
- `extension-api/build.gradle.kts`, `extension-api/src/commonMain/kotlin/Api.kt`
- `core/build.gradle.kts`, `core/src/commonMain/kotlin/sync/SyncService.kt`
- `ui/src/commonMain/kotlin/Language.kt`, `ui/src/jvmMain/kotlin/Language.jvm.kt`, `ui/src/androidMain/kotlin/Language.android.kt`
- `ui/build.gradle.kts`, `ui/src/commonMain/kotlin/Previews.kt` (new)
- `ui/src/commonMain/kotlin/App.kt`, `ui/src/commonMain/kotlin/DesktopShell.kt`
- `desktopApp/src/main/kotlin/Main.kt`, `desktopApp/src/test/kotlin/shots/UiShots.kt`, `desktopApp/src/test/kotlin/verify/Journey.kt`, `ui/src/jvmTest/kotlin/PlayerSnackbarTest.kt`
- `gradle/libs.versions.toml`

## Steps

Run every gradle command as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit after each step, conventional-commit style as the log uses it (`docs(adr):`, `build(api):`, `refactor(ui):`). Do not reformat files, do not reorder imports, and never `git add .` while `spikes/comic-reader/` is untracked (another agent's work): add exact paths.

### 0. Branch and baseline
Branch `feat/143-kmp-build-alignment` is already checked out (worktree `../tyba.worktrees/feat-143-kmp-alignment`). Then confirm the tree is green before touching anything:
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew \
  :core:compileKotlinJvm :ui:compileKotlinJvm :desktopApp:compileKotlin \
  :core:compileAndroidMain :ui:compileAndroidMain :androidApp:compileDebugKotlin
```
Expected: `BUILD SUCCESSFUL` (verified on 2026-11-23, 50 s + 37 s). If it fails, stop and report; nothing here is meant to fix a red baseline.

### 1. ADR 0076 - shared modules are JVM and Android
Create `docs/adr/0076-shared-modules-are-jvm-and-android.md`:
```md
# 0076: The shared modules target the JVM and Android only

Status: accepted, 2026-11-23. Revisits the portability assumption of ADR 0064.

## Context
The recommended KMP structure treats a shared module as platform-agnostic. `:core` and `:ui` are not: `commonMain` reads files, opens sockets, formats `Instant` and signs with cryptography through the JDK - in `:core`, 43 files import `java.*` (39 `java.io`, 33 `java.net`, 28 `java.time`, 24 `java.security` imports); in `:ui`, 13 files do. Both targets are JVM-based (`jvm()` and the Android target), so the gate is green and nothing forces the issue today.

## Decision
- `:core` and `:ui` are multiplatform in layout, not in API surface: `commonMain` may use the JDK APIs that Android also ships, `java.io.File` included.
- The targets stay `jvm()` and Android. A non-JVM target (iOS, native, wasm) is its own change, and it moves the JDK-backed code behind `expect`/`actual` or an intermediate source set first.
- The PRD keeps iOS, Windows and macOS out of v1.

## Alternatives
- **Move every `java.*` use behind `expect`/`actual` now.** 43 files of `:core` plus 13 of `:ui`, for a target no plan needs, and every call site becomes an interface hop.
- **An intermediate `jvmSharedMain` source set.** States the truth in the build, but with two JVM targets it holds exactly what `commonMain` holds: one more source set and no check.

## Consequences
- Shared code uses the JDK freely; portability would be a refactor, not a style rule.
- Adding a native or web target needs an ADR that revisits this one.
```
Commit: `docs(adr): shared modules are JVM and Android only`.

### 2. ADR 0077 - source dirs omit the package prefix
Create `docs/adr/0077-source-dirs-omit-the-package-prefix.md`:
```md
# 0077: Source directories omit the package prefix

Status: accepted, 2026-11-23.

## Context
Kotlin does not tie a file's directory to its package, and the KMP wizard writes the full path. Tyba keeps only the package's tail: `core/src/commonMain/kotlin/library/Database.kt` declares `io.gitlab.marcosfariasdev.tyba.core.library`, and `ui/src/commonMain/kotlin/player/PlayerScreen.kt` declares `io.gitlab.marcosfariasdev.tyba.ui.player`. Every module follows this, entry points included.

## Decision
- A source file's directory is its package relative to the module's base package (`io.gitlab.marcosfariasdev.tyba.<module>` for the shared modules, `io.gitlab.marcosfariasdev.tyba` for `:androidApp`, `...tyba.desktop` for `:desktopApp`).
- New files create the subpackage directory only (`player/`, `library/`), never the full `io/gitlab/...` chain.

## Alternatives
- **Mirror the full package path.** A mechanical `git mv` of ~600 files, and a diff that touches every path named in docs and plans, for no compile-time or runtime difference.

## Consequences
- The IDE's new-package and jump-to-directory helpers do not line up with the package; navigation goes through the declaration or the file name.
- Tools that infer a package from the path see a shorter path. Nothing in the build relies on that inference; KSP and Room read declarations, and Compose resources live under `composeResources/`, untouched by this rule.
```
Commit: `docs(adr): source dirs omit the package prefix`.

### 3. ADR 0078 - no DI framework
Create `docs/adr/0078-no-di-framework-the-library-is-passed-down.md`:
```md
# 0078: No dependency-injection framework; the Library is passed down

Status: accepted, 2026-11-23. Supersedes the Koin bullet of ADR 0001.

## Context
ADR 0001 listed Koin. It was never added: the plan that first wired the database chose to pass `Library` down (docs/features/library/002-ui-shell.md), and every screen since takes it as a parameter. What the platform must provide (player engine, camera scanner, OS auth, background reach) is an interface built in the entry point (`MainActivity`, `Main.kt`) and handed to `App` beside the `Library`.

## Decision
- No DI container. Entry points build the graph once; `App`, its screens and the platform interfaces take what they need as parameters or, for the whole tree, through a `CompositionLocal` (`LocalPlayerUi`, `LocalDesktop`).
- Tests build the same graph with `testLibrary(...)` / `AppFixture` from `:testing`.

## Alternatives
- **Add Koin now.** A service locator over a graph of one `Library`, with runtime resolution the compiler cannot check, plus a dependency to keep current.

## Consequences
- `App` carries the union of what the entry points can provide (12 parameters today); defaults keep tests and the two entry points calling it.
- What a screen uses is in its signature, not in a module-level graph.
```
Commit: `docs(adr): no DI framework, the Library is passed down`.

### 4. Enforce the explicit API style
1. `extension-api/build.gradle.kts`, inside `kotlin {`:
```kotlin
    // why: the extension contract is what third-party code compiles against (ADR 0002), so the style the guide only asks for is a build rule here
    explicitApi()
```
2. `./gradlew :extension-api:compileKotlinJvm` fails on 5 `override val descriptor` without a type - `Api.kt` lines 90, 101, 137, 374, 413 (the serializers of `ContentType`, `PartsKind`, `ItemKind`, `UrlKind`, `CommentPosition`). Add `: SerialDescriptor` to each and the import `kotlinx.serialization.descriptors.SerialDescriptor`. Nothing else changes.
3. Same in `core/build.gradle.kts`. Use the comment `// why: :core is the shared library every module compiles against, so public is a rule and not a convention`. `:core:compileKotlinJvm` fails on one site: `core/src/commonMain/kotlin/sync/SyncService.kt:111`, `fun stateOf(peer: PeerOverview): PeerState` inside a public class - add `public`.
4. Do not enable it on `:testing` (test fixtures), `:ui` (internal UI), `:harness`, `:androidApp`, `:desktopApp`.

Verify:
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew \
  :extension-api:compileKotlinJvm :extension-api:compileAndroidMain \
  :core:compileKotlinJvm :core:compileAndroidMain
```
Commit: `chore(build): explicit API mode for :core and :extension-api`.

### 5. Drop the `expect object` for the app locale
`LocalAppLocale` is the only `expect`/`actual` **class** in the tree; it makes the build print the "expect/actual classes are in Beta" warning (KT-61573) on every compile. Replace the object with a function - same code, no Beta warning, no compiler flag:
1. `ui/src/commonMain/kotlin/Language.kt:52`: replace the `internal expect object LocalAppLocale { @Composable infix fun provides(tag: String?): ProvidedValue<*> }` with
```kotlin
@Composable
internal expect fun appLocale(tag: String?): ProvidedValue<*>
```
and the single call site at line 64, `CompositionLocalProvider(LocalAppLocale provides tag)`, with `CompositionLocalProvider(appLocale(tag))`.
2. `ui/src/jvmMain/kotlin/Language.jvm.kt` and `ui/src/androidMain/kotlin/Language.android.kt`: turn each object into `@Composable internal actual fun appLocale(tag: String?): ProvidedValue<*>` with the same body. Keep the object's `private val system = Locale.getDefault()` captured once, as a file-level `private val systemLocale = Locale.getDefault()` (both files read it the same way today, so the behaviour does not change); in the jvm file, the `staticCompositionLocalOf { system.toLanguageTag() }` becomes a file-level `private val appLocaleLocal` next to it.

Verify: the build no longer prints the KT-61573 warning, and `:ui:jvmTest` is green.
Commit: `refactor(ui): app locale as an expect function, not an expect object`.

### 6. Compose previews for the shared UI
1. `ui/build.gradle.kts` `commonMain.dependencies`: add, after `compose.components.resources`,
```kotlin
            // why: @Preview in commonMain, rendered by the IDE from the jvm target
            implementation(compose.components.uiToolingPreview)
```
2. New `ui/src/commonMain/kotlin/Previews.kt` (flat dir per ADR 0077), same package `io.gitlab.marcosfariasdev.tyba.ui`, with two previews that take no `Library` and touch no `CompositionLocal` without a default - `PostCard` and `ConfirmDialog` do **not** qualify (`LocalPlayerUi`, dialogs):
```kotlin
package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

@Preview
@Composable
private fun EmptyStatePreview() = TybaTheme {
    Surface {
        EmptyState(Icons.Outlined.SearchOff, stringResource(Res.string.channel_tab_empty))
    }
}

@Preview
@Composable
private fun RowsPreview() = TybaTheme(colors = TybaLight) {
    Surface {
        Column(Modifier.padding(16.dp)) {
            Avatar("Tyba")
            SkeletonCard()
        }
    }
}
```
No literal user-visible text: both strings come from `Res`, as PRD asks, and previews are not API (`private`). If the IDE cannot resolve `@Preview` from `uiToolingPreview`, stop and report instead of moving previews into a platform source set.
Commit: `chore(ui): previews for the shared components`.

### 7. One parameter for the desktop capabilities (guarded)
Today `App` takes `desktop: Boolean`, `window`, `tray`, `openFeed`, `openDevices` - five flags of the same fact. Collapse them into one nullable object; presence means desktop, which is what `LocalDesktop` needs:
1. In `ui/src/commonMain/kotlin/DesktopShell.kt`, next to `WindowControls`:
```kotlin
/** What only a desktop entry point can provide; null on Android. */
data class DesktopUi(
    val window: WindowControls? = null,
    val tray: Boolean = false,
    val openFeed: Flow<Unit> = emptyFlow(),
    val openDevices: Flow<DevicesRequest> = emptyFlow(),
)
```
(`DevicesRequest` lives in `TrayDevices.kt`, same package; add the `kotlinx.coroutines.flow.Flow` / `emptyFlow` imports if the file has none.)
2. `App.kt:176`: `desktop: DesktopUi? = null` replaces the five parameters. Inside: `if (desktop != null) PipOverlay(player, desktop.window)`, `LocalDesktop provides (desktop != null)`, `LocalTray provides (desktop?.tray == true)`, `LocalWindowControls provides desktop?.window`, `LaunchedEffect(desktop) { desktop?.openFeed?.collect { navigator.showFeed() } }` and the same for `openDevices`. Keep every other parameter and default as is.
3. Call sites, all four: `desktopApp/src/main/kotlin/Main.kt:190` → `desktop = DesktopUi(window = controls, tray = shown.trayAvailable, openFeed = feedRequests, openDevices = devicesRequests)`; `ui/src/jvmTest/kotlin/PlayerSnackbarTest.kt:23` → `desktop = DesktopUi()`; `desktopApp/src/test/kotlin/shots/UiShots.kt:177` → `desktop = if (sizeName == "desktop") DesktopUi() else null`; `desktopApp/src/test/kotlin/verify/Journey.kt:131` → `desktop = if (size.desktop) DesktopUi() else null`.

Guard: if this needs edits beyond the four call sites and the lines named above, revert the step and note in ADR 0078 that `App` keeps the boolean. `scripts/check.sh` does not run the shots (`tasks.test` excludes them), so compile the tests:
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileTestKotlinJvm :desktopApp:compileTestKotlin :androidApp:compileDebugKotlin
```
Commit: `refactor(ui): one object for the desktop capabilities`.

### 8. Housekeeping
1. Delete the leftover of the renamed module. `android/` is untracked and holds only ignored `build/` output from before the rename in ADR 0064. Confirm `git ls-files android` prints nothing, then `rm -rf android`, and verify `test ! -d android`. Nothing to commit.
2. `gradle/libs.versions.toml`: `navigationevent-compose` carries an inline version (`version = "1.1.0"`). Add `navigationevent = "1.1.0"` to `[versions]` and use `version.ref = "navigationevent"`.
3. Configuration cache, diagnose only: `./gradlew :core:compileKotlinJvm --configuration-cache`. If it succeeds, add `org.gradle.configuration-cache=true` to `gradle.properties` and rerun the acceptance with the cache on; if it reports problems from our scripts, leave it off and report the problems instead of fighting them.
Commit: `chore: drop the stale android module dir and inline version`.

### 9. Final gate and finish
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew \
  :extension-api:compileKotlinJvm :extension-api:compileAndroidMain \
  :core:compileKotlinJvm :core:compileAndroidMain \
  :ui:compileKotlinJvm :ui:compileAndroidMain \
  :desktopApp:compileKotlin :androidApp:compileDebugKotlin \
  :ui:compileTestKotlinJvm :desktopApp:compileTestKotlin
./scripts/check.sh
```
`mst finish refactor/kmp-alignment`, then report per step: commit hash, files, and the check result.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew clean check   # full unit tests + lint
grep -c 'explicitApi()' core/build.gradle.kts extension-api/build.gradle.kts        # 1 1
grep -rn 'LocalAppLocale' ui/src | wc -l                                            # 0
grep -rn '@Preview' ui/src/commonMain | wc -l                                       # 2
test ! -d android
grep -c 'navigationevent = ' gradle/libs.versions.toml                              # 1
```
No existing test changes behaviour; the only test edits are the four `desktop = DesktopUi(...)` call sites. `:core:jvmTest` including `PrefTest.noFunctionOnlyForwardsToAPublicPref` stays green (no `Pref` touched).

## Risks
- **`explicitApi()` on `:core` may surface a second wave** on the Android compile or the metadata commonization. Cost was measured at 1 error for `:core` and 5 for `:extension-api` on the JVM compile; if the Android compile surfaces more, fix visibility and return types only - never rename members, which would break `:ui`, the harness and the extension contract.
- **The `DesktopUi` step is the only one that touches the app shell.** `UiShots` and `Journey` are outside `check`; a broken call site would only show when someone renders a shot. The compile-only verification above is the minimum; running `./gradlew :desktopApp:shots -Pshots=feed-*` (scripts/shots.sh) is optional evidence.
- **Previews must stay dependency-free.** A preview that reaches `LocalPlayerUi`, `LocalUriHandler`, `LocalLibrary` with no default crashes the preview panel; that is why the list is `EmptyState`/`SectionHeader`/`Avatar`/`SkeletonCard` and not the card components.
- **ADR numbers**: another branch may add 0076 meanwhile. Before writing, `ls docs/adr | tail -3`; use the next free three numbers and keep the cross-links consistent.
- **Do not touch**: `.claude/worktrees/**` (stale checkouts), `docs/features/**` older plans (they keep the old `:android`/`:desktop` names on purpose, ADR 0064), `ARCHITECTURE.md` / `STATE.md` mstack blocks (generated), `spikes/` (including the untracked `spikes/comic-reader/`).

## Out of scope
- **Moving `java.*` out of `commonMain`**: 56 files, JDK types across the models, the network layer and the extension host; ADR 0076 says when it happens.
- **Renaming `:core`/`:ui` to `sharedLogic`/`sharedUI`**: ADR 0064 decided to keep the names.
- **Moving the UI tests from `jvmTest` to `commonTest`**: 15 files call `runDesktopComposeUiTest` and the rest need `TestHost` over an in-memory Room database; there is no Android unit-test target, so the move buys nothing today.
- **`:testing` `api(kotlin-test)`**: required, not a leak - `EngineContract` is a public abstract class whose members carry `@Test`. `coroutines-test` stays too: consumers write `runTest` themselves.
- **`targetSdk 36` with `compileSdk 37`**: deliberate; 37 brings the local-network permission (STATE.md, device sync).
- **Material 3 `1.12.0-alpha03`**: deliberate, Material 3 Expressive (libs.versions.toml `why`).
- **Adding iOS/wasm targets**: PRD, out of v1.
