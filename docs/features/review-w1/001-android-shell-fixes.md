---
id: 001.8
title: "Android shell: sync grace survives a new Activity, Follow system tracks the device locale, edge-to-edge on API 26-34, scan screen insets"
wave: 001
depends_on: []
---

## Goal
Fix Forgejo issue #376 (end the commit message with `Closes #376`):
1. `androidApp/src/main/kotlin/MainActivity.kt`: `syncOff` (the 60 s grace job started in `onStop` and cancelled in `onStart`) is an instance field. A new Activity, either Back then reopen within 60 s or a recreation, cannot cancel the old job, so sync turns off while the app is on screen. Make it top-level, like `player` and `lock` in the same file.
2. `sharedUI/src/androidMain/kotlin/Language.android.kt` captures `systemLocale` once per process, so "Follow system" keeps the old language after the device language changes. Read `LocalConfiguration.current.locales[0]` instead.
3. There is no `enableEdgeToEdge()`. With targetSdk 36 only API 35+ is edge-to-edge, so on API 26-34 `SystemBars` (`sharedUI/src/androidMain/kotlin/SystemTheme.android.kt`) sets dark icons on black bars. Call `enableEdgeToEdge()` in `onCreate`.
4. `AndroidManifest.xml`: a locale, font scale or density change recreates `MainActivity`, and that drops `pendingConfig` (the waiting WireGuard QR-scan callback). Handle those changes in place: Compose reads them from `LocalConfiguration`.
5. `androidApp/src/main/kotlin/scan/ScanActivity.kt`: the padding is hard-coded to 48 px, insets are ignored, and the preview has no content description.

## Scope
Android shell only. Out of scope: the desktop `Language.jvm.kt`, and moving `pendingConfig` out of the Activity (with locale, fontScale and density no longer recreating it, the remaining recreation causes are rare). There is no JVM test host for this code, so acceptance is the Android compile.

## Files
- `androidApp/src/main/kotlin/MainActivity.kt`
- `sharedUI/src/androidMain/kotlin/Language.android.kt`
- `androidApp/src/main/AndroidManifest.xml`
- `androidApp/src/main/kotlin/scan/ScanActivity.kt`
- `androidApp/src/main/res/values/strings.xml`
- `androidApp/src/main/res/values-pt/strings.xml`
- `androidApp/src/main/res/values-zh/strings.xml`

## Steps
1. `MainActivity.kt`: move `private var syncOff: Job? = null` to file level next to `player` and `lock`, with a `why:` comment (per process, so the Activity that comes back cancels the grace job an earlier one started). In `onStop`, cancel any previous `syncOff` before starting a new one. Also move the misplaced comment `// why: BiometricPrompt needs a FragmentActivity` from above `SYNC_GRACE_MILLIS` to above `class MainActivity : FragmentActivity()`, and give `SYNC_GRACE_MILLIS` its own `why:` if it needs one.
2. `MainActivity.onCreate`: call `enableEdgeToEdge()` (`androidx.activity.enableEdgeToEdge`, available on `FragmentActivity` through `ComponentActivity`) right after `super.onCreate(savedInstanceState)` and before `setContent`. `SystemBars` keeps choosing the icon colour.
3. `Language.android.kt`: remove the process-wide `systemLocale` and its `@Suppress("ConstantLocale")`. In `appLocale`, compute `val system = LocalConfiguration.current.locales[0]` before building the new configuration, and use `tag?.let(Locale::forLanguageTag) ?: system`. `LocalConfiguration` at this point is the Activity's own configuration, which `Locale.setDefault` does not change.
4. `AndroidManifest.xml`: add `locale|layoutDirection|fontScale|density` to `MainActivity`'s `android:configChanges`. Add a `<!-- why: ... -->` comment: Compose re-reads them from LocalConfiguration, and a recreation would drop a waiting QR-scan callback.
5. `ScanActivity.kt`: replace the hard-coded `setPadding(48, 48, 48, 48)` with a padding from `resources.getDimensionPixelSize` or `TypedValue.applyDimension(COMPLEX_UNIT_DIP, 16f, ...)`. Apply the system bar insets to the hint with `ViewCompat.setOnApplyWindowInsetsListener(hint) { v, insets -> ... WindowInsetsCompat.Type.systemBars() ... }`, adding the bottom inset to its bottom padding. Call `enableEdgeToEdge()` here too, since `ScanActivity` is a `ComponentActivity`; check its superclass first. Set `preview.contentDescription = getString(R.string.scan_preview_description)`.
6. Strings: add `scan_preview_description` to `values/strings.xml` ("Camera view for scanning a QR code"), `values-pt/strings.xml` ("Visualização da câmera para escanear um QR code") and `values-zh/strings.xml` ("用于扫描二维码的相机画面"). Lint treats a missing translation as an error.
7. `./gradlew spotlessApply`, commit with `Closes #376`.

## Acceptance
```sh
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
```

## Risks
- With `locale` in `configChanges`, Android stops recreating the Activity on a language change. Compose resources and `stringResource` follow `LocalConfiguration`, but Android `R.string` lookups made once in `onCreate` (notification channel names) keep the old language until the next start. That is acceptable, but mention it in the PR body.
- `enableEdgeToEdge()` on API 26-28 cannot draw light navigation icons and uses a scrim. That is expected.
- Put a manual check on the PR's test list: change the device language with Follow system on; turn sync on, press Back, reopen within 60 s and wait over a minute; on an API 30 emulator, check the system bars.
