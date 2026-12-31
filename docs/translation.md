# Translation on the device

How Tyba translates without sending the text anywhere: the interface the rest of the app uses and the library behind it. Why it is built this way: [ADR 0031](adr/0031-on-device-translation-library.md). Translation through an AI provider is in [library.md](library.md#translation-providers).

## The interface

`DeviceTranslator` (`core/sharedLogic/src/commonMain/kotlin/translation/device/DeviceTranslator.kt`) is all the app sees. Each platform module binds it.

- `available` is false where the library is missing or does not load. `load` then fails too, and nothing else of the app changes.
- `load(directory, languages)` reads the model files of one direction and gives a `TranslationModel`, which holds about 65 MB until `close`. Languages are tags: the first part names the files, and a region or script of the target picks its variant (`pt-PT`, `zh-Hant`).
- `translate(texts)` gives the translations in the same order, one text at a time. Cancelling it stops after the text it is at. Blank text comes back as it is.
- `close` waits for the text at hand, then frees the memory, also in a coroutine that is already cancelled.
- Every failure is a `DeviceTranslationException`. Its message names a file or a reason, never the text.

A direction needs five files in the directory, unpacked: `core.ttpack`, `<source>.ttpack`, `<source>_in.ttpack`, `<target>.ttpack` and `<target>_out.ttpack` (`modelFiles`). The adapter checks that they are there. Whoever puts them there checks what they hold, since the library reads them as they are.

Its search keeps the four best candidates of each word, the slower and better of the two settings that were measured ([#2343](https://github.com/marcosfariasdevops/tyba/issues/2343)).

Its one caller is `DeviceTranslation` (`core/sharedLogic/src/commonMain/kotlin/translation/device/DeviceTranslation.kt`), which keeps the last direction loaded for 30 seconds. What the person sees of it is in [library.md](library.md#this-device).

## The library

`TinyTranslateAdapter` is the only code that knows TinyTranslate. It speaks to `core/sharedLogic/translation`, a small Rust library around it.

```mermaid
flowchart LR
    A["TinyTranslateAdapter"] --> J["JniTinyTranslate<br/>Android and desktop"]
    A --> S["LinkedTinyTranslate.swift<br/>iOS"]
    J --> R["core/sharedLogic/translation"]
    S --> R
    R --> T["TinyTranslate at the pinned commit"]
```

- It holds the calls of both bridges (`src/jni.rs`, and `src/c_api.rs` with `include/tybatranslation.h`), turns a panic into an error, and silences the message of a panic, which can quote the text.
- It uses half of the processors, at most four, and TinyTranslate's own search width.
- Swift gives Kotlin the calls on iOS, as it does for the WireGuard client, because a Linux host cannot generate a Kotlin view of C functions and the gate compiles the iOS code there.

## Building it

`scripts/package/device-library.sh translation` fetches TinyTranslate at the commit it names and builds the library for one target; the same script builds the one of [speech recognition](speech-recognition.md). It needs `git` and [Rust](https://rustup.rs), which installs the compiler version of `core/sharedLogic/translation/rust-toolchain.toml` by itself, and for Android the NDK.

| Platform | Who runs it | Where the library goes |
|---|---|---|
| Android | `:app:androidApp:translationLibrary`, when an APK is built | `lib/<abi>` of the APK, for the four ABIs |
| Linux, Windows, macOS | `:app:desktopApp:translationLibrary`, when a package is built or `:app:desktopApp:run` starts | the app resources, for the machine that builds |
| iOS | a build phase of `app/iosApp/Tyba.xcodeproj` | linked into the app, in one library with [speech recognition](speech-recognition.md#building-it) |

- Compiling and testing the app need neither Rust nor the NDK. The hot run and the tests have no library, so there `available` is false.
- `.github/workflows/device-libraries.yml` builds both libraries for every platform when one changes, and translates a sentence with real model files on each one: on the five desktop runners, on an Android emulator and on an iOS simulator. The emulator loads the libraries of `x86_64` and `x86`; for the two ARM ABIs only the crate's own tests run there. The same workflow runs `JniTinyTranslateTest`, which the gate skips.
- Each desktop package is checked where it is built, since a library that does not load only shows as unavailable: `device-library.sh translation check` loads the one inside it into Java. The Flatpak builds its own in the Fedora image, so `.github/actions/flatpak` runs the check in the sandbox, with the app's own Java.
- By hand: `device-library.sh translation desktop build/translation/desktop`, `device-library.sh translation models build/translation/models`, then `device-library.sh translation check` with both folders.
- To move to another commit, change it in the script and in `docs/licenses/tinytranslate.txt`. The model files are pinned to a commit too, and the two move together.
