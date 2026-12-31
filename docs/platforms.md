# Platforms

What Tyba runs on, how each build is made, and how the interface differs between them. Scope and the reasons: [PRD](PRD.md), [ADR 0001](adr/0001-stack-and-platforms.md), [ADR 0002](adr/0002-module-layout-and-di.md).

## Builds

| Platform | Needs | Architectures | Package | Player | Signed |
|---|---|---|---|---|---|
| Android | Android 10 (API 29) or later | arm64-v8a, armeabi-v7a, x86_64, x86 | `.apk`, universal or one per architecture | Media3 | Yes, with the key in a CI secret |
| Linux | Flatpak, runtime `org.gnome.Platform//51` | x64, arm64 | `.flatpak` bundle | libmpv, bundled | Not applicable |
| Linux, no Flatpak | A desktop with glibc 2.39 or later (Ubuntu 24.04, Fedora 40, Debian 13) | x64, arm64 | `.AppImage` file | libmpv, bundled | No |
| Windows | Windows 10 or later | x64 | `.msi` installer | libmpv, bundled | No |
| iOS | iPhone or iPad with iOS 17 or later | arm64 | `.ipa` | libmpv, bundled | No, the user signs it |
| macOS | macOS 11 or later | Apple silicon (arm64), Intel (x64) | `.dmg` with `Tyba.app`, one per architecture | libmpv from Homebrew (`brew install mpv`) | No |

- Every package comes from the `v*` tag pipeline (`.github/workflows/release.yml`) and is attached to the GitHub release; nothing is built by hand.
- The Android APK and the Flatpak are built by their own jobs, the Flatpak once per architecture on its own GitHub runner (`ubuntu-24.04` and `ubuntu-24.04-arm`) from the same multi-arch Fedora image, as `tyba-<version>-linux-<arch>.flatpak`. Windows and macOS are Compose Multiplatform `nativeDistributions` packages (`jpackage`, configured in `app/desktopApp/build.gradle.kts`), built by `:app:desktopApp:packageReleaseDistributionForCurrentOS` in `.github/workflows/desktop.yml`, each on a runner of its own OS: `windows-2025` (`tyba-<version>-windows-x64.msi`), `macos-15` (`tyba-<version>-macos-arm64.dmg`) and `macos-15-intel` (`tyba-<version>-macos-x64.dmg`). The release calls that workflow, which then attaches the packages to the release; a nightly run on `dev`, and a pull request or a push to `dev` that changes the packaging, build them too and keep them as an Actions artifact for three days ([which changes, and what the nightly run shows](testing.md#desktop-packages)). The packages carry the ProGuard-shrunk release jars and a `jlink` runtime of the modules `runtimeModules` lists. The `FetchArchive` task downloads, pinned by hash, the WireGuard helper for both and libmpv for Windows into the app resources; the macOS `Tyba.app` loads Homebrew's mpv. The Linux AppImages come from the same workflow on `ubuntu-24.04` and `ubuntu-24.04-arm` (`tyba-<version>-linux-<arch>.AppImage`, [AppImage](#appimage)). The icons are `packaging/windows/tyba.ico` and `packaging/macos/tyba.icns`, made from the Flatpak's SVG by `scripts/package/icons.sh`. On macOS the version's major is lifted to 1, since a DMG refuses a 0.x version.
- The desktop app runs on JDK 25 (the Temurin build named by `jdkBuild` in `app/desktopApp/build.gradle.kts`); building from source needs JDK 25 and the Android SDK ([README](../README.md)), and making a package needs Rust too, with the NDK for Android ([translation](translation.md#building-it)).
- Updates: Android through Obtainium, the GitHub release or an F-Droid client with [Tyba's own repository](site.md#f-droid-repository); iOS, Linux, Windows and macOS by installing the new package. There is no in-app update, no Flathub or official F-Droid listing yet, and the extensions index is checked daily ([PRD](PRD.md)).
- iOS plays with libmpv ([player.md](player.md#ios)). `.github/workflows/ios.yml` links `iosApp` on GitHub's macOS runners (all on Apple silicon; the release build with a heap over the runner's memory); the release starts it on its tag as a run of its own, so the build of over an hour holds back no other file, and it attaches `tyba-<version>-ios.ipa`, a release build. The file is unsigned: a tool such as [iloader](https://github.com/nab138/iloader) signs it with the user's Apple account and installs it, and with a free account that lasts 7 days. Outside a release ([when](testing.md)) the workflow also starts a debug build on a simulator (an error no coroutine caught fails the job), plays a clip, seals its secrets in the Keychain, searches with an extension of the official repo, opens a page in its web view, pairs and syncs with a peer in Java, opens a backup with a password and downloads a video with separate audio and an HLS and a DASH manifest, sends its requests, playback and a download through a WireGuard tunnel there, and sees a video go on in picture-in-picture on an iPad (each reports on its own), and keeps the screenshots, and the `.ipa` where it built one, as Actions artifacts for seven days. The site serves the releases' `.ipa` files as a source for AltStore Classic and SideStore ([site](site.md#altstore-and-sidestore-source)).
- iOS refuses plain http, so a self-hosted server needs TLS. What it does with [downloads off the screen](downloads.md#off-the-screen-on-ios) and when it lets a [background refresh](library.md#feed-refresh) run is up to iOS in part. It lacks [torrents](torrents.md), [Telegram](telegram.md) and what [player.md](player.md#ios) lists. A feature that is missing has to say so where it would be ([app/iosApp/AGENTS.md](../app/iosApp/AGENTS.md)).
- Not supported: Android TV.

## Build details

- Version: the packaging scripts and the release pipeline pass the release version (`-PappVersion`); every other build, `:app:desktopApp:run` included, shows `0.0.0-dev` in Settings > About & diagnostics.
- Releases are tagged and built on GitHub, not locally: `.github/workflows/tag-release.yml`, started on `master`, waits until `ci.yml` passed on the commit, shows the next version and its notes, waits for the owner to approve them in the `release` environment (Settings > Environments; the run stops when it has no required reviewer, and "Prevent self-review" stays off, since the owner's account starts the run) and tags the commit. The `v*` tag runs `.github/workflows/release.yml` and attaches every package to the tag's GitHub release; the signed extension repo comes from `tyba-official-extensions`' own release the same way.
- Android baseline profile: regenerate it with `./gradlew :app:androidApp:generateBaselineProfile` (Gradle managed device `pixel6Api34`, needs KVM; add `-Pandroid.testoptions.manageddevices.emulator.gpu=guest` where the emulator crashes on start, as in a VM) and commit `app/androidApp/src/release/generated/baselineProfiles/`. The emulator has an empty library, so `app/androidApp/src/main/baseline-prof.txt` adds all of `sharedui` by hand. Measure it with `./gradlew :baselineprofile:pixel6Api34BenchmarkReleaseAndroidTest`.
- The model files of on-device translation are a pre-release of their own, `translation-models-1`, so it is never taken for a version of the app. `translation-models.yml` publishes them with `scripts/release/translation-models.sh` when the pinned files change (`core/sharedLogic/src/commonMain/kotlin/translation/device/ModelManifest.kt`); a published file is never replaced. Those of [voice typing](voice-typing.md) are another one, `speech-models-1`, published the same way by `voice-models.yml` with `scripts/release/voice-models.sh`; `scripts/release/publish-models.sh` holds what the two share.

## Stack

- UI: one Compose Multiplatform UI (Android, iOS and JVM desktop) in Material 3, adaptive. Libraries are chosen in `gradle/libs.versions.toml`: Room (the library and the settings, [ADR 0025](adr/0025-settings-are-room-rows.md)), Coil, JetBrains navigation, WorkManager (Android downloads), Ktor (HTTP, and the point where the extension host allowlist is enforced), quickjs-kt (extensions), Media3 on Android.
- Torrent engine: jlibtorrent's native library for each Android ABI and desktop target, from its GitHub release and pinned by hash in `build-logic/convention/src/main/kotlin/Jlibtorrent.kt`. Its licences are in `config/aboutlibraries` ([torrents](torrents.md)). iOS has none.
- Translation library: TinyTranslate, which every build that makes a package compiles from its pinned source ([translation](translation.md)).
- Speech recognition library: TinyASR, compiled the same way ([speech recognition](speech-recognition.md)).
- Desktop player: libmpv through mpv_kmp, using the render API in software mode into a Compose canvas. Separate audio and video streams from an extension are joined as one `edl://` URL, because `audio-files` starts about 7 s out of sync.
- JDK: Temurin 25 everywhere (toolchains, CI images, Flatpak job, the Windows and macOS runtimes). Every launcher passes `-XX:+UseCompactObjectHeaders`. The Flatpak launcher (`packaging/flatpak/tyba.sh`) trains an AOT cache in the first session of at least 20 s and uses it afterwards. Compose strips the commands from the `jlink` runtime; `BundleJava` (`build-logic`) puts `bin/java` back, 17 to 71 KB, because an [extension's WebView](extensions.md) runs in a process the app starts with it, so no package needs a Java on the system.
- Android: minimum API 29, so every device-sync socket can enforce TLS 1.3 (`TLSv1.3` only, see `core/sharedLogic/src/commonMain/kotlin/sync/Identity.kt`).
- Theme: materialkolor builds a Material 3 scheme from the Linux accent, read from the portal's `org.freedesktop.appearance` through `gdbus`, so no new permission is needed.

## Data directories

The desktop app keeps `tyba.db` (with its `-wal` and `-shm`), the books, the downloads and the diagnostics in the data dir, and rebuildable files in the cache dir (`core/sharedLogic/src/jvmMain/kotlin/core/Platform.jvm.kt`). Downloads live in `<data dir>/downloads` by default (`app/desktopApp/src/main/kotlin/download/DesktopDownloadHost.kt`), so a move carries them with the library.

| System | Data | Cache |
|---|---|---|
| Linux | `$XDG_DATA_HOME/tyba` or `~/.local/share/tyba` | `$XDG_CACHE_HOME/tyba` or `~/.cache/tyba` |
| Windows | `%LOCALAPPDATA%\Tyba` (not roaming: the data belongs to this device) | `%LOCALAPPDATA%\Tyba\Cache` |
| macOS | `~/Library/Application Support/Tyba` | `~/Library/Caches/Tyba` |

- Versions before this layout used the Linux path on every system. At start, before anything opens the data dir, `migrateDesktopData` (in `desktopApp`'s `DataDirMigration.kt`) moves that folder to the new one, once. On the same volume it first tries an atomic rename of the whole folder (instant, no extra disk space); when that is not supported or the target is on another volume it falls back to copying into a private sibling, checking that it holds the same files with the same bytes (the `-wal` and `-shm` included, and that nothing changed in the old folder meanwhile, so the old app must be closed), marking it and renaming it into place. Symbolic links are copied as links and never followed; a broken link does not fail the move, and deletion never goes through a link. It records the old and new data roots in a marker in the new folder before removing the old one, then removes the old folder (if a partial delete leaves files, it logs once what is left) and marks the move done. A crash between the rename and the removal is finished at the next start, but only if the old folder still holds exactly what was moved; a library an older build wrote there later is left alone. A start that finds the move running waits for a lock file beside the new folder (`Tyba.migrate.lock`, up to 10 minutes) and then uses the result; the lock file stays, since a start may already wait on it, and if the lock is still held the start stops with an error instead of opening any library. Any non-empty old folder counts as data, not only `tyba.db`. It never overwrites: when the new folder already holds data the old library stays in use. A failure is logged and leaves the old folder as it was; that run keeps using it and the next start retries, so no empty library is created beside one that was not moved. On the next database open, before `DownloadManager.start()` checks the finished files, the marker rewrites the stored download paths and sidecar subtitle paths under the old root to the new root in one transaction, then removes the marker; a crash before the marker is removed re-runs a remap that finds nothing left. It is a no-op on Linux. The old cache is not moved.
- The data dir is `0700` and the database files `0600` on POSIX systems; on Windows an ACL grants only the current user and is inherited by the files created in the dir, so `-wal` and `-shm` are private from their first byte. The database file is created before SQLite opens it, because SQLite gives `-wal` and `-shm` the database file's mode on POSIX. A system that cannot restrict permissions logs a warning and starts anyway.

## Linux sandbox

The Flatpak runs on `org.gnome.Platform` with these permissions: network, PulseAudio, DRI, X11 with shared IPC (AWT draws only through X11, so the app runs on XWayland), `xdg-pictures/tyba` for screenshots and `xdg-videos/tyba` for downloads, read-only `xdg-config/kwinrc`, and notification and tray bus names. There is no `--filesystem=home`.

- FFmpeg and its CLI come from the runtime and remux downloads with stream copy.
- yt-dlp stays out, because it needs `--talk-name=org.freedesktop.Flatpak`, which escapes the sandbox.
- mpv, libplacebo and libass are built as Flatpak modules.

## AppImage

One file for a Linux without Flatpak, run outside any sandbox (`scripts/package/appimage.sh`). Compose's own `AppImage` format is only the app folder, so the script puts that folder in a squashfs behind the pinned AppImage runtime, which needs no `libfuse2`.

- `scripts/package/libmpv.sh` builds libmpv with FFmpeg, curl, libplacebo, libass and dav1d inside, and `ffmpeg`, `ffprobe` and `wireproxy`, from pinned commits and hashes; OpenSSL, zlib and libstdc++ are Ubuntu's, linked in. The licence texts are in `usr/share/licenses` inside the file. It decodes in software. ALSA, PulseAudio, Fontconfig, FreeType, FriBidi and HarfBuzz come from the system.
- `packaging/appimage/AppRun` finds the system's certificates and starts the Flatpak's launcher, whose AOT cache then sits in `~/.cache/tyba/aot`.
- Its library is in `~/.local/share/tyba`, apart from the Flatpak's in `~/.var/app`: a backup or a device sync carries one to the other.
- `scripts/package/appimage-smoke.sh` runs on every build: it plays a clip over HTTPS through the libmpv inside and checks that the app starts, stays up and logs no failure, and opens a page in the WebView helper with the Java inside (`scripts/package/WebViewSmoke.java`).

## Interface

The interface is one adaptive Material 3 UI written in Compose Multiplatform, the same on every platform. It does not take the look of the system: "native" here means not Electron or web. The shared modules (`sharedLogic`, `ui-core`, the feature modules and `sharedUI`) target the JVM and Android, and iOS in a build with `-Pios` ([ADR 0002](adr/0002-module-layout-and-di.md)).

iOS uses the phone and tablet layouts and the touch input of Android.

| | Android | Desktop (Linux, Windows, macOS) |
|---|---|---|
| Design | Material 3 Adaptive | Material 3 Adaptive |
| Navigation | Bottom bar on phones and portrait tablets, rail on landscape tablets; Settings can pin either | Rail with a side panel |
| Input | Touch, with player gestures (fullscreen, brightness, volume, seek, speed, zoom) each switchable in Settings | Keyboard shortcuts for the app and the player, listed with `?` ([ui](ui.md)) |
| Shell | Activity, foreground services for sync and downloads, notifications, picture-in-picture | Own window frame, tray where the system has one, notifications |

Every size has the same three destinations: Feed, Library and Browse ([ui](ui.md)).

## Keep awake

While something plays or a chapter is open, the playback keep-awake setting holds off the device's idle sleep: the screen stays on for video and reading, and only the computer or phone stays awake for sound.

| System | How |
|---|---|
| Android | `keepScreenOn`, for video and reading |
| iOS | `idleTimerDisabled`, for video and reading |
| Linux | The XDG Inhibit portal; without a session bus, nothing |
| macOS | IOKit power assertions (`pmset -g assertions` lists them) |
| Windows | A power request (`powercfg /requests` lists it) |

- On the desktop the system drops the hold when the app quits or crashes.
- Closing the lid or choosing Sleep still puts a macOS or Windows computer to sleep.
- A Windows computer with Modern Standby, on battery, drops the request to stay awake 5 minutes after its sleep timeout.

## Microphone

`VoiceRecorder` (`sharedLogic`, package `voice`) records for voice typing: one channel at 16 kHz, as a flow that opens the microphone when it is collected and lets go of it when the collection ends. It asks for no permission. It fails with `MicrophoneNotAllowedException`, `NoMicrophoneException` or `MicrophoneFailedException`, the last also when an open microphone gives nothing for 5 seconds. `MicrophoneRecorder` holds those rules and the platform modules give it the microphone.

| System | Through | Permission |
|---|---|---|
| Android | `AudioRecord`, which converts by itself | `RECORD_AUDIO`; the microphone is not a required feature |
| Desktop | Java Sound; a card without 16 kHz mono opens at 48 or 44.1 kHz and `VoiceResampler` converts | macOS asks when the microphone first opens (`NSMicrophoneUsageDescription` in `app/desktopApp/build.gradle.kts`, and `packaging/macos/tyba.entitlements`) and gives silence until the answer; Windows has switches in its settings; on Linux the Flatpak's PulseAudio socket carries it, with no question |
| iOS | `AVAudioEngine`, converted by `VoiceResampler`; a video that plays goes on | `NSMicrophoneUsageDescription` |

## Known limits

- The Windows and macOS packages are not signed or notarized until certificates exist, so the system warns the first time one opens; the release notes say so (`scripts/release/github.sh`).
- Windows and macOS run the same desktop app and are tested less than Android and Linux; [State](../STATE.md) lists what is unverified there.
- The microphone is unverified on real systems: the tests stand in for the sound card, and for the answers of macOS and Windows about its permission.
- The arm64 Flatpak and AppImage are built in CI but not yet run on real aarch64 hardware.
- The Windows 10 minimum is a promise, not a check: the `.msi` does not test the Windows version, and nothing here has been run on an older one.
- macOS playback needs Homebrew's mpv, because there is no portable libmpv build for macOS to bundle. With one older than 0.42 or built without curl, the app fetches the media for it ([network.md](network.md)).
- Extension WebViews on Windows use Windows PowerShell 5.1 and the WebView2 Runtime, opened through the `WebView2Loader.dll` the package ships, pinned by hash (`app/desktopApp/build.gradle.kts`) and loaded by its full path (`tyba.webview2`). The proxy goes in the environment's own options (`ICoreWebView2EnvironmentOptions`), since `WEBVIEW2_ADDITIONAL_BROWSER_ARGUMENTS` can go unread, which opens the page past the proxy. The same options keep WebRTC from sending UDP past the proxy (`disable_non_proxied_udp`). The browser sends the page's request again after the proxy's login, and the host puts the call's `headers` back on it. Each worker compiles its native host once under the user's local app data directory. Each call launches a fresh WebView2 host and sends its JSON inputs over stdin. Windows process jobs contain the host and its browser children. When `webview.load` has intercept patterns, the host registers the base `ICoreWebView2` `WebResourceRequested` event and the base `AddWebResourceRequestedFilter` (`*`, all resource contexts) before navigation; this is the supported base filter, not `AddWebResourceRequestedFilterWithRequestSourceKinds`, and its documented iframe limitation leaves iframe coverage to the document-start fetch/XHR hook, which also stays as fallback when native registration is unavailable and remains the only source of response status and bodies. Native observations are limited to allowlisted HTTP(S) matching the intercept patterns, exclude proxy credential headers, stay within the shared URL, method, header, body and entry limits, are never stored across requests or workers, and never change responses, proxy routing or credentials.
- Extension WebViews on Linux give the loopback proxy its login through WebKitGTK's `authenticate` signal, never in the proxy's address: with a login there libsoup (3.4.4 and its current `master`) answers the 407 to a plain `http` request by asking for the proxy's own address in place of the page's. A site's own login question stays with WebKit. A headless load does not look in the system's keyring.
- A load that fails on any desktop leaves one line, the reason and the last 2,000 characters the engine wrote to its error output without addresses, the proxy's login or the home folder, as `last webview failure` in the report of Settings > About & diagnostics (`app/desktop-webview/src/main/kotlin/DesktopWebViewRunner.kt`).
- Extension WebViews on macOS require macOS 14 or later (the macOS product version reported by OpenJDK, checked by `WkWebViewDriver.missing`): `WkWebViewDriver` routes fail-closed through `Network.framework` `nw_proxy_config_create_http_connect` and `WKWebsiteDataStore.proxyConfigurations`, which also holds the proxy's login. The driver is a JXA script (`osascript`), which refuses a delegate method that takes a block, so no navigation handler decides on an address. Without one WebKit opens every address it cannot load, such as `mailto:` or an app's own scheme, in another app, so the script runs under `sandbox-exec` with a profile that denies `lsopen` and the system refuses it; a Mac without `sandbox-exec` reports no WebView engine. `WebViewRules` gives WebKit the allowlist as a content rule list, as on iOS, without any host that names a local address, and WebRTC, WebTransport and the system's player are off. The app itself runs on macOS 11 or later, but an older macOS reports no native WebView engine instead of serving a WebView without proxy routing. Interception on macOS is hook-only fetch/XHR because public `WKWebView` APIs with this untouched proxy routing cannot observe built-in HTTP(S) sub-resources: Apple's `setURLSchemeHandler` disallows built-in HTTP(S) schemes.
- On GNOME without a tray extension there is no tray, so minimizing when the window closes only minimizes it.
