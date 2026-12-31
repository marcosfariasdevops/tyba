<div align="center">
  <img src="app/desktopApp/src/main/resources/tyba.svg" alt="tyba" width="96" height="96" />
  <h1>tyba</h1>
  <p>
    One open-source app for video, live, podcasts, comics, books, and audiobooks.<br />
    Sources come from signed extensions, starting with an official repository of public-domain libraries and your own media servers.<br />
    No recommendation algorithm, no account, no required server — built in Kotlin with Compose Multiplatform for Android, iOS, Linux, Windows, and macOS.
  </p>
  <p>
    <a href="https://github.com/marcosfariasdevops/tyba/releases"><img src="https://img.shields.io/github/v/release/marcosfariasdevops/tyba?label=release" alt="Release" /></a>
    <img src="https://img.shields.io/badge/platforms-Android%20%7C%20iOS%20%7C%20Linux%20%7C%20Windows%20%7C%20macOS-7B2FF7" alt="Platforms" />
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

<p align="center">
  <img src="https://marcosfariasdevops.github.io/tyba/captures/feed-en.png" alt="The chronological feed on desktop" width="100%" />
</p>
<p align="center">
  <img src="https://marcosfariasdevops.github.io/tyba/captures/work-en.png" alt="A comic with its volumes and chapters on desktop" height="220" />
  <img src="https://marcosfariasdevops.github.io/tyba/captures/feed-phone-en.png" alt="The feed on a phone" height="220" />
  <img src="https://marcosfariasdevops.github.io/tyba/captures/phone-en.png" alt="A series with its seasons on a phone" height="220" />
</p>
<p align="center"><sub>Screens of the latest version. Every work in them is in the public domain; the covers were drawn for this project.</sub></p>

## Install

Prebuilt packages for every supported platform are published on [GitHub Releases](https://github.com/marcosfariasdevops/tyba/releases).

| Platform | Needs | Architectures | UI |
|---|---|---|---|
| Android | 10 or later | arm64-v8a, armeabi-v7a, x86_64, x86 | Material 3 |
| iOS | 17 or later | iPhone, iPad (arm64) | Material 3 |
| Linux | Flatpak | x64, arm64 | Material 3 |
| Linux, no Flatpak | glibc 2.39 or later (Ubuntu 24.04, Fedora 40, Debian 13) | x64, arm64 | Material 3 |
| Windows | 10 or later | x64 | Material 3 |
| macOS | 11 or later | Apple silicon, Intel | Material 3 |

Builds, signing and how the interface differs between platforms: [Platforms](docs/platforms.md).

### Android 10+

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/marcosfariasdevops/tyba">
  <img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="54" />
</a>

You can also install directly from [GitHub Releases](https://github.com/marcosfariasdevops/tyba/releases): download the universal `tyba-<version>-android.apk` or the smaller ABI-specific APK for your device (`arm64-v8a`, `armeabi-v7a`, `x86_64`, or `x86`).

An F-Droid client can install and update it too, from Tyba's own repository: add `https://marcosfariasdevops.github.io/tyba/fdroid/repo`, or use the button on the [home page](https://marcosfariasdevops.github.io/tyba/#android).

### iPhone and iPad (iOS 17+)

Download `tyba-<version>-ios.ipa` from [GitHub Releases](https://github.com/marcosfariasdevops/tyba/releases) and install it from a computer. The file is unsigned, so use a tool that signs it with your own Apple account, such as [iloader](https://github.com/nab138/iloader). Tyba is not on the App Store. With a free Apple account the signature lasts 7 days, and installing again renews it.

[AltStore Classic](https://altstore.io) and [SideStore](https://sidestore.io) can also install and update it: add the source `https://marcosfariasdevops.github.io/tyba/altstore.json`, or use the buttons on the [home page](https://marcosfariasdevops.github.io/tyba/#ios).

Some features are not on iOS yet: [Platforms](docs/platforms.md) lists them.

### Desktop

| Platform | Package & Setup |
|---|---|
| Linux | `tyba-<version>-linux-x64.flatpak` or `tyba-<version>-linux-arm64.flatpak` — install with `flatpak install --user tyba-*.flatpak` |
| Linux, no Flatpak | `tyba-<version>-linux-x64.AppImage` or `tyba-<version>-linux-arm64.AppImage` — make it executable (`chmod +x`) and open it. It runs without a sandbox and keeps its library apart from the Flatpak's |
| Windows 10+ (x64) | `.msi` installer |
| macOS 11+ | `.dmg` containing `Tyba.app` (`macos-arm64` for Apple Silicon or `macos-x64` for Intel). Playback requires Homebrew's mpv: `brew install mpv` |

> [!NOTE]
> The Windows and macOS packages are currently unsigned, so the operating system shows a security warning the first time you open them.

## Features

### Media types

| Type | What you get |
|---|---|
| Video | Subscriptions, search, channel and series pages (seasons, continue watching), comments, quality and audio-track picker, subtitles |
| Live | Live streams with read-only live chat |
| Podcasts | Native RSS and OPML, no extension needed; background audio |
| Comics, manga, webtoons | Chapters as page images; vertical, left-to-right and right-to-left reading, one page or a two-page spread, six tap-zone layouts |
| Books | EPUB files and HTML chapters in a paged or scrolling reader with fonts, spacing and seven themes; open your own DRM-free EPUB, FB2, Markdown or text file from the device |
| Audiobooks | Chapters play as one work, with narrators, time left in the book and the place resumed per book |

### By area

| Area | Feature | What it does |
|---|---|---|
| Library | Chronological feed | One merged feed of everything you follow, filtered by type and source, with no recommendation algorithm |
| | Groups | Hand-picked channels or rules (terms or a regex over names, tags and categories) that pick up matching new subscriptions on their own |
| | Smart playlists | Collect matching items from your feed by channel, type, title and duration; playlist folders work as tags |
| | Media links | Join channels and series from any source into one page, such as a creator's channels or a series and its comic adaptation; a duplicate counts as watched once |
| | Tracking lists | In progress, Planned, Completed and more, with score and progress; pushed to AniList and MyAnimeList when you sign in |
| | Import and backup | Import OPML, YouTube Takeout, FreeTube, NewPipe, LibreTube, AntennaPod, Mihon, Aniyomi and Kotatsu, and your anime and manga lists from a MyAnimeList file or an AniList or MyAnimeList account; export subscriptions as OPML, YouTube CSV or NewPipe JSON, comics to Mihon, and anime and manga lists as MyAnimeList XML; backup by section, optionally encrypted, with optional auto-backup |
| Player | Skip segments | SponsorBlock and AniSkip, plus segments from extensions |
| | Titles and ratings | DeArrow titles and thumbnails, Return YouTube Dislike counts |
| | Controls | Chapters, seek-bar frame previews, speed from 0.25× to 3×, A–B loop, volume boost to 200%, touch gestures, keyboard shortcuts |
| | Queue and background | A persistent queue, background audio, picture-in-picture on Android and iOS; the player is Media3 on Android and libmpv on desktop |
| Downloads | Offline downloads | Videos, comic chapters, books and audiobooks, with the downloader built in |
| | Archive as you go | Optional: saves what you watch, with a size cap, rules by source and type, and never evicts pinned items |
| Sync | Direct device sync | Subscriptions, history, progress, playlists, queue and extensions between your devices over LAN, QR pairing or VPN, with no server, no account and no telemetry |
| | Handoff and relay | Pick up on one device what another played; load a blocked source through another paired device |
| Privacy | Proxy and DNS-over-HTTPS | HTTP or SOCKS5 proxy for every request; DNS-over-HTTPS presets (Cloudflare, Google, Quad9, AdGuard for ads and trackers, CleanBrowsing, OpenDNS) or your own |
| | WireGuard | Built-in tunnel for the app's own traffic from config files or a Mullvad or Windscribe account; fails closed |
| | App lock | Optional lock for the whole UI, with the device credential on Android and iOS and a PIN or password on desktop |
| Telegram | Your own channels | Connect your account with your own API key and pick the channels Tyba may read; it sends no messages and marks nothing as read. Channels end with the ads that Telegram asks every app to show, and Telegram is told when you see, open or report one. Tyba uses the Telegram API and is part of the Telegram ecosystem; it is not an official Telegram app |
| Everywhere | Languages | English, Brazilian Portuguese and Simplified Chinese; follows the system or pick one in **Settings › Appearance & accessibility › App language** |

## Extensions

Every source is a sandboxed, signed extension; the app itself holds no scraping code. The [official repository](https://github.com/marcosfariasdevops/tyba-official-extensions) comes pre-added under **Settings › Sources & extensions › Repositories**, so its extensions are one tap away (nothing is installed until you pick one):

| Kind | Extensions |
|---|---|
| Your own servers | Jellyfin, Plex, OpenSubsonic (Navidrome, gonic, Ampache, LMS), OPDS catalogs (Calibre-Web, Komga, Kavita) |
| Instances you pick | A PeerTube instance (openly licensed videos only), an Owncast server that publishes openly |
| Public-domain and openly licensed media | Project Gutenberg, Standard Ebooks, Wikisource, Open Library, Internet Archive (LibriVox, Prelinger, Old Time Radio), NASA Image and Video Library, Wikimedia Commons, Pepper&Carrot |
| Feeds you add | Podcast feeds by address, with chapters and transcripts |

The official repository holds no scraper: nothing that works around a paywall, DRM or sign-in. Under **Settings › Sources & extensions › Repositories** you can also add other repositories; their key fingerprint is shown and trusted once. You can also install an extension manually under **Install manually** using a `.zip`, `.jar`, `.tar`, or `.tar.gz` archive containing `manifest.json` and the `.js` bundle, or by pasting both directly.

> [!IMPORTANT]
> Manually installed extensions are unsigned and do not auto-update ([ADR 0004](docs/adr/0004-extension-trust.md)).

## Build from source

Requires JDK 25, the Android SDK (`local.properties` with `sdk.dir`) and its NDK for the APK, and [Rust](https://rustup.rs).

```sh
./gradlew :app:desktopApp:run             # desktop app
./gradlew :app:androidApp:assembleDebug   # APK in app/androidApp/build/outputs/apk/debug
sh scripts/package/flatpak.sh         # build, install and run the Flatpak (--bundle writes build/tyba.flatpak)
TYBA_APPIMAGE_DEPS=1 sh scripts/package/appimage.sh tyba.AppImage   # on Ubuntu 24.04: the AppImage
./gradlew :app:desktopApp:packageReleaseDistributionForCurrentOS   # on Windows or macOS: the MSI or DMG of that OS
```

The Flatpak build requires `org.flatpak.Builder`; it installs the `org.gnome.Platform//51` runtime and `org.gnome.Sdk//51` from Flathub. The Windows MSI and the macOS DMG are built on their own OS; Gradle downloads the WiX toolset the MSI needs.

`./gradlew :harness:installDist` builds `tyba-harness`, which records and replays an extension's HTTP traffic and WebView pages, and signs a repository's `index.json`.

## Documentation

The technical documentation is in English:

- [PRD](docs/PRD.md): what the app does and what it leaves out.
- [ADRs](docs/adr/README.md): each architectural decision and why it was made.
- [Architecture](ARCHITECTURE.md): the modules and how data moves between them.
- [Platforms](docs/platforms.md): builds, requirements and how the interface differs between platforms.
- [State](STATE.md): what is missing and the known limits.
- [Glossary](GLOSSARY.md): the terms used across the code and docs.
- [AGENTS.md](AGENTS.md): how to work on the repository (branches, checks, releases).
- [Contributing](CONTRIBUTING.md), [Code of Conduct](CODE_OF_CONDUCT.md), and [Security Policy](SECURITY.md): report vulnerabilities privately, never in a public issue.

License: [GPL-3.0](LICENSE). The extension API is Apache-2.0.
