---
id: 002.6
title: UI shell - wire Library into the app, screen stubs for later waves
wave: 002
depends_on: [001.1]
---

## Goal
Open the `Library` on desktop and Android, pass it into `App`, and lay out the Feed, Library (Subscriptions | Groups tabs) and Settings screens as files with fixed signatures, so the UI plans in waves 3-4 each fill their own file without touching `App.kt`.

## Scope
In: `App.kt` signature and routing, desktop/Android entry points, new screen files (two real containers, five stubs), base strings.
Not in: any feature UI (stubs render nothing or the existing placeholder), Browse/Downloads (keep placeholders), DI frameworks (Koin is not added; the `Library` is passed down).

## Files
- `ui/src/commonMain/kotlin/App.kt`
- `ui/src/commonMain/kotlin/LibraryScreen.kt`
- `ui/src/commonMain/kotlin/SettingsScreen.kt`
- `ui/src/commonMain/kotlin/FeedScreen.kt`
- `ui/src/commonMain/kotlin/SubscriptionsPane.kt`
- `ui/src/commonMain/kotlin/GroupsPane.kt`
- `ui/src/commonMain/kotlin/DataSettings.kt`
- `ui/src/commonMain/kotlin/ExtensionSettings.kt`
- `ui/src/commonMain/composeResources/values/strings.xml`
- `desktop/src/jvmMain/kotlin/Main.kt`
- `android/src/main/kotlin/MainActivity.kt`

## Steps
Context: `:ui` files are flat in `ui/src/commonMain/kotlin/` with package `io.gitlab.marcosfariasdev.tyba.ui`; strings via `Res.string.*` (`import io.gitlab.marcosfariasdev.tyba.ui.resources.*`, `stringResource`). From 001.1 (`:core`, package `io.gitlab.marcosfariasdev.tyba.core.library`): `Library`, `openLibrary(dataDir: File)` + `desktopDataDir()` (jvmMain) and `openLibrary(context: Context)` (androidMain). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`.

1. `desktop/src/jvmMain/kotlin/Main.kt`: `fun main() { val library = openLibrary(desktopDataDir()); application { Window(...) { App(library) } } }`.
2. `android/src/main/kotlin/MainActivity.kt`: one `Library` per process: a private top-level `private var library: Library? = null` and in `onCreate` `val lib = library ?: openLibrary(applicationContext).also { library = it }`, then `setContent { App(lib) }`.
3. `App.kt`: `fun App(library: Library)`. Keep the `Destination` enum and `NavigationSuiteScaffold`; in the `NavHost`, route `Feed` -> `FeedScreen(library)`, `Library` -> `LibraryScreen(library)`, `Settings` -> `SettingsScreen(library)`, others keep the placeholder `Box`. Call `AutoBackupEffect(library)` once inside `MaterialTheme` (outside the scaffold). Drop the `body` strings that become unused only if nothing references them (keep `placeholder_feed`, `placeholder_browse`, `placeholder_downloads`).
4. Container screens (final, later plans do not edit them):
   - `LibraryScreen.kt`: `@Composable fun LibraryScreen(library: Library)` = `Column` with a `PrimaryTabRow` (or `TabRow`) of two tabs (`library_tab_subscriptions` "Subscriptions", `library_tab_groups` "Groups", `rememberSaveable` selected index) and below it, in `Box(Modifier.weight(1f))`, `SubscriptionsPane(library)` or `GroupsPane(library)`.
   - `SettingsScreen.kt`: `@Composable fun SettingsScreen(library: Library)` = `Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(24.dp))` containing `DataSettings(library)` then `ExtensionSettings(library)`. Panes in here must not use lazy lists (nested scrolling).
5. Stubs (each later owned by one plan; keep exactly these signatures):
   - `FeedScreen.kt`: `@Composable fun FeedScreen(library: Library)` - centered `Text(stringResource(Res.string.placeholder_feed))` (replaced by 004.1).
   - `SubscriptionsPane.kt`: `@Composable fun SubscriptionsPane(library: Library) {}` (003.2).
   - `GroupsPane.kt`: `@Composable fun GroupsPane(library: Library) {}` (003.3).
   - `DataSettings.kt`: `@Composable fun DataSettings(library: Library) {}` and `@Composable fun AutoBackupEffect(library: Library) {}` (003.4).
   - `ExtensionSettings.kt`: `@Composable fun ExtensionSettings(library: Library) {}` (003.5).
   Mark unused parameters with `@Suppress("UNUSED_PARAMETER")` if the compiler warns; no other code.
6. `strings.xml`: add `library_tab_subscriptions` and `library_tab_groups`. Later plans put their strings in their own `values/strings_<area>.xml` (Compose resources merge every file in `values/`, verified).
7. Commit per step.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :android:assembleDebug
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/*.kt
```

## Risks
- The database opens on the main thread at startup on desktop (Room opens lazily on first query, so this is cheap).
- Keep stub signatures exact: five sibling plans in wave 3/4 compile against them.
