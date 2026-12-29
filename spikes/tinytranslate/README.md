# TinyTranslate on a phone (#2335)

Throwaway. A small iOS app that times [TinyTranslate](https://github.com/dkaraush/tinytranslate) (Apache-2.0) on a real phone. `build.sh` (macOS) clones it at a
pinned commit, builds the Rust library for iOS, bundles the English and Japanese into Portuguese packs and writes an unsigned `dist/tinytranslate-test.ipa`.
`.github/workflows/tinytranslate-spike.yml` runs it on this branch. Never merged.
