---
id: 003.1
title: Bundle wireproxy for Flatpak, portable and Android, and wire it per platform
wave: 003
depends_on: [001.4]
---

## Goal
Issue #211, part 2 of 3 (ADR 0092). Ship the pinned `wireproxy` v1.1.3 binary with every package and give each platform's `openLibrary` a `WireproxyTunnel` that finds it. Also run the full gate.

## Scope
In: the Flatpak manifest module; `scripts/portable.sh` (Windows, macOS); Android per-ABI `libwireproxy.so` from a Gradle download task with sha256 checks; the binary lookup in both `openLibrary` versions; fixing the ADR 0092 checksums if verification differs.
Not in: Settings UI (003.2); building wireproxy from source.

## Files
- `packaging/flatpak/io.gitlab.marcosfariasdev.tyba.yml`
- `scripts/portable.sh`
- `androidApp/build.gradle.kts`
- `core/src/jvmMain/kotlin/library/OpenLibrary.kt`
- `core/src/androidMain/kotlin/library/OpenLibrary.kt`
- `docs/adr/0092-wireguard-tunnel.md` (only if a checksum or flag differs)

## Steps
Work only in the worktree and branch the batch gave you. Commit after each step; end each commit message with `Refs #211`. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (export `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk}` if there is no `local.properties`). Comments: only `// why:`. Read `docs/adr/0092-wireguard-tunnel.md` (version, URLs, sha256 table) first.

Base URL: `https://github.com/windtf/wireproxy/releases/download/v1.1.3/wireproxy_<os>_<arch>.tar.gz`.

1. Verify: `curl -fsSL <base>/checksums.txt` and compare with the ADR table. For one tarball, run `tar tzf` to see its layout. Goreleaser archives usually hold `wireproxy` (or `wireproxy.exe`) at the top level, with no folder. If anything differs, fix the ADR table and commit.
2. Flatpak: add a module before `tyba`:
   - `name: wireproxy`, `buildsystem: simple`, `build-commands: [install -Dm755 wireproxy /app/bin/wireproxy]`, plus the license file if the tarball has one (`install -Dm644 LICENSE /app/share/licenses/wireproxy/LICENSE`).
   - Two `type: archive` sources with `strip-components: 0`: `only-arches: [x86_64]` with `linux_amd64` and its sha256, and `only-arches: [aarch64]` with `linux_arm64` and its sha256.
   - Add `# why:` explaining the prebuilt pinned release (ADR 0092). Commit.
3. Portable (`scripts/portable.sh`), with the existing `download_once` and sha pinning style. Add `WIREPROXY_VERSION`, the URLs and SHAs next to `MPV_WIN`.
   - Windows: download `windows_amd64`, extract `wireproxy.exe` into `"$stage/lib"`, and add `"-Dtyba.wireproxy=%%~dp0lib\\wireproxy.exe"` to the `tyba.bat` printf. Check that `scripts/msi.sh` and `packaging/windows/tyba.wxs` pick up `lib/` and add the file if they list files.
   - macOS: `darwin_arm64` or `darwin_amd64` by target, extracted to `"$app/MacOS/wireproxy"` with `chmod +x`. Add `"-Dtyba.wireproxy=\$c/MacOS/wireproxy"` to the launcher heredoc.
   - Commit.
4. Android (`androidApp/build.gradle.kts`):
   - Constants: version plus an ABI map `arm64-v8a → linux_arm64`, `armeabi-v7a → linux_arm`, `x86_64 → linux_amd64`, `x86 → linux_386`, each with its sha256.
   - A task `fetchWireproxy`: for each ABI, download once into `layout.buildDirectory.dir("wireproxy-cache")` and check the sha256. Mirror the download-and-check code at `desktopApp/build.gradle.kts:90-100` (`URI(...).toURL().openStream()`, `MessageDigest`). Extract the `wireproxy` entry (`tarTree(resources.gzip(file))`) to `build/generated/wireproxy/jniLibs/<abi>/libwireproxy.so` and mark it executable. Declare inputs and outputs so it is up to date offline once cached.
   - Add that folder to the main source set's jniLibs (check the AGP 9.5 DSL: `sourceSets.getByName("main").jniLibs.directories.add(...)`, or `srcDir`).
   - `packaging { jniLibs { useLegacyPackaging = true; keepDebugSymbols += "**/libwireproxy.so" } }`, with `// why: Android execs only from nativeLibraryDir, which needs extracted libs; it is a Go executable, not a library, so it must not be stripped`.
   - Make the jniLib merge tasks depend on `fetchWireproxy` (`tasks.matching { it.name.startsWith("merge") && it.name.endsWith("JniLibFolders") }.configureEach { dependsOn(fetchWireproxy) }`).
   - Commit.
5. Wiring:
   - Desktop `OpenLibrary.kt`: add `private fun desktopWireproxy(): File?`. Use `System.getProperty("tyba.wireproxy")`, else `/app/bin/wireproxy` if it exists (Flatpak), else the first `wireproxy` or `wireproxy.exe` found on `PATH` (dev runs), all checked with `canExecute()`. Pass `tunnel = WireproxyTunnel(::desktopWireproxy, File(desktopCacheDir(), "tunnel"))` to `Library(...)`.
   - Android `OpenLibrary.kt`: `tunnel = WireproxyTunnel({ File(app.applicationInfo.nativeLibraryDir, "libwireproxy.so").takeIf { it.canExecute() } }, File(app.noBackupFilesDir, "tunnel"))`.
   - Commit.
6. Manual check (not part of acceptance; note the result in the commit body). `./gradlew :desktopApp:run` with `wireproxy` on `PATH`, a real or test WireGuard config imported through core (`importTunnelServer`), and the tunnel on: a feed refresh works, and with a bad endpoint requests fail closed.
7. Run the full gate (`flock /tmp/tyba-gradle.lock sh scripts/check.sh`) and fix anything this batch broke.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests 'io.gitlab.marcosfariasdev.tyba.core.network.*'
flock /tmp/tyba-gradle.lock ./gradlew :desktopApp:compileKotlin :androidApp:assembleDebug
unzip -l androidApp/build/outputs/apk/debug/*arm64-v8a*.apk | grep -q 'lib/arm64-v8a/libwireproxy.so'
unzip -l androidApp/build/outputs/apk/debug/*x86_64*.apk | grep -q 'lib/x86_64/libwireproxy.so'
grep -q 'wireproxy_linux_amd64.tar.gz' packaging/flatpak/io.gitlab.marcosfariasdev.tyba.yml
sh -n scripts/portable.sh
flock /tmp/tyba-gradle.lock sh scripts/check.sh
```

## Risks
- A plain Linux Go binary on Android: it should run from `nativeLibraryDir`, but seccomp or old kernels could refuse it. If it fails on a device, build wireproxy with `GOOS=android` for each ABI instead and record that in the ADR.
- The download task needs the network on a cold cache (CI release builds have it). It must not run during `check` unless the jniLib merge runs.
- macOS Gatekeeper and Windows Defender may flag an unsigned helper binary, as they would the unsigned app.
- APK file names come from the ABI splits. The acceptance uses globs; check with `ls` that each matches one file.
