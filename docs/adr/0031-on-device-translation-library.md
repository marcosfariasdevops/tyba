# 0031: On-device translation is TinyTranslate, built from pinned source

Status: accepted

## Context
Translating titles and descriptions on the device sends no text to a provider and needs no key. TinyTranslate (Apache-2.0, Rust, no dependencies) does it between 82 languages with about 45 MB for the first direction, and runs in the app's process on all our platforms. It publishes neither binaries nor a crate, and its repository holds 1.4 GB of model files beside 19,000 lines of source.

## Decision
- The app sees an interface of its own (`DeviceTranslator`); one adapter knows the library ([ADR 0027](0027-outside-tools-behind-adapters.md)).
- A small crate of ours, `core/sharedLogic/translation`, wraps it for JNI and for Swift. It catches panics, since upstream's build ends the process on one.
- The source is fetched at build time by its commit hash, without the model files, and compiled by the build that packages each app: Gradle for the APK and the desktop packages, Xcode for iOS. Nothing of it is in our tree.
- Only packaging needs Rust and the Android NDK. A platform without the library says that translation is unavailable.
- The compiler version is pinned beside the crate, except in the Flatpak's Fedora image, which has its own.

The constraints that a fetch must meet hold: the Flatpak wraps an app image that Gradle built outside the sandbox, and the F-Droid repository is ours and serves the release's APK. A listing on Flathub or in F-Droid's main repository would build without network, and there the commit becomes one more declared source.

The specification is in [docs/translation.md](../translation.md).

## Alternatives
- **Vendoring the source:** 19,000 lines to review at each update, with checks that do not apply to them.
- **Prebuilt binaries in a release of ours, pinned by hash,** as for jlibtorrent: builds need no Rust, but each update takes a release before the change that uses it, and what ships is no longer built from source in the release's own run.
- **Cargo's own git dependency:** it clones the models too.
- **Bergamot:** two models through English for most directions, and a C++ build per platform.

## Consequences
- Building an APK takes about three minutes more, and a desktop package half a minute.
- A crash inside the library, unlike a panic, takes the app down.
- The upstream project is young and has one author. If it stops, the pinned commit keeps building, and the interface lets another library take its place. If its repository goes away, no platform's package builds until the source comes from elsewhere: every clean build fetches it, and we keep no mirror.
