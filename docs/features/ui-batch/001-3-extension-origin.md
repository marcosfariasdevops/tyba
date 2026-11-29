---
id: 001.3
title: "Extensions: show extension origin from manifest origin { name, url? } (#419)"
wave: 001
depends_on: []
---

## Goal

An extension whose manifest carries `"origin": { "name": "Mihon", "url": "https://..." }` shows a "From Mihon" badge on its page (Settings › Extensions › Installed › the extension) and on its row in the repo browser (Settings › Extensions › Add extensions). With a `url` the badge is a link that opens it in the browser; without one it is plain text. No `origin` (a native Tyba extension) shows no badge. Issue #419; decisions in `docs/features/ui-batch/grill.md` (5 and 6).

## Scope

In scope:
- `extension-api`: an optional `origin` on `Manifest`, as a new `@Serializable` type `ExtensionOrigin(name: String, url: String? = null)`.
- `sharedLogic`: the same optional `origin` on `IndexEntry` (the repo index row), so the repo browser can show it before install. It is display-only, not used for install or trust (the installed page reads the signed manifest).
- `sharedUI`: one badge composable, used on `ExtensionPage` and in the Add extensions list of `ExtensionSettings`; one localized string "From %1$s" in every locale.
- Tests.

Not in scope (grill 5, 6): the app never reads `kind`, `repo`, `commit`, `path`, `theme`, `upstreamName` (they stay ignored by `lenientJson`, `ignoreUnknownKeys = true`); tyba-extensions' generator emitting `name`/`url` (and the index carrying `origin`) is a separate issue in that repo. No `API_VERSION` bump and no `minApi` gate in `Compat.kt`: the field is optional, informative, and older hosts already ignore it; a gate like the one for `types` would reject manifests the generator already ships.

## Files

- `extension-api/src/commonMain/kotlin/Api.kt` (`ExtensionOrigin`, `Manifest.origin`, KDoc)
- `sharedLogic/src/commonMain/kotlin/extension/Signing.kt` (`IndexEntry.origin`)
- `sharedLogic/src/commonTest/kotlin/extension/ExtensionOriginTest.kt` (new)
- `sharedUI/src/commonMain/kotlin/ExtensionPage.kt` (badge under the version line)
- `sharedUI/src/commonMain/kotlin/ExtensionSettings.kt` (badge on each `available` row in `ExtPage.ADD`)
- `sharedUI/src/commonMain/kotlin/ExtensionOrigin.kt` (new: the `OriginBadge` composable; or put it in `ExtensionIcon.kt` if that reads better)
- `sharedUI/src/commonMain/composeResources/values/strings_extensions.xml`, `values-pt/strings_extensions.xml`, `values-zh/strings_extensions.xml`
- `sharedUI/src/jvmTest/kotlin/ExtensionOriginBadgeTest.kt` (new)

## Steps

1. `extension-api/src/commonMain/kotlin/Api.kt`:
   ```kotlin
   /** Where a generated extension comes from (for example a port of a Mihon source): [name] is shown as "From [name]", [url] (http or https) is where to read or report the upstream code. The host reads nothing else from it. */
   @Serializable
   public data class ExtensionOrigin(val name: String, val url: String? = null)
   ```
   Add `val origin: ExtensionOrigin? = null` as the last parameter of `Manifest` and a KDoc line in `Manifest`'s comment: "[origin]: optional, informative; older hosts ignore it, so it needs no minApi." Keep it the last parameter so positional constructor calls in tests keep compiling.
2. `sharedLogic/src/commonMain/kotlin/extension/Signing.kt`: add `val origin: ExtensionOrigin? = null` as the last field of `IndexEntry` (KDoc: shown in the repo browser only; the signed manifest's origin is what the installed page shows).
3. Core test `ExtensionOriginTest` (`kotlin.test`, `runTest` where needed):
   - `lenientJson.decodeFromString<Manifest>` of a manifest with `"origin": {"kind":"mihon","repo":"keiyoushi/extensions-source","commit":"abc","path":"src/en/x","theme":"madara","upstreamName":"X","name":"Mihon","url":"https://github.com/keiyoushi/extensions-source/tree/abc/src/en/x"}` gives `ExtensionOrigin("Mihon", "https://...")`.
   - Without `url`: `ExtensionOrigin("Mihon", null)`. Without `origin`: `null`.
   - An origin with only today's generator keys (`kind`, `repo`, ... but no `name`): decide and pin the behaviour. The manifest must still load (an extension must never be rejected because of a display field), so make `name` tolerant: either give `name` a default of `""` and treat a blank name as "no badge", or decode `origin` leniently. Prefer `val name: String = ""` plus a host-side `takeIf { it.name.isNotBlank() }`; assert `parseUnsignedExtension(...)` accepts such a manifest and the badge rule yields no badge.
   - `parseIndex` of an index whose entry has `origin` keeps it; one without keeps `null`.
4. `sharedUI`: add `@Composable internal fun OriginBadge(origin: ExtensionOrigin?, modifier: Modifier = Modifier)`:
   - Nothing when `origin == null` or `origin.name.isBlank()`.
   - Text `stringResource(Res.string.ext_from_origin, origin.name)` in `labelMedium`/`bodyMedium`, `onSurfaceVariant`, testTag `extension-origin`.
   - When `origin.url` passes `isWebUrl` (`sharedLogic/src/commonMain/kotlin/player/Resolve.kt`): draw it as a link (primary colour, underline or an `Icons.AutoMirrored.Filled.OpenInNew` icon after the text), clickable with `role = Role.Button` (or a `LinkAnnotation.Url`), opening it with `LocalUriHandler.current.openWeb(url)` (`sharedUI/src/commonMain/kotlin/OpenWeb.kt`). A non-web url (e.g. `javascript:`, `file:`) is shown unlinked.
5. Strings: `ext_from_origin` = `From %1$s` (English), `De %1$s` (pt), `来自 %1$s` (zh), in each `strings_extensions.xml`. Only "From" is localized; the name is the manifest's.
6. `ExtensionPage.kt`: under the `ext_meta` version line, `OriginBadge(m?.origin)`.
7. `ExtensionSettings.kt`, `ExtPage.ADD`: `SettingRow`'s hint is a plain `String` and `SettingRow` lives in `SettingsScreen.kt`, which plan 001.2 owns, so do **not** change `SettingRow`. Instead, for each `available` row: append the origin to the hint (`stringResource(Res.string.ext_meta, version, host)` + `" · "` + `stringResource(Res.string.ext_from_origin, name)` when the entry has a non-blank origin name), and when `origin.url` passes `isWebUrl`, add a trailing `IconAction(Icons.AutoMirrored.Filled.OpenInNew, stringResource(Res.string.ext_from_origin, name), { uri.openWeb(url) }, ...)` before the Install button (look at how `IconAction` is called in the Repos page of the same file). Put the hint text and the link decision in small internal functions next to `OriginBadge` so both places share one rule (blank name means nothing, non-web url means unlinked). Keep the Install button working.
8. UI test `ExtensionOriginBadgeTest` (`runComposeUiTest`, `TestHost`, no mocks; a fake `UriHandler` provided through `LocalUriHandler` that records the opened url):
   - `OriginBadge(ExtensionOrigin("Mihon", "https://github.com/x"))` shows "From Mihon"; clicking it records `https://github.com/x`.
   - `OriginBadge(ExtensionOrigin("Mihon"))` shows "From Mihon" and has no click action (`assertHasNoClickAction`).
   - `OriginBadge(null)` and a blank name show no `extension-origin` node.
   - The extension page: insert an installed extension as `ExtensionPageScrollTest.openLongPage` does (`db.extensions().upsertInstalled(InstalledExtension(..., manifest = <json with origin>, ...))`), open its page through `ExtensionSettings` (or render `ExtensionPage` directly), assert "From Mihon"; an extension without origin shows no `extension-origin` node.
   - The repo browser row: extract the row into an internal composable (`AvailableRow(a: Available, busy: Boolean, onInstall: () -> Unit)`) and render it with `Available("https://r/index.json", IndexEntry("a", "A", "1.0.0", "m.json", "b.js", "sig", ExtensionOrigin("Mihon", "https://github.com/x")))`: the hint contains "From Mihon" and the node with content description "From Mihon" opens the url through the fake `UriHandler`; without a url there is no such clickable node; without an origin the hint is today's `ext_meta` text.
9. `tyba-gradle spotlessApply`; commit per step (`feat(extension-api): optional manifest origin`, `feat(extensions): show where an extension comes from`). The implementer's final commit ends with `Closes #419`.

## Acceptance

```sh
tyba-gradle :sharedLogic:jvmTest --tests '*ExtensionOriginTest' --tests '*ApiV31Test' --tests '*ManualTest' --tests '*ParseUnsignedExtensionFuzzTest' --tests '*ParseIndexFuzzTest'
tyba-gradle :sharedUI:jvmTest --tests '*ExtensionOriginBadgeTest' --tests '*ExtensionOffersTest' --tests '*ExtensionSettingsTest' --tests '*ExtensionPageScrollTest'
tyba-gradle spotlessCheck
tyba-gradle :extension-api:detekt :extension-api:detektMainJvm :extension-api:lint
tyba-gradle :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
tyba-gradle :sharedUI:detekt :sharedUI:detektMainJvm :sharedUI:detektTestJvm
tyba-gradle :sharedUI:lint
```

## Risks

- tyba-extensions today emits `origin` without `name`/`url` (`kind`, `repo`, `commit`, ...). Until its generator is updated (separate issue), those extensions show no badge; they must keep loading (step 3 pins that). Report this in the PR body.
- The repo browser only has the index (`IndexEntry`), not the manifest, so the badge there needs the index to carry `origin` too; the generator issue must cover the index as well. The index field is unsigned and display-only; never use it for trust or install decisions.
- The jvm fuzz target for manifest JSON (`sharedLogic/src/jvmTest/kotlin/fuzz`) replays its seeds in `jvmTest`; a new optional field must not make the parser throw anything but its documented rejection. It is in the acceptance below (`ParseUnsignedExtensionFuzzTest`, `ParseIndexFuzzTest`).
- Do not edit `SettingsScreen.kt` (plan 001.2) or `LanguageFlag.kt`/`Language.kt` (plan 002.1).
