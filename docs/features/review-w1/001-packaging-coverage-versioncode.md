---
id: 001.9
title: "Packaging and coverage: one Windows JVM argument list for MSI and tyba.bat, a strict coverage ratchet, a real versionCode"
wave: 001
depends_on: []
---

## Goal
Fix Forgejo issue #379 (end the commit message with `Closes #379`). This plan also takes the `scripts/portable.sh` item of #380 ("delete a cached download whose hash fails"), because both issues touch `portable.sh` and two plans in one wave must not share a file. Say so in the PR body (`Refs #380` for that part).
1. `packaging/windows/tyba.wxs` (lines 25-26): the Start-menu shortcut lacks `-Dtyba.wireproxy`, `-Xmx768m`, `--enable-native-access=ALL-UNNAMED` and the G1/heap flags that `tyba.bat` sets (`scripts/portable.sh`, the `printf` in the `windows-*` branch, about line 49). As a result WireGuard never works from the MSI and the heap is uncapped. Generate both launchers from one argument list.
2. Root `build.gradle.kts` `CoverageRatchet` (about line 67): `if (total == 0L) 100.0` lets a renamed or excluded package pass, and a measured module missing from `config/coverage/floors.properties` is never checked.
3. `androidApp/build.gradle.kts` (about line 73): `versionCode = 1` on every release. Derive it from the version, with per-ABI offsets. Remove the stale signing TODO (about line 80): `scripts/apk.sh` signs the release APKs.
4. From #380: `download_once` in `scripts/portable.sh` keeps a cached file whose sha256 fails, so every later run fails too.

## Scope
In scope: what is listed above. Out of scope: the macOS launcher's flags (it may keep its own line), the CI workflows (plan 001.10), and the floors' values.

Facts checked while planning:
- `measured` in `build.gradle.kts` is `:extension-api`, `:sharedLogic`, `:testing`, `:sharedUI`, `:desktopApp` and `:harness`. `floors.properties` has `package`, `line` and `branch` for all six, and each module has main code in its package prefix (`testing` has 5 files in `io.gitlab.marcosfariasdev.tyba.testing`, and `harness` has 2). So the stricter ratchet does not fail on the current tree.
- The version comes from `scripts/version.sh`: `MSTACK_VERSION`, else `CI_COMMIT_TAG` (set by `release.yml`), else the newest `v*` tag, else `0.0.0`. It is applied by `allprojects { version = appVersion }` in the root build. `mstack release` makes tags `vX.Y.Z-alpha.N`, `vX.Y.Z-beta.N` or `vX.Y.Z` (stable). The current tag is `v0.10.0-alpha.19`.

## Files
- `scripts/windows-jvm-args.sh`
- `scripts/portable.sh`
- `scripts/msi.sh`
- `packaging/windows/tyba.wxs`
- `build.gradle.kts`
- `androidApp/build.gradle.kts`

## Steps
1. Create `scripts/windows-jvm-args.sh`. It is sourced, not run; start it with a `# why:` line saying the MSI shortcut and `tyba.bat` must start the JVM the same way (#379). It defines `windows_jvm_args() { d=$1; printf '%s\n' --enable-native-access=ALL-UNNAMED -Xmx768m -XX:G1PeriodicGCInterval=60000 -XX:MinHeapFreeRatio=10 -XX:MaxHeapFreeRatio=30 -XX:+UseCompactObjectHeaders "-Djna.library.path=${d}lib" "-Dmpv.kmp.native.dir=${d}lib" "-Dtyba.wireproxy=${d}lib\\wireproxy.exe"; }`, one argument per line, with `$1` as the install-folder prefix that ends in a separator.
2. `portable.sh`: `. scripts/windows-jvm-args.sh`. Build the `tyba.bat` arguments from `windows_jvm_args '%~dp0'`, each wrapped in double quotes and space-joined, keeping the `%NMT%` switch and `-cp "%~dp0app\*" $MAIN`. `printf` treats `%` specially, so build the line with `%%` escaping or write it with `printf '%s'` around a prepared string. Afterwards, compare the generated `tyba.bat` line with the old one: it must hold the same flags.
3. `portable.sh` `download_once`: when the sha256 check fails, `rm -f "$file"` and exit non-zero with a message naming the file, so the next run downloads it again.
4. `msi.sh`: `. scripts/windows-jvm-args.sh`, then build `ARGS` from `windows_jvm_args '[INSTALLDIR]'`, each argument in double quotes, space-joined, plus `-cp "[INSTALLDIR]app\*" $MAIN`. Pass it with `-D JvmArgs="$ARGS"`. In `tyba.wxs` set `Arguments="$(var.JvmArgs)"` and drop `MainClass` from the wxs (msi.sh may keep passing it, or stop). Verify the quotes survive with the acceptance commands. If wixl mangles them, render `$WORK/tyba.wxs` from the template with the escaped argument string instead.
5. Root `build.gradle.kts` `CoverageRatchet`: add `@get:Input abstract val modules: ListProperty<String>`, set in the registration to `measured.map { it.removePrefix(":") }`. In `verify()`:
   - Fail for each module in `modules` without `<m>.package`, `<m>.line` or `<m>.branch` in the floors (also for a floors module that is not measured).
   - Fail when no `<package>` element matches the module's prefix ("no classes under <prefix> in the report: renamed or excluded?").
   - Fail when the LINE total is 0. A BRANCH total of 0 with lines present counts as 100 (a module may have no branches), with a `why:` comment.
   Keep the `raise ...` hint logic.
6. `androidApp/build.gradle.kts`:
   - Add a top-level function `fun versionCodeOf(version: String): Int` with a `why:` comment. It parses `X.Y.Z` with an optional `-alpha.N` or `-beta.N`. Formula: `((X * 100 + Y) * 100 + Z) * 1000 + pre`, with `pre` = N for alpha (N < 400), 400 + N for beta (N < 400), and 999 for stable. It requires X <= 20, Y < 100 and Z < 100, so `* 10` below stays under `Int.MAX_VALUE`. Anything else (`0.0.0` from a checkout without tags) maps by the same rule, giving 999. `0.10.0-alpha.19` gives 1_000_019.
   - `defaultConfig.versionCode = versionCodeOf(project.version.toString()) * 10`.
   - In the existing `androidComponents { ... }` block, add `onVariants { variant -> variant.outputs.forEach { out -> val abi = out.filters.firstOrNull { it.filterType == com.android.build.api.variant.FilterConfiguration.FilterType.ABI }?.identifier; out.versionCode.set(versionCodeOf(project.version.toString()) * 10 + abiOffset(abi)) } }`, with offsets universal (null) 0, `armeabi-v7a` 1, `arm64-v8a` 2, `x86` 3 and `x86_64` 4, and a `why:` comment (each split APK needs its own code, and a device-specific APK may replace the universal one of the same release).
   - Delete the `// TODO: signingConfig ...` line.
7. Commit with `Closes #379` (and `Refs #380` in the body).

## Acceptance
```sh
sh -n scripts/windows-jvm-args.sh && sh -n scripts/portable.sh && sh -n scripts/msi.sh
sh -c '. scripts/windows-jvm-args.sh; windows_jvm_args X | grep -qx -- "-Xmx768m" && windows_jvm_args X | grep -qxF -- "-Dtyba.wireproxy=Xlib\wireproxy.exe"'
rm -rf /tmp/fb-msi && mkdir -p /tmp/fb-msi/app /tmp/fb-msi/lib /tmp/fb-msi/runtime/bin && touch /tmp/fb-msi/app/a.jar /tmp/fb-msi/lib/wireproxy.exe /tmp/fb-msi/runtime/bin/javaw.exe && sh scripts/msi.sh /tmp/fb-msi /tmp/fb-msi.msi
msiinfo export /tmp/fb-msi.msi Shortcut | grep -F -- '"-Dtyba.wireproxy=[INSTALLDIR]lib\wireproxy.exe"' | grep -F -- '-Xmx768m' | grep -F -- '--enable-native-access=ALL-UNNAMED' | grep -qF -- 'io.gitlab.marcosfariasdev.tyba.desktop.MainKt'
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew -q help
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
```

## Risks
- `coverageRatchet` itself needs `koverXmlReport`, which must not run locally (AGENTS.md). CI runs it on the pull request. If it fails there, read the message: it should name a real gap, not the new check misfiring.
- `msi.sh` needs `wixl`, `wixl-heat`, `msiinfo` and ImageMagick. All are installed on this machine.
- A device holding a test APK built with `versionCode 1` upgrades cleanly, since the new codes are higher.
