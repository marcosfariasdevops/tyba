# Voice typing

The speech models that turn what a person says into text on this device. No screen uses them yet.

## Models

`VoiceModels` (`sharedLogic/src/commonMain/kotlin/voice/VoiceModels.kt`) keeps the files of [TinyASR](https://huggingface.co/TelegramMessenger/TinyASR) (Apache-2.0), and with them [Silero VAD](https://github.com/snakers4/silero-vad) (MIT, [licence](licenses/silero-vad.txt)), the voice detector. A model has one or more languages, which are downloaded and removed together, and a language is in one model: Portuguese, English, Spanish and Italian share one. Chinese of Hong Kong and Macau is Cantonese, which has its own. Every model also needs the voice detector (`silero_vad.onnx.gz`, 1.9 MB), which goes with the last model. Portuguese is 34.1 MB to download.

The download, its check, going on after a stop, metered connections, problems, import, the folder and the backup work as for [translation](library.md#models-on-this-device), through the same `ModelStore`. What differs:

- **Addresses.** Each file is asked of the app's own release `speech-models-1` ([platforms](platforms.md#build-details)), then of the author's Hugging Face repository at a pinned revision. The release also holds both licences. The author's GitHub repository is not an address: it has other bytes under some of the same names.
- **Files.** `VoiceModelManifest.kt` has the size and the SHA-256 of 37 models and the voice detector. The author's older Persian model (`en-fa`), the language detector and the paragraph model are left out.
- **Import** takes the packed `.tzf.gz` and `silero_vad.onnx.gz`; the engine loads them unpacked.
