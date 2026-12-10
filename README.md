<div align="center">
  <img src="desktopApp/src/main/resources/tyba.svg" alt="tyba" width="96" height="96" />
  <h1>tyba</h1>
  <p>
    One open-source app for video, live, podcasts, comics, books, and audiobooks.<br />
    No built-in sources, no recommendation algorithm, no required server — built in Kotlin with Compose Multiplatform for Android, Linux, Windows, and macOS.
  </p>
  <p>
    <a href="https://github.com/marcosfariasdevops/tyba/releases"><img src="https://img.shields.io/github/v/release/marcosfariasdevops/tyba?include_prereleases&label=release" alt="Release" /></a>
    <img src="https://img.shields.io/badge/platforms-Android%20%7C%20Linux%20%7C%20Windows%20%7C%20macOS-5B3FD9" alt="Platforms" />
    <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0%20%2F%20API%20Apache--2.0-blue" alt="License" /></a>
  </p>
  <p>
    English · <a href="README.pt-BR.md">Português (Brasil)</a> · <a href="README.zh-CN.md">简体中文</a>
  </p>
  <p>
    <a href="#install">Install</a> ·
    <a href="#features">Features</a> ·
    <a href="#extensions">Extensions</a> ·
    <a href="#build-from-source">Build from source</a> ·
    <a href="#documentation">Documentation</a>
  </p>
</div>

## Install

Prebuilt packages for every supported platform are published on [GitHub Releases](https://github.com/marcosfariasdevops/tyba/releases).

### Android 10+

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/marcosfariasdevops/tyba">
  <img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="54" />
</a>

> [!TIP]
> Obtainium tracks GitHub Releases and installs updates automatically. While `tyba` is in alpha/beta, enable **Include prereleases** in Obtainium for this app so it picks up the latest release.

You can also install directly from [GitHub Releases](https://github.com/marcosfariasdevops/tyba/releases): download the universal `tyba-<version>-android.apk` or the smaller ABI-specific APK for your device (`arm64-v8a`, `armeabi-v7a`, `x86_64`, or `x86`).

### Desktop

| Platform | Package & Setup |
|---|---|
| Linux | `tyba-<version>-linux-x64.flatpak` — install with `flatpak install --user tyba-*.flatpak` |
| Windows 10+ (x64) | `.msi` installer or portable `.zip` |
| macOS 11+ | `.tar.gz` containing `Tyba.app` (`macos-arm64` for Apple Silicon or `macos-x64` for Intel). Playback requires Homebrew's mpv: `brew install mpv` |

> [!NOTE]
> The Windows and macOS packages are currently unsigned, so the operating system shows a security warning the first time you open them.

## Features

- **Chronological feed, no algorithm**: unified subscriptions feed across video, live, podcasts (native RSS & OPML), comics, books, and audiobooks, with custom groups, rules, and filters.
- **Player & readers**: Media3 (Android) and libmpv (desktop) player with chapters, seek-bar previews, SponsorBlock and AniSkip skip segments, DeArrow, Return YouTube Dislike, a persistent queue, background audio, and picture-in-picture, plus built-in comic and EPUB/HTML book readers.
- **Downloads & archive**: built-in offline downloads (including comic chapters, books, and audiobooks) and optional archive-as-you-go with size caps and rules.
- **Direct device sync**: sync subscriptions, history, progress, playlists, queue, and extensions directly between your devices (LAN/mDNS, QR pairing, or VPN) with no central server, no required account, and no telemetry.
- **Privacy & network**: optional app lock, HTTP/SOCKS5 proxy, DNS-over-HTTPS, and built-in WireGuard tunnel.
- **Languages**: interface in English, Brazilian Portuguese, and Simplified Chinese; follows the system language or pick one in **Settings › Appearance & accessibility › App language**.

## Extensions

`tyba` ships with no scraping code or built-in sources; all sources come from signed extensions.

The official repository (your own servers and public-domain media) is pre-added under **Settings › Sources › Repositories**, where you can also add other repositories. You can also install an extension manually under **Install manually** using a `.zip`, `.jar`, `.tar`, or `.tar.gz` archive containing `manifest.json` and the `.js` bundle, or by pasting both directly.

> [!IMPORTANT]
> Manually installed extensions are unsigned and do not auto-update ([ADR 0009](docs/adr/0009-manual-install.md)).

## Build from source

Requires JDK 25 and the Android SDK (`local.properties` with `sdk.dir`).

```sh
./gradlew :desktopApp:run             # desktop app
./gradlew :androidApp:assembleDebug   # APK in androidApp/build/outputs/apk/debug
sh scripts/package/flatpak.sh         # build, install and run the Flatpak (--bundle writes build/tyba.flatpak)
sh scripts/package/portable.sh        # Windows and macOS packages in build/portable
```

The Flatpak build requires `org.flatpak.Builder` and the `org.freedesktop.Platform//26.08` and `Sdk//26.08` runtimes. The Windows MSI requires `msitools` (`wixl`) and ImageMagick.

`./gradlew :harness:installDist` builds `tyba-harness`, which records and replays an extension's HTTP traffic and signs a repository's `index.json`.

## Documentation

The technical documentation is in English:

- [PRD](docs/PRD.md): what the app does and what it leaves out.
- [ADRs](docs/adr/README.md): each architectural decision and why it was made.
- [Architecture](ARCHITECTURE.md): the modules and how data moves between them.
- [State](STATE.md): what is missing and the known limits.
- [Glossary](GLOSSARY.md): the terms used across the code and docs.
- [AGENTS.md](AGENTS.md): how to work on the repository (branches, checks, releases).
- [Contributing](CONTRIBUTING.md), [Code of Conduct](CODE_OF_CONDUCT.md), and [Security Policy](SECURITY.md): report vulnerabilities privately, never in a public issue.

License: [GPL-3.0](LICENSE). The extension API is Apache-2.0.
