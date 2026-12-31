# Voice typing

Speaking into a text field instead of typing. The sound is turned into text on this device and is neither sent nor kept.

## In a field

A field for words has a microphone at its end, beside the clear button. `VoiceTextField` is the text field with one and [search bars](ui.md) have their own; both use `VoiceButton` and `VoicePanel` (`app/ui-core/src/commonMain/kotlin/core/VoicePanel.kt`). A field for a password, PIN, key, address, number or code (a group rule's pattern too), and an extension's own settings, stay a plain `OutlinedTextField`.

- **Listening.** The microphone turns into a stop button, and a bar says "Listening", how loud it is and the language, which opens the languages that are here. The choice lasts until the app closes. The bar is under its field, scrolled into view; for a search bar of the page it is over the page, at the bottom.
- **Text** goes at the cursor (after a selection), with the spaces it needs (`SpokenText`). Each new version replaces the one before. Typing around it goes on, with the cursor where the person put it; changing what was said closes the microphone.
- **One field at a time.** The microphone of another field closes this one, which still gets its last words. Leaving the field's screen or the app closes it, and so does a player, reader or media viewer that opens over the page.
- **First use** asks before it downloads, with the size, and says when the connection is metered. The download goes on when the field is left. When it is over, a second press listens.
- **Problems** (a metered connection, a download that stopped, a file that is not the expected one, no microphone, one that was lost) are said in the same place, with what to do.
- **No permission.** On Android and iOS the first press has the system ask; a refusal opens a dialog that leads to the system's settings. [Each system's own rules](platforms.md#microphone).

`VoiceTyping` (`core/sharedLogic/src/commonMain/kotlin/voice/VoiceTyping.kt`) holds all of it as one `VoiceSession`; `App` gives it to the fields through `LocalVoiceTyping`, which is null while voice typing is off or the [library](speech-recognition.md) is missing, and then no field has a microphone.

## Settings

Settings › Artificial intelligence › Voice typing, whether or not AI is used: the switch, the languages that are here with their size and a way to remove them, the languages to add, the one to start in (the app's own unless picked) and import from files. Without the library the page is not offered.

## Models

`VoiceModels` (`core/sharedLogic/src/commonMain/kotlin/voice/VoiceModels.kt`) keeps the files of [TinyASR](https://huggingface.co/TelegramMessenger/TinyASR) (Apache-2.0), and with them [Silero VAD](https://github.com/snakers4/silero-vad) (MIT, [licence](licenses/silero-vad.txt)), the voice detector. A model has one or more languages, which are downloaded and removed together, and a language is in one model: Portuguese, English, Spanish and Italian share one. Chinese of Hong Kong and Macau is Cantonese, which has its own. Every model also needs the voice detector (`silero_vad.onnx.gz`, 1.9 MB), which goes with the last model. Portuguese is 34.1 MB to download.

The download, its check, going on after a stop, metered connections, problems, import, the folder and the backup work as for [translation](library.md#models-on-this-device), through the same `ModelStore`. What differs:

- **Addresses.** Each file is asked of the app's own release `speech-models-1` ([platforms](platforms.md#build-details)), then of the author's Hugging Face repository at a pinned revision. The release also holds both licences. The author's GitHub repository is not an address: it has other bytes under some of the same names.
- **Files.** `VoiceModelManifest.kt` has the size and the SHA-256 of 37 models and the voice detector. The author's older Persian model (`en-fa`), the language detector and the paragraph model are left out.
- **Import** takes the packed `.tzf.gz` and `silero_vad.onnx.gz`; the engine loads them unpacked.
