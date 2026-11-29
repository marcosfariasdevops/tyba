---
id: 002.1
title: Regenerate the ADR index and share the language list
wave: 002
depends_on: [001.1, 001.2, 001.3]
---

## Goal
Finish the batch's shared bits after all three features are merged:
- Regenerate `docs/adr/README.md` so it lists 0116, 0117 and 0118. The siblings could not, without colliding on the same lines.
- Replace the temporary copy of the language list in `TitlesLanguageRow.kt` (plan 001.2) with `Language.kt`'s `CAPTION_LANGUAGES`.

## Scope
Only the index and the list deduplication. No behaviour change. No issue of its own: commits carry `Refs #428`.

## Files
- `docs/adr/README.md`
- `sharedUI/src/commonMain/kotlin/Language.kt` (`CAPTION_LANGUAGES`: `private` → `internal`)
- `sharedUI/src/commonMain/kotlin/TitlesLanguageRow.kt`

## Steps
1. Run `sh scripts/check/adr-index.sh > docs/adr/README.md`. Check that the diff only adds the rows for 0116, 0117 and 0118. If a Status line now reads "superseded", fix that ADR's Status line, not the index.
2. In `Language.kt`, change `private val CAPTION_LANGUAGES` to `internal val CAPTION_LANGUAGES`. In `TitlesLanguageRow.kt`, delete the private `TITLE_LANGUAGES` copy and its `// shortcut:` comment, and use `CAPTION_LANGUAGES`.
3. Run `tyba-gradle spotlessApply`. Commit `docs(adr): index 0116 to 0118` and `refactor(languages): one list of offered languages`, each with `Refs #428`.

## Acceptance
```sh
sh scripts/check/adr-index.sh | diff - docs/adr/README.md
grep -q '0116-reading-languages-are-ordered.md' docs/adr/README.md
grep -q '0117-titles-language-per-source.md' docs/adr/README.md
grep -q '0118-aniskip-read-only-opt-in.md' docs/adr/README.md
! grep -q 'TITLE_LANGUAGES' sharedUI/src/commonMain/kotlin/TitlesLanguageRow.kt
tyba-gradle :sharedUI:jvmTest --tests '*ExtensionTitlesLanguageTest' --tests '*ReadingLanguagesOrderTest'
tyba-gradle :testing:jvmTest --tests '*ArchitectureTest'
tyba-gradle spotlessCheck
tyba-gradle :sharedUI:detekt :sharedUI:detektMainJvm :sharedUI:detektTestJvm
tyba-gradle :sharedUI:lint
```

## Risks
- If a sibling named its ADR file differently from its plan, use the real names from `ls docs/adr/011[6-8]-*` in the grep lines.
- `scripts/check/docs.sh` (CI) also checks backticked paths in the new ADRs. If one names a path that does not exist, fix the ADR text.
