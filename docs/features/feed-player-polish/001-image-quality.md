---
id: 001.2
title: Extension API 1.16.0 sized images; Low/Medium/High/Original image quality per kind in Settings > Appearance
wave: 001
depends_on: []
---

## Goal
Grill item 6 / answer Q4. Extensions may offer several sizes of an image. `:extension-api` gains a sized-image type and a list field beside each existing single-URL field for thumbnail, avatar and banner (minor bump to 1.16.0, additive per ADR 0002). The host picks, per image kind, the size nearest to the user's choice (Low / Medium / High / Original) in Settings > Appearance, and falls back to the single URL when the extension gives no sizes. Updating the extensions in `tyba-extensions` is out of scope: file a follow-up issue there.

## Scope
In: `Api.kt` contract, the size picker and the JSON rewrite in core, the settings (core + UI), the ADR 0002 addendum, tests, the follow-up issue.
Not in: any change in `tyba-extensions` (other repo; ADR 0003: no source/scraping code here), re-picking images already cached in the database (`feed_items.thumbnail`, `subscriptions.avatar`, channel cache: they change on their next fetch), `Part`/`Chapter`/`PlaylistRef`/`Post` images, the database schema.

## The contract (copy exactly)
```kotlin
API_VERSION = "1.16.0"

/** One size of an image (API 1.16.0). [width]/[height] in pixels when known. */
@Serializable
public data class SizedImage(val url: String, val width: Int? = null, val height: Int? = null)

// CreatorRef gains, as its last field:
/** Sizes of [avatar] (API 1.16.0); the host picks one by the user's setting. Empty: [avatar] is used. */
val avatars: List<SizedImage> = emptyList(),
// Item gains, as its last field:
/** Sizes of [thumbnail] (API 1.16.0). Empty: [thumbnail] is used. */
val thumbnails: List<SizedImage> = emptyList(),
// Creator gains, as its last two fields:
val avatars: List<SizedImage> = emptyList(),
val banners: List<SizedImage> = emptyList(),
```
JSON names: `thumbnails`, `avatars`, `banners`, each an array of `{url, width?, height?}`. Optional everywhere; core decoders are lenient, so 1.0-1.15 extensions load unchanged and need no `minApi` bump to send the lists.

## Files
- `extension-api/src/commonMain/kotlin/Api.kt`
- `core/src/commonMain/kotlin/extension/Images.kt` (new)
- `core/src/commonMain/kotlin/extension/Runtime.kt`
- `core/src/commonMain/kotlin/extension/Repos.kt`
- `core/src/commonTest/kotlin/extension/ApiV16Test.kt` (new)
- `core/src/commonTest/kotlin/extension/ChatTest.kt`
- `ui/src/commonMain/kotlin/SettingsScreen.kt`
- `ui/src/commonMain/kotlin/AppearanceSettings.kt`
- `ui/src/jvmTest/kotlin/AppearanceSettingsTest.kt`
- `ui/src/commonMain/composeResources/values/strings_appearance.xml`
- `ui/src/commonMain/composeResources/values-pt/strings_appearance.xml`
- `ui/src/commonMain/composeResources/values-zh/strings_appearance.xml`
- `docs/adr/0002-extension-format.md`

## Steps
Context: read `AGENTS.md`, `docs/adr/0003-extension-trust.md`, `docs/adr/0002-extension-format.md` (the 1.14.0 and 1.15.0 sections are the style), `extension-api/src/commonMain/kotlin/Api.kt`, `core/src/commonMain/kotlin/extension/Runtime.kt` (`ExtensionRuntime.load`, private `call`), `core/src/commonMain/kotlin/extension/Repos.kt` (`Library.openRuntime`), `core/src/commonMain/kotlin/library/Appearance.kt` (settings Flow/setter pattern), `core/src/commonTest/kotlin/extension/ApiV14Test.kt` and `Fixtures.kt` (how runtimes are loaded in tests), `ui/src/commonMain/kotlin/SettingsScreen.kt` (`SettingsSection`, `Section`, `ChoiceRow`), `ui/src/commonMain/kotlin/AppearanceSettings.kt`, `ui/src/jvmTest/kotlin/AppearanceSettingsTest.kt`. `:core` and `:extension-api` use explicit API mode. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `Api.kt`: apply the contract above exactly (KDoc included). Do not name the type `Image` (clashes with Compose's `Image` in UI files).
2. `core/src/commonMain/kotlin/extension/Images.kt` (new, package `io.gitlab.marcosfariasdev.tyba.core.extension`):
   ```kotlin
   public enum class ImageQuality { LOW, MEDIUM, HIGH, ORIGINAL }
   /** Target widths in px for LOW, MEDIUM, HIGH; ORIGINAL takes the widest. [listKey] holds the sizes, [urlKey] the single URL. */
   public enum class ImageKind(public val listKey: String, public val urlKey: String, public val targets: List<Int>, public val default: ImageQuality) {
       THUMBNAIL("thumbnails", "thumbnail", listOf(320, 640, 1280), ImageQuality.MEDIUM),
       AVATAR("avatars", "avatar", listOf(88, 176, 512), ImageQuality.MEDIUM),
       BANNER("banners", "banner", listOf(1060, 1707, 2560), ImageQuality.HIGH),
   }
   public data class ImagePrefs(val quality: Map<ImageKind, ImageQuality> = emptyMap()) { public operator fun get(k: ImageKind): ImageQuality = quality[k] ?: k.default }
   public fun imageSettingKey(k: ImageKind): String = "images.${k.name.lowercase()}"
   public fun Library.imagePrefs(): Flow<ImagePrefs>      // combine the three settings; unknown/unset = kind default
   public suspend fun Library.setImageQuality(k: ImageKind, q: ImageQuality) // default deletes the key, else stores q.name
   /** The URL to load: null when [sizes] is empty (caller keeps its single URL). */
   public fun pickImage(sizes: List<SizedImage>, kind: ImageKind, q: ImageQuality): String?
   internal fun JsonElement.withPickedImages(prefs: ImagePrefs): JsonElement
   ```
   `pickImage` rules: empty -> null. ORIGINAL -> the entry with the largest width (entries without width count as 0; on a tie the first). Else target = `kind.targets[q.ordinal]`; among entries with a width pick the minimal `abs(width - target)`, ties to the larger width; if no entry has a width, return the first entry's url.
   `withPickedImages`: recursive over objects and arrays. For every `JsonObject` and every `ImageKind`, if the object has `listKey` as an array, decode each element leniently (`lenientJson.decodeFromJsonElement<SizedImage>` in `runCatching`, skip failures) and, when `pickImage` returns non-null, set `urlKey` to that URL (replacing any single URL). Leave the list itself in place. Recurse into every child value. Never throws.
3. `Runtime.kt`: add `images: ImagePrefs = ImagePrefs()` as the last parameter of `ExtensionRuntime.load` and a private constructor property. In `call`, decode with `lenientJson.parseToJsonElement(out).withPickedImages(images)` then `lenientJson.decodeFromJsonElement<T>(...)`, inside the existing `runCatching` so bad data still throws `ExtensionRejected("... returned bad data ...")`. `chat`'s URL check is unaffected.
4. `Repos.kt` `openRuntime`: pass `images = imagePrefs().first()`. Leave other `ExtensionRuntime.load` callers (harness, tests) on the default.
5. `ApiV16Test.kt` (new, in the style of `ApiV14Test`):
   - `requireLoadable(manifest(minApi = "1.16.0"))` passes; `"1.15.0"` passes; `"1.17.0"` throws `ExtensionRejected`.
   - `pickImage` table: sizes 120/320/480/640/1280 widths; LOW thumbnail -> 320, MEDIUM -> 640, HIGH -> 1280, ORIGINAL -> 1280; a tie (target 400 between 320 and 480) -> 480; entries without widths -> first; empty -> null.
   - A runtime whose `uploads` returns one item with `thumbnail: "single"` and `thumbnails` [w 320, w 1280], `creator: { id, name, avatars: [w 88, w 176] }`: with `ImagePrefs()` (MEDIUM, target 640) the decoded item's thumbnail is the w 320 URL (distance 320 beats 640) and its creator's avatar the w 176 URL; with `ImagePrefs(mapOf(ImageKind.THUMBNAIL to ImageQuality.ORIGINAL))` the 1280 URL. An item with only `thumbnail` keeps it. A `creator()` with `banners` picks per BANNER.
   - `imagePrefs()` round trip via `setImageQuality` on `testLibrary()` (from `core/src/commonTest/kotlin/library/TestLibrary.kt`, `internal` in package `...core.library`; put that case in the same test file only if the package allows, else a small `library/ImagePrefsTest.kt`).
6. `ChatTest.kt`: the case asserting `"1.16.0"` is refused now must use `"1.17.0"`. Grep `core/src/commonTest` for any other `"1.16.0"` refusal and bump it the same way.
7. UI:
   - `SettingsScreen.kt`: add `IMAGES(SettingsCategory.APPEARANCE, Res.string.appearance_images)` to `SettingsSection` right after `LAYOUT`.
   - `AppearanceSettings.kt`: `Section(SettingsSection.IMAGES, shown) { ... }` after LAYOUT, collecting `library.imagePrefs()`; one `ChoiceRow` per kind (titles: Thumbnails / Channel icons / Channel banners), options LOW/MEDIUM/HIGH/ORIGINAL labelled Low / Medium / High / Original, hint text `appearance_images_hint`; on pick `scope.launch { library.setImageQuality(kind, it) }`. Add `Modifier.testTag("image-quality-${kind.name}")` to each row (pass a modifier through `ChoiceRow` only if it already accepts one; otherwise wrap the row in a `Box(Modifier.testTag(...))`).
   - Strings (en / pt / zh) in `strings_appearance.xml`: `appearance_images` Image quality / Qualidade das imagens / 图片质量; `appearance_images_hint` "Used for images loaded from now on, when the source offers several sizes." / "Usada nas imagens carregadas a partir de agora, quando a fonte oferece vários tamanhos." / "用于此后加载的图片（来源提供多种尺寸时）。"; `appearance_images_thumbnails` Thumbnails / Miniaturas / 缩略图; `appearance_images_avatars` Channel icons / Ícones dos canais / 频道图标; `appearance_images_banners` Channel banners / Banners dos canais / 频道横幅; `appearance_quality_low` Low / Baixa / 低; `appearance_quality_medium` Medium / Média / 中; `appearance_quality_high` High / Alta / 高; `appearance_quality_original` Original / Original / 原图.
   - `AppearanceSettingsTest.kt`: `categoryHasLayoutSection` now expects `listOf(THEME, LAYOUT, IMAGES)`. Add a test that shows `SettingsScreen(library, SettingsSection.IMAGES, {}, null)` wide, asserts the three `image-quality-*` tags exist, picks ORIGINAL for THUMBNAIL through the dialog and waits until `library.imagePrefs().first()[ImageKind.THUMBNAIL] == ImageQuality.ORIGINAL`.
8. `docs/adr/0002-extension-format.md`: append `## API 1.16.0 (additive)` in the 1.15.0 style: `SizedImage`, the three lists, the host's pick rule (Low/Medium/High/Original per kind in Settings > Appearance; nearest width, ties to the larger; Original = widest; the single URL stays required as the fallback and for older hosts), no `minApi` bump needed, and the TS lines:
   ```ts
   // new: interface SizedImage { url: string; width?: number; height?: number }
   // Item gains: thumbnails?: SizedImage[]; CreatorRef gains: avatars?: SizedImage[]; Creator gains: avatars?: SizedImage[]; banners?: SizedImage[]
   ```
9. Follow-up issue in `tyba-extensions`: from `~/Projects/tyba-extensions` run `mst issue new "Send sized images (API 1.16.0)" --body "<body>"` where the body says: tyba API 1.16.0 adds `thumbnails`/`avatars`/`banners` (`SizedImage[]`, see tyba ADR 0002); update `sdk/tyba.d.ts` and have the YouTube/PeerTube/... extensions fill them where the site offers sizes, keeping the single URL. If `mst` refuses (issues setting off, exit non-zero), do not retry or work around it: put the exact title and body in your final report so the user can file it.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*ApiV16Test*' --tests '*ChatTest*' --tests '*ApiV14Test*' --tests '*RuntimeTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*AppearanceSettingsTest*' --tests '*StringResourcesTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :extension-api:compileKotlinJvm :core:jvmTest :core:compileAndroidMain :harness:test :ui:jvmTest :desktop:compileKotlinJvm
grep -q 'API_VERSION: String = "1.16.0"' extension-api/src/commonMain/kotlin/Api.kt
grep -q 'data class SizedImage' extension-api/src/commonMain/kotlin/Api.kt
grep -q 'fun pickImage' core/src/commonMain/kotlin/extension/Images.kt
grep -q '## API 1.16.0' docs/adr/0002-extension-format.md
grep -q 'appearance_images' ui/src/commonMain/composeResources/values-zh/strings_appearance.xml
```

## Risks
- Cross-repo contract: `tyba-extensions` mirrors these names by hand. Do not rename `SizedImage`/`thumbnails`/`avatars`/`banners` after merge.
- The rewrite runs on every call's output; keep it a single tree walk (no re-serialisation) so large pages stay cheap.
- `Detail.item`, `related`, search pages and channel pages all pass through `call`, so they all get the pick; cached rows keep the URL they were saved with until refetched (stated in the hint).
- 002.1 (channel icons) calls `creator()` through `openRuntime`, so it gets the avatar pick for free; keep `openRuntime`'s signature unchanged.
- 003.1 also adds a `SettingsSection` entry (under DATA); this plan owns only the IMAGES line.

- Resume: the branch must merge `dev` first. `dev` gained 2e0a3f4 (Interface: Desktop/Tablet/Phone), which edits strings_appearance.xml in en/pt/zh; keep both sets of strings.
