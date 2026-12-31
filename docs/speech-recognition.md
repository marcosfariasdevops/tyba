# Speech recognition on the device

How Tyba writes down what a person says without sending the sound anywhere. [Voice typing](voice-typing.md) uses it. Why it is built this way: [ADR 0032](adr/0032-on-device-speech-library.md).

## The interface

`SpeechRecognizer` (`core/sharedLogic/src/commonMain/kotlin/voice/SpeechRecognizer.kt`) is all the app sees. Each platform module binds it.

- `available` is false where the library is missing or does not load. `load` then fails too, and nothing else of the app changes.
- `load(directory, group)` reads `<group>.tzf` and `silero_vad.onnx`, unpacked, and gives a `SpeechModel`. A group is a model's languages, such as `en-es-it-pt`. The adapter checks that the files are there.
- `listen(language)` opens a `SpeechSession` in one language, a tag. The library never guesses which language is spoken. A region or script picks a variant where the model has one (`zh-TW` writes traditional characters); otherwise only the first part counts.
- `hear(samples)` takes any number of samples: one channel, 16 kHz, from -1 to 1. It gives all the text so far as a `SpeechText`: `committed` only grows, and `partial` follows it and may still change. On a device much slower than the sound, text comes only at pauses. The whole text is one after the other.
- `finish` makes all of it committed.
- `close` waits for the call at hand, then frees the memory, also in a coroutine that is already cancelled. Closing the model closes its sessions.
- Every failure is a `SpeechException`. Its message names a file or a reason, never what was said.
- Calls about one model and its sessions wait for each other.

## The library

`TinyAsrAdapter` is the only code that knows TinyASR. It speaks to `core/sharedLogic/speech`, a small Rust library around it.

```mermaid
flowchart LR
    A["TinyAsrAdapter"] --> J["JniTinyAsr<br/>Android and desktop"]
    A --> S["LinkedTinyAsr.swift<br/>iOS"]
    J --> R["core/sharedLogic/speech"]
    S --> R
    R --> T["TinyASR at the pinned commit"]
```

- It has the same shape as [the one of translation](translation.md#the-library), panics included, and joins the words into text.
- It works on the thread that calls.
- It leaves out TinyASR's language detector and paragraph model.

## Building it

`scripts/package/device-library.sh speech` builds it, as [for translation](translation.md#building-it), with `:app:androidApp:speechLibrary`, `:app:desktopApp:speechLibrary` and, for iOS, `core/sharedLogic/device-libraries`, which joins the two into one library, in one Xcode build phase ([why](adr/0032-on-device-speech-library.md#decision)). `.github/workflows/device-libraries.yml` writes down an English recording with it on each platform.

To move to another commit, change it in the script and in `docs/licenses/tinyasr.txt`.
