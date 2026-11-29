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

## Repo format (implemented in `:core` `Signing.kt`)
- `index.json` holds `{publicKey, extensions: [{id, name, version, manifest, bundle, signature}]}`. `publicKey` is a base64 raw Ed25519 key. `manifest` and `bundle` are paths relative to the index.
- `signature` is a base64 Ed25519 signature over `sha256(manifest.json) || sha256(bundle.js)`. It covers the manifest, so a repo can't widen `domains` without re-signing.
- The fingerprint shown for TOFU is the first 16 bytes of `sha256(publicKey)`, as hex in groups of 4.

## Update (2026-11-26): image URLs
The image loader accepts only http(s) URLs, and local files only under the download folders and the app cache. One Coil interceptor checks every request; anything else shows as a broken image (#199).

## Update (2026-11-27): one official repo
The app now ships one repo pre-added, `tyba-official-extensions`, limited to own-server and public-domain sources ([0107](0107-official-extension-repo.md)). Every other repo is still added by URL and trusted on first use.

## Update (2026-11-28): links opened outside the app
A link from an extension, a peer or a backup opens in the system only when it is an http(s) address with a host (`openWeb`). An HLS variant or audio URI from a master playlist must be one too, or mpv opens the master URL instead (#366).
