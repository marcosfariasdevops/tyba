---
id: 003.1
title: Regenerate the ADR index for 0119
wave: 003
depends_on: [001.1, 002.1]
---

## Goal
Add ADR 0119 (plan 001.1) to `docs/adr/README.md`. The index is generated, so the feature plans left it alone.

## Scope
Only `docs/adr/README.md`, with no behaviour change. Commits carry `Refs #388` (the hook adds it). Issue #388 is already closed by plan 002.1.

## Files
- `docs/adr/README.md`

## Steps
1. Run `sh scripts/check/adr-index.sh > docs/adr/README.md`.
2. Check with `git diff docs/adr/README.md` that the only change is the new row `| [0119](0119-one-row-per-entry.md) | One row per entry, with every translation's flag | Accepted |`. If another row's state changed, fix that ADR's Status line instead, then regenerate. For example, a Status line in 0089, 0114 or 0116 that now reads like "superseded" should only say "Amended by".
3. Commit `docs(adr): index 0119`.

## Acceptance
```sh
sh scripts/check/adr-index.sh | diff - docs/adr/README.md
grep -q '0119-one-row-per-entry.md' docs/adr/README.md
./gradlew :testing:jvmTest --tests '*ArchitectureTest'
./gradlew spotlessCheck
```

## Risks
- If plan 001.1 named the ADR file differently, use the real name from `ls docs/adr/0119-*` in the grep line.
- `scripts/check/docs.sh` (CI only, not run here) also checks the backticked paths in ADR 0119. If CI flags one, fix the ADR's text in this plan.
