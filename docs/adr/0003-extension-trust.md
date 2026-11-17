# 0003: No default sources; repos trusted on first use

Status: accepted, 2026-11-17.

## Context
The app is a public release, and its legal survival depends on not shipping or pointing at scrapers. Extensions are third-party code with network access.

## Decision
- The app ships **no extensions and no default repo**. The user adds a repo URL.
- A repo publishes `index.json` (extensions, versions, hashes, manifests) and an Ed25519 public key. Every bundle is signed with that key.
- When adding a repo, the user sees the key fingerprint and trusts it once (TOFU). Updates signed with a different key are refused.
- A new version that asks for **more domains** than the installed one needs approval again.
- Extension code never lives in the `tyba` repo. The first extensions (PeerTube, then YouTube) live in `tyba-extensions`, to be renamed or moved to a separate group before going public.

## Consequences
- First run is empty until the user adds a repo, so onboarding has to explain this.
- Repo key rotation has no path in v1. A rotated key means removing and re-adding the repo.
