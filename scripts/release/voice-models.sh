#!/bin/sh
# Publishes the model files of voice typing (publish-models.sh), from TinyASR's Hugging Face repository at the revision the app pins.
#   GH_TOKEN=<token> GH_REPO=<owner>/<repo> sh scripts/release/voice-models.sh
set -eu
. "$(dirname "$0")/publish-models.sh"
read_manifest core/sharedLogic/src/commonMain/kotlin/voice/VoiceModelManifest.kt

# why: never the author's GitHub repository, which has other bytes under some of the same names
source=https://huggingface.co/TelegramMessenger/TinyASR
mkdir -p "$work/upstream/models"
{ echo LICENSE; sed 's/^\([^ ]*\) .*/models\/\1/' "$work/files"; } | while read -r path; do
    curl -fsSL --retry 5 -o "$work/upstream/$path" "$source/resolve/$commit/$path"
done
# why: the voice detector is Silero's, under MIT, whose notice goes with every copy, and the author's repository does not have it
cp docs/licenses/silero-vad.txt "$work/upstream/LICENSE-silero-vad"

publish_models "On-device voice typing models" \
    "Model files that Tyba downloads to turn speech into text on the device, not a version of the app. TinyASR ($source, revision $commit), Apache-2.0 (LICENSE), and in silero_vad.onnx.gz Silero VAD (https://github.com/snakers4/silero-vad), MIT (LICENSE-silero-vad), unchanged."
