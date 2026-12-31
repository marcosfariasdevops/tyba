#!/bin/sh
# Publishes the model files of on-device translation (publish-models.sh), from TinyTranslate's repository at the commit the app pins.
#   GH_TOKEN=<token> GH_REPO=<owner>/<repo> sh scripts/release/translation-models.sh
set -eu
. "$(dirname "$0")/publish-models.sh"
read_manifest core/sharedLogic/src/commonMain/kotlin/translation/device/ModelManifest.kt

git init -q "$work/upstream"
git -C "$work/upstream" fetch -q --depth 1 https://github.com/dkaraush/tinytranslate "$commit"
git -C "$work/upstream" checkout -q FETCH_HEAD -- models LICENSE

publish_models "On-device translation models" \
    "Model files that Tyba downloads to translate on the device, not a version of the app. TinyTranslate (https://github.com/dkaraush/tinytranslate, commit $commit), Apache-2.0, unchanged."
