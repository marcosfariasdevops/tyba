---
id: 001.3
title: DeArrow thumbnails ask generateNow, and an optional random frame
wave: 001
depends_on: []
---

## Goal
Issue #214 (grill Q5), core and settings half. DeArrow thumbnail URLs add `generateNow=true`, so an ungenerated frame is generated (about 1.4 s) instead of answering 204. A new switch, "Random frame when there is no submitted thumbnail" (default off), uses the branding response's `randomTime` × duration.

## Scope
In: `core/src/commonMain/kotlin/integrations/Integrations.kt` (switch, config, parsing, URL), its tests, the DeArrow settings section (`IntegrationsSettings.kt`, `SettingsCatalogue.kt`) and the `strings_integrations.xml` strings in values, values-pt and values-zh.
Not in: the fallback to the original on load failure, the bookmark, side and parts panels (002.1, 003.1), and `Branding.kt`.

## Files
- `core/src/commonMain/kotlin/integrations/Integrations.kt`
- `core/src/commonTest/kotlin/integrations/IntegrationsTest.kt`
- `ui/src/commonMain/kotlin/IntegrationsSettings.kt`
- `ui/src/commonMain/kotlin/SettingsCatalogue.kt`
- `ui/src/commonMain/composeResources/values/strings_integrations.xml`
- `ui/src/commonMain/composeResources/values-pt/strings_integrations.xml`
- `ui/src/commonMain/composeResources/values-zh/strings_integrations.xml`

## Steps
Context:
- `IntegrationSwitch` (key, default) has `DEARROW`, `DEARROW_TITLES` and `DEARROW_THUMBNAILS`, each a synced bool pref (`.pref`).
- `deArrowConfig()` combines five flows into `DeArrowConfig(server, thumbnailServer, titles, thumbnails)`.
- `parseBranding(body, videoId, config)` builds `"${config.thumbnailServer}/api/v1/getThumbnail?videoID=$videoId&time=$it"` from the top usable submission (`locked || votes >= 0`, not `original`).
- `BrandingCache.get(config, item)` caches per (config, video id).
- Verified live: `time=10` answers 400 and `time=10.0` works, so the time must always have a decimal point.
- Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit per step. After the last gradle run: `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`.

1. Core.
   - Add `DEARROW_RANDOM_FRAME("integrations.dearrow.random_frame", false)` to `IntegrationSwitch`.
   - `DeArrowConfig` gets `val randomFrame: Boolean = false`. `deArrowConfig()` now combines six flows; use the `combine(listOf(...)) { arr -> }` or `combine(flow1, ..., flow5) {}.combine(flow6)` form, because typed `combine` stops at 5.
   - `DaVideo`: add `val randomTime: Double? = null, val videoDuration: Double? = null`.
   - Add the time formatter:
     ```kotlin
     /** [t] seconds with a decimal point and at most 3 decimals, as the thumbnail server needs ("10.0", "12.5"; "10" answers 400). */
     internal fun deArrowTime(t: Double): String
     ```
     Round to milliseconds with `roundToLong`, write `"$whole.$frac"` with trailing zeros of the fraction trimmed but at least one digit kept. Never scientific notation.
   - `internal fun deArrowThumbnailUrl(server: String, videoId: String, time: Double) = "$server/api/v1/getThumbnail?videoID=$videoId&time=${deArrowTime(time)}&generateNow=true"`.
   - `parseBranding(body, videoId, config, durationSeconds: Long? = null)`:
     - a usable non-original submission: its timestamp URL, as today, through `deArrowThumbnailUrl`;
     - no usable submission at all (`th == null`) with `config.thumbnails && config.randomFrame`: duration is `v.videoDuration?.takeIf { it > 0 } ?: durationSeconds?.takeIf { it > 0 }?.toDouble()`; when both it and `v.randomTime` are known, the thumbnail is `deArrowThumbnailUrl(server, id, randomTime * duration)`, otherwise null;
     - a top submission marked `original` keeps the original (null), even with the random frame on.
   - `BrandingCache.get` passes `item.durationSeconds` through `fetch` to `parseBranding`.
2. Tests in `IntegrationsTest`:
   - update `brandingPicksTopUsableSubmission` to expect `...&time=12.5&generateNow=true`;
   - `randomFrameWhenNoSubmission`: body with `"thumbnails":[]`, `"randomTime":0.25` and `"videoDuration":200`, config with `randomFrame = true`, gives `time=50.0&generateNow=true`; with `randomFrame = false` it is null;
   - `randomFrameUsesItemDuration`: no `videoDuration`, `durationSeconds = 40` and randomTime 0.5 give `time=20.0`; no duration at all gives null;
   - `randomFrameKeepsVotedOriginal`: top submission `original: true` gives null;
   - `deArrowTimeFormat`: 10.0 gives "10.0", 12.5 gives "12.5", 0.0001 gives "0.0", 1234.5678 gives "1234.568";
   - `deArrowConfigCarriesRandomFrame`: set the pref and read `deArrowConfig().first()?.randomFrame`.
3. Settings.
   - `SettingsCatalogue.kt`, after `dearrowThumbnails`: `val dearrowRandomFrame = add(SettingsSection.DEARROW, Res.string.dearrow_random_frame, Res.string.dearrow_random_frame_hint, pref = IntegrationSwitch.DEARROW_RANDOM_FRAME.pref)`.
   - `IntegrationsSettings.kt`: read `val deArrowThumbs = rememberPref(library, IntegrationSwitch.DEARROW_THUMBNAILS.pref)` and add `SwitchRow(Setting.dearrowRandomFrame, library, enabled = deArrow.value && deArrowThumbs.value)` right after the thumbnails switch.
   - Strings in all three locales:
     - en: `dearrow_random_frame` "Random frame when there is no submitted thumbnail", `dearrow_random_frame_hint` "A frame from the video picked by DeArrow, in place of the original thumbnail";
     - pt: "Quadro aleatório quando não há miniatura enviada" / "Um quadro do vídeo escolhido pelo DeArrow, no lugar da miniatura original";
     - zh: "没有提交的缩略图时使用随机画面" / "由 DeArrow 从视频中选取的画面，替代原始缩略图".
     No `\'` escapes (StringResourcesTest).
4. End the commit message with `Closes #214`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*IntegrationsTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*SettingsCataloguePrefTest*' --tests '*StringResourcesTest*' --tests '*SettingsSearchTest*'
```

## Risks
- `BrandingCache` keys on `DeArrowConfig`, so turning the switch on refetches the branding. That is intended.
- `PrefTest.noFunctionOnlyForwardsToAPublicPref`: do not add a wrapper function for the new pref; use `.pref` directly.
- The random frame costs the thumbnail server a generation per video. It is off by default, which matches the grill.
