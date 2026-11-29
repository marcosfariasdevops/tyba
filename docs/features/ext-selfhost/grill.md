# Grill: ext-selfhost (#323, then #322)

Batch base: `feat/322-ship-the-official-extension-repo-pre-add` (PR #325), already merged with `origin/dev`. The decisions are ADR 0121 (#323, settings) and ADR 0120 (#322, official repo); read both, they are the spec.

## Questions and answers

1. Where is the official repo's `index.json` published?
   GitLab Pages of the public mirror: `https://marcosfariasdev.gitlab.io/tyba-official-extensions/index.json`. Publishing it is work in the `tyba-official-extensions` repo, not here.
2. Its Ed25519 public key (base64, 32 bytes, derived from the repo's signing key): `YWMBT5N16kYiNiggoVWeCOisk4KEmsg5DGfS5k+fG6E=`.
3. One batch or one PR per issue? One batch, both issues in PR #325; #323 first, then #322.

## Assumptions

- Extension API goes 1.32.0 -> 1.33.0 (1.32.0 added RECAP in #394). Follow the version-assert pattern of the `ApiV*Test` files and `ChatTest`.
- `server` grants its host only for a manifest with `userDomains: true`; removing or changing the value drops the old grant. IP literals (v4, v6) and single-label names are accepted only through a `server` setting, matched exactly.
- `secret` values are stored with the extension's secrets and travel only in encrypted backups (ADR 0086); never logged, never in plain backups.
- The settings screen warns (does not block) when a `secret` would go to an `http` server outside a private network.
- The harness mirrors the three types: `--setting key=value` for `record` and `replay`.
- #322: the official repo is pre-added on first run and on upgrade, with its key pinned (no trust-on-first-use prompt). If the user removes it, it stays removed (a persisted flag) until they re-add it with one action in Settings > Extensions. Nothing is installed by default. A fetch failure of the official repo (Pages not live yet) must not show as an error loop or block the app; it behaves like any unreachable repo.
- New strings go in new `strings_<topic>.xml` files (values, values-pt, values-zh).
- `docs/adr/README.md` is already regenerated for 0120/0121; plans must not touch it.
