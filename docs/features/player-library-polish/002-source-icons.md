---
id: 002.1
title: Source icons - the extension's manifest icon on search thumbnails, source chips and extension settings, letter avatar as fallback
wave: 002
depends_on: [001.1, 001.2, 001.3, 001.5]
---

## Goal
Grill feature 3 / Q2, UI side. Search result thumbnails show the source's name ("YouTube") in a badge today. Show the source's icon instead, from the optional manifest `icon` that 001.1 added (API 1.3.0, decoded by `Manifest.iconBytes()` / `InstalledExtension.iconBytes()` in `core/src/commonMain/kotlin/extension/Icon.kt`). With no usable icon, fall back to today's letter avatar (`Avatar(name)` in `Components.kt`). Use the same icon wherever an installed extension is shown: the Extensions settings rows, the per-extension page header (001.5), and the source filter chips in Browse. No favicon fetching: the icon comes only from the signed manifest.

## Scope
In: a shared `ExtensionIcon` composable and an icons-by-source state, the `Thumbnail`/`MediaCard`/`MediaRow`/`MediaEntry` source badge, Browse, Extensions settings rows and the extension page header.
Not in: core (001.1 did the decoding), the "Available" (not yet installed) rows (only the index entry is known there, no manifest: keep `Avatar`), channel or playlist badges that show text (`badge: String?` stays for those, e.g. the "N videos" playlist badge in `ChannelScreen.kt`).

## Files
- `ui/src/commonMain/kotlin/ExtensionIcon.kt` (new)
- `ui/src/commonMain/kotlin/Media.kt`
- `ui/src/commonMain/kotlin/BrowseScreen.kt`
- `ui/src/commonMain/kotlin/ExtensionSettings.kt`
- `ui/src/commonMain/kotlin/ExtensionPage.kt`

## Steps
Prerequisites (all on `dev`): 001.1 (`iconBytes()`), 001.2 (Browse now takes a `SearchSession`), 001.3 (edited `ItemMenu` in `Media.kt`), 001.5 (`ExtensionPage.kt`). Context: read `ui/src/commonMain/kotlin/Media.kt` (`Thumbnail`, `BadgeBox`, `MediaCard`, `MediaRow`, `MediaEntry`), `ui/src/commonMain/kotlin/Components.kt` (`Avatar`), `ui/src/commonMain/kotlin/BrowseScreen.kt` (the `badge = names[source] ?: source` line and the source `FilterChip`s), `ui/src/commonMain/kotlin/ExtensionSettings.kt` and `ExtensionPage.kt` (`Avatar(ext.name)` calls), `core/src/commonMain/kotlin/extension/Icon.kt`. Coil 3 (`coil3.compose.AsyncImage`) is already used for images and loads a `ByteArray` model. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `ExtensionIcon.kt` (new, package `io.gitlab.marcosfariasdev.tyba.ui`):
   ```kotlin
   /** An extension's manifest icon, or its letter avatar when it has none or the image fails to decode. [name] is the accessible label when [label] is true. */
   @Composable
   internal fun ExtensionIcon(name: String, icon: ByteArray?, size: Dp = Sizes.avatar, label: Boolean = false)

   /** Icon bytes of every installed extension that has a valid one, by extension id (= item source). */
   @Composable
   internal fun rememberExtensionIcons(library: Library): Map<String, ByteArray>
   ```
   - `ExtensionIcon`: `var failed by remember(icon) { mutableStateOf(false) }`; if `icon == null || failed` draw `Avatar(name, null, size)`; else `AsyncImage(icon, null, Modifier.size(size).clip(RoundedCornerShape(size * 0.22f)), contentScale = ContentScale.Fit, onError = { failed = true })`. When `label` is true add `Modifier.semantics { contentDescription = name }` to the outer box. Keep `Avatar` unchanged.
   - `rememberExtensionIcons`: `remember(library) { library.db.extensions().observeInstalled().map { list -> list.mapNotNull { e -> e.iconBytes()?.let { e.id to it } }.toMap() } }.collectAsState(emptyMap()).value`.
2. `Media.kt`:
   - Add `internal class SourceBadge(val name: String, val icon: ByteArray?)`.
   - `Thumbnail` gains `source: SourceBadge? = null` (after `badge`). In the top-start overlay row, draw it first (before the members-only badge) as `ExtensionIcon(source.name, source.icon, 20.dp, label = true)`, with no scrim box. Include `source != null` in the row's visibility condition.
   - `MediaCard`, `MediaRow` and `MediaEntry` gain `source: SourceBadge? = null` (after `badge`) and pass it down to `Thumbnail` (and `MediaEntry` to both). Do not touch `ItemMenu` (001.3 edited it) or anything else.
3. `BrowseScreen.kt`: `val icons = rememberExtensionIcons(library)`. Replace `badge = names[source] ?: source` with `source = SourceBadge(names[source] ?: source, icons[source])`. The source `FilterChip`s (one per searchable extension) get `leadingIcon = { ExtensionIcon(e.name, icons[e.id], FilterChipDefaults.IconSize) }`. Nothing else changes there.
4. `ExtensionSettings.kt`: installed rows use `leading = { ExtensionIcon(ext.name, remember(ext.manifest) { ext.iconBytes() }) }` instead of `Avatar(ext.name)`; Available rows keep `Avatar`.
5. `ExtensionPage.kt`: the header's `Avatar(ext.name)` becomes `ExtensionIcon(ext.name, remember(ext.manifest) { ext.iconBytes() })`.
6. Look at it: `sh scripts/shots.sh 'browse*'` and `sh scripts/shots.sh 'settings-extensions'`. The shots seed installs the fake-channel fixture, whose manifest has an icon since 001.1 (teal square with a white play triangle); its search results (`browse-back-from-channel`) must show that icon top-left on each thumbnail, the "Fake Tube"/"Fake Live" rows (no icon) letter avatars, and the "Fake Channel" row the icon.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileTestKotlinJvm
sh scripts/shots.sh 'browse*'
sh scripts/shots.sh 'settings-extensions'
test -f build/shots/phone/browse-back-from-channel.png
test -f build/shots/desktop/settings-extensions.png
grep -q 'fun ExtensionIcon' ui/src/commonMain/kotlin/ExtensionIcon.kt
grep -q 'source = SourceBadge(' ui/src/commonMain/kotlin/BrowseScreen.kt
! grep -q 'badge = names\[source\]' ui/src/commonMain/kotlin/BrowseScreen.kt
grep -q 'ExtensionIcon(' ui/src/commonMain/kotlin/ExtensionSettings.kt
grep -q 'ExtensionIcon(' ui/src/commonMain/kotlin/ExtensionPage.kt
```

## Risks
- Cross-repo: the icon format is fixed by 001.1 (`data:image/png;base64,`, at most 64 KiB, PNG signature). The YouTube and PeerTube extensions ship icons in that exact form from the tyba-extensions batch `player-library-polish`; until users update those extensions they get letter avatars, which is the designed fallback.
- If Coil does not render a `ByteArray` model on one platform, decode instead with `org.jetbrains.compose.resources.decodeToImageBitmap` (`remember(icon) { runCatching { icon.decodeToImageBitmap() }.getOrNull() }`) and draw an `Image`; keep the avatar fallback for a null bitmap.
- `Media.kt` is shared with other plans in other waves; this plan only adds a parameter and its rendering. 002.2 calls `MediaRow(item, onClick)` with defaults, so the new parameter must have a default.
- Decode icons once per extension (`rememberExtensionIcons` / `remember(ext.manifest)`), never per thumbnail.
