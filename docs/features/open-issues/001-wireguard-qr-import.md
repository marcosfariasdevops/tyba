---
id: 001.5
title: "Network: import a WireGuard config from a QR code"
wave: 001
depends_on: []
---

## Goal
Issue #224 (follow-up of #211, ADR 0092). Settings › Network imports WireGuard configs from files only. Add: on Android, Scan QR code with the existing in-app scanner (CameraX + ZXing, ADR 0034), which reads a wg-quick config QR (as the WireGuard apps and providers show them) and imports it like a file; on the desktop (and Android too), import a QR code from an image file, decoded with ZXing. Both go through `parseWireGuardConfig` via `Library.importTunnelServer`, so refusals read as they do for files.

## Scope
In: a predicate for config text, a QR-from-pixels decoder, the scanner interface and its Android implementation, the Network settings rows, strings, tests.
Not in: provider accounts (Mullvad/Windscribe), the pairing flow (it must keep working unchanged), a desktop webcam.

## Files
- `sharedLogic/src/commonMain/kotlin/network/WireGuardConfig.kt`
- `sharedLogic/src/commonTest/kotlin/network/WireGuardConfigTest.kt`
- `sharedUI/src/commonMain/kotlin/QrScanner.kt`
- `sharedUI/src/commonMain/kotlin/QrImage.kt` (new)
- `sharedUI/src/jvmTest/kotlin/QrImageTest.kt` (new)
- `sharedUI/src/commonMain/kotlin/NetworkSettings.kt`
- `sharedUI/src/jvmTest/kotlin/NetworkSettingsTest.kt`
- `sharedUI/src/jvmTest/kotlin/DevicesSettingsTest.kt`
- `sharedUI/src/commonMain/composeResources/values/strings_network.xml`
- `sharedUI/src/commonMain/composeResources/values-pt/strings_network.xml`
- `sharedUI/src/commonMain/composeResources/values-zh/strings_network.xml`
- `androidApp/src/main/kotlin/MainActivity.kt`
- `androidApp/src/main/kotlin/scan/ScanActivity.kt`
- `androidApp/src/main/res/values/strings.xml`
- `androidApp/src/main/res/values-pt/strings.xml`
- `androidApp/src/main/res/values-zh/strings.xml`

## Steps
Rules for every step:
- Work only in the worktree and branch the batch gave you; never switch branches or merge.
- Commit after each step. End every commit message with `Refs #224`, except the last commit of this plan, which ends with `Closes #224`.
- Before each commit run `flock /tmp/tyba-gradle.lock ./gradlew spotlessApply` (the gate holds every touched Kotlin file to ktlint).
- Comments: KDoc on new declarations; an inline comment only as `// why: <reason>` when the reason is not obvious. No commented-out code, no TODOs.
- Strings: a new UI string goes into the named area file in all three of `sharedUI/src/commonMain/composeResources/values/`, `values-pt/` (Brazilian Portuguese) and `values-zh/` (Simplified Chinese). Never write `\'` (StringResourcesTest fails on it).
- Settings are read and written with `pref`, `set` or `rememberPref` on a `Pref`; never add a function that only forwards to a public Pref (`PrefTest.noFunctionOnlyForwardsToAPublicPref`).
- Do not edit STATE.md, CHANGELOG.md, ARCHITECTURE.md or anything in `docs/features/`.
- Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...`, with targeted tasks; never the full `check`.

### Where things are today (verified)
- `sharedLogic/src/commonMain/kotlin/network/WireGuardConfig.kt`: `parseWireGuardConfig(name, text): WireGuardConfig` throws `WireGuardConfigException(problem: ConfigProblem)`; `serverName(fileName, taken)`.
- `sharedLogic/.../network/TunnelControl.kt`: `suspend fun Library.importTunnelServer(fileName: String, text: String): TunnelImport` (`TunnelImport.Added(name)` / `TunnelImport.Invalid(problem)`); do not change it.
- `sharedUI/src/commonMain/kotlin/QrScanner.kt`: `interface QrScanner { fun scan() }` (pairing; the result reaches `App`'s `pairLink` flow) and `internal val LocalQrScanner`. `App(..., qrScanner: QrScanner? = null, ...)` provides it; the desktop passes none.
- `androidApp/src/main/kotlin/MainActivity.kt`: `private val scanned = registerForActivityResult(StartActivityForResult()) { r -> r.data?.getStringExtra(ScanActivity.EXTRA_TEXT)?.let { pairLink.value = it } }`; the scanner object is `object : QrScanner { override fun scan() = scanned.launch(Intent(this@MainActivity, ScanActivity::class.java)) }`, only with `FEATURE_CAMERA_ANY`.
- `androidApp/src/main/kotlin/scan/ScanActivity.kt`: accepts only text starting with `PAIR_LINK_PREFIX = "tyba://pair?"`, returns it in `EXTRA_TEXT`; its hint is `R.string.scan_hint` ("Point the camera at the pairing QR code", in `androidApp/src/main/res/values*/strings.xml`).
- `sharedUI/src/commonMain/kotlin/NetworkSettings.kt`: the file picker `rememberFilePickerLauncher(type = FileKitType.File(extensions = setOf("conf")), mode = FileKitMode.Multiple())` imports each file with `library.importTunnelServer(f.name, f.readBytes().decodeToString())` and keeps the refusals in `invalid: List<Pair<String, ConfigProblem>>`, shown with `net_tunnel_invalid`; the row is `ActionRow(Setting.netTunnelImport, stringResource(Res.string.net_tunnel_import), enabled = !unavailable) { picker.launch() }`.
- `sharedUI` already depends on `libs.zxing.core` in commonMain (QrCode.kt encodes with it); commonMain is JVM bytecode on both targets.
- Tests: `DevicesSettingsTest.theScanButtonAppearsOnlyWithAScannerAndOpensIt` implements `QrScanner` with an anonymous object; `NetworkSettingsTest` has a `conf(host)` helper and `tunnelLibrary()`.

### 1. Tests first (red)
- `WireGuardConfigTest.kt`: `looksLikeWireGuardConfig` is true for a config with `[Interface]` and `[Peer]` (any case, CRLF line ends too), false for `tyba://pair?...`, a URL, and `[Interface]` alone. And `qrServerName(text)`: the peer's endpoint host plus `.conf` for a valid config (`"one.example.conf"`), `"QR code.conf"` when it does not parse.
- `sharedUI/src/jvmTest/kotlin/QrImageTest.kt`: encode a config text with ZXing's `QRCodeWriter` to a `BitMatrix`, turn it into an ARGB `IntArray` (black/white, with a quiet zone), and `decodeQr(width, height, pixels)` returns the same text; a blank image returns null. Also `decodeQrImage(bytes)` on a PNG written with `javax.imageio.ImageIO` from the same matrix returns the text.
- `NetworkSettingsTest.kt`: with a fake `QrScanner` provided through `LocalQrScanner` that calls back with `conf("qr.example")`, tapping the Scan QR code button (tag `tunnel-scan-qr`) adds a server named `qr.example`; with no scanner the button is absent; the "From QR image" row (tag `tunnel-import-qr-image`) exists on every platform. A scanned text that does not parse shows the `net_tunnel_invalid` note.
- Update `DevicesSettingsTest`'s anonymous `QrScanner` for the new member (step 2).

### 2. Code (green)
- `WireGuardConfig.kt`: `public fun looksLikeWireGuardConfig(text: String): Boolean` (has an `[Interface]` and a `[Peer]` section header line, case-insensitive) and `public fun qrServerName(text: String): String`.
- `QrScanner.kt`: keep `fun scan()` for pairing as it is; add
```kotlin
/** Opens the camera for a WireGuard config QR code (#224); [onText] gets the config text the first such code holds. */
fun scanWireGuard(onText: (String) -> Unit)
```
- `QrImage.kt` (new, package `io.gitlab.marcosfariasdev.tyba.sharedui`): `internal fun decodeQr(width: Int, height: Int, argb: IntArray): String?` with ZXing (`RGBLuminanceSource`, `HybridBinarizer`, `QRCodeReader` or `MultiFormatReader` with `POSSIBLE_FORMATS = QR_CODE` and `TRY_HARDER`; null on `NotFoundException`/`ChecksumException`/`FormatException`), and `internal fun decodeQrImage(bytes: ByteArray): String?` that decodes the image with Compose's `org.jetbrains.compose.resources.decodeToImageBitmap()` (common to both targets), reads its pixels with `ImageBitmap.readPixels`, and calls `decodeQr`; null when the bytes are no image.
- `NetworkSettings.kt`, next to the import row (keep the existing `ActionRow(Setting.netTunnelImport, ...)`):
  - `val scanner = LocalQrScanner.current`; when non-null, an `OutlinedButton` or a row with tag `tunnel-scan-qr` and text `net_tunnel_scan_qr` that calls `scanner.scanWireGuard { text -> scope.launch { invalid = importScanned(text) } }` where the import is `library.importTunnelServer(qrServerName(text), text)` and a refusal becomes `listOf(name to problem)`.
  - A second picker `rememberFilePickerLauncher(type = FileKitType.Image, mode = FileKitMode.Single)` with tag `tunnel-import-qr-image` and text `net_tunnel_import_qr_image`: `decodeQrImage(file.readBytes())`; null or not `looksLikeWireGuardConfig` -> a note `net_tunnel_qr_none` ("No WireGuard config QR code found in that image") in error colour; else import as above.
  - Put both on one `SettingRow` or as two buttons under the import row, following how the file's other multi-action rows are drawn; do not add new `Setting` catalogue entries (`SettingsCatalogue.kt` belongs to a sibling plan in this wave); instead change `net_tunnel_import_hint` (the import row's search hint) to mention QR codes, e.g. "Add a WireGuard .conf file or a QR code", so Settings search finds it.
  - Strings in `strings_network.xml`: `net_tunnel_scan_qr` "Scan QR code", `net_tunnel_import_qr_image` "From QR image", `net_tunnel_qr_none`. pt: "Escanear QR code", "De imagem com QR code", "Nenhum QR code de configuração WireGuard nessa imagem"; zh: "扫描二维码", "从二维码图片导入", "该图片中没有 WireGuard 配置二维码".
- `ScanActivity.kt`: read an intent extra `EXTRA_MODE` (`"pair"` default, `"wireguard"`); accept text by mode (pair: the existing prefix; wireguard: `looksLikeWireGuardConfig(text)` from sharedLogic's `network` package; androidApp already imports sharedLogic classes, e.g. in MainActivity); show `R.string.scan_hint_wireguard` ("Point the camera at the WireGuard config QR code"; pt "Aponte a câmera para o QR code da configuração WireGuard"; zh "将相机对准 WireGuard 配置二维码") in that mode.
- `MainActivity.kt`: a second launcher `private val scannedConfig = registerForActivityResult(StartActivityForResult()) { r -> r.data?.getStringExtra(ScanActivity.EXTRA_TEXT)?.let { text -> pendingConfig?.invoke(text) }; pendingConfig = null }` with `private var pendingConfig: ((String) -> Unit)? = null`; the scanner object implements `scanWireGuard(onText)` by storing `onText` and launching `ScanActivity` with `EXTRA_MODE = "wireguard"`.

### 3. Build check
`flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin` must pass (no device needed).

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*WireGuardConfigTest*'
flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:jvmTest --tests '*QrImageTest*' --tests '*NetworkSettingsTest*' --tests '*DevicesSettingsTest*' --tests '*StringResourcesTest*' --tests '*SettingsSearchTest*'
flock /tmp/tyba-gradle.lock ./gradlew :desktopApp:compileKotlin :androidApp:compileDebugKotlin
```

## Risks
- `FileKitType.Image` on the desktop portal may not filter WebP; ZXing only needs pixels, and `decodeToImageBitmap` reads PNG, JPEG and WebP through Skia.
- A config QR can be dense (version 10+); keep `TRY_HARDER`. In the camera, `ScanActivity` already uses it.
- The private key passes through an activity result `Intent` inside the app process only; never log the text.
