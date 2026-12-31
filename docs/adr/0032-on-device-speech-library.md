# 0032: On-device speech recognition is TinyASR, built from pinned source

Status: accepted

## Context
Dictation into text fields on the device sends no sound to anyone and needs no key. TinyASR (Apache-2.0, Rust, no dependencies) recognizes 75 languages, with about 34 MB to download for Portuguese, English, Spanish and Italian together, and gives text while the person speaks. Like TinyTranslate, by the same author, it publishes neither binaries nor a crate.

## Decision
- The app sees an interface of its own (`SpeechRecognizer`); one adapter knows the library ([ADR 0027](0027-outside-tools-behind-adapters.md)).
- It is built as the translation library is ([ADR 0031](0031-on-device-translation-library.md)): a small crate of ours, `core/sharedLogic/speech`, for JNI and for Swift, over source fetched by its commit hash. One script, one Gradle task type and one workflow build both.
- The iOS app links both crates as one library, `core/sharedLogic/device-libraries`. Apart, each brings a Rust standard library, and Apple's linker refuses the second: it takes three routines that unwind the stack, and C++ and Objective-C have two.
- The pinned commit comes after the change of its licence from GPL-3.0 to Apache-2.0.
- The person's language is given to it, never detected.

The specification is in [docs/speech-recognition.md](../speech-recognition.md).

## Alternatives
- **The system's own recognizer** (Android, iOS, macOS, Windows): Linux has none, and on some devices it sends the sound to its maker.
- **whisper.cpp:** better known, but its models take windows of 30 seconds, not a stream, so text while the person speaks means recognizing the same sound again and again.
- **One library for translation and speech everywhere:** one fewer to load, but a change to either would build and risk both on every platform, as it now does on iOS.

## Consequences
- An APK and a desktop package grow by 0.7 to 1.5 MB for each ABI or machine, and take longer to build.
- A crash inside the library, unlike a panic, takes the app down.
- The upstream project is young and has one author; if it stops, the pinned commit keeps building for as long as its repository stays public, since each clean build fetches it, and the interface lets another library take its place.
