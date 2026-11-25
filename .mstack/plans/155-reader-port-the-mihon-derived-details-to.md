# Reader: port the Mihon-derived details to dev

Issue: #155 (http://localhost:3000/marcosfariasdev/tyba/issues/155)
Branch: `feat/155-reader-mihon-details`

## Goal
The reader on `dev` gets the eight Tier A details of the Mihon comparison (ADR 0069 amendment), which were built on the unmerged `feat/8-image-sources`.

## Approach
Port onto the reader on `dev` (`ui/.../reader`, `core/.../library/Reader.kt`), using the old branch only as a reference: `dev` already has the API, slicing, pairing, preload and retry. Pure logic goes in core with tests.

## Steps

- [ ] Docs: research doc, ADR 0069 amendment, deferred list
- [ ] Core: new prefs (zoom start, background, page chip, tap zones, skip read, fit original), `tapAction`, `missingChapters`, `nextUnreadEntry`, keep awake while reading; tests
- [ ] UI: transition pages, page chip, Open in browser, zoom start and original fit, background, preload gate, tap zones, skip read, settings sheet rows; strings en, pt, zh
- [ ] Tests for the reader UI; STATE; gate
