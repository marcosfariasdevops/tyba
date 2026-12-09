# 0120: One official extension repo, pre-added

Status: accepted, 2026-11-27. Issue #322. Amends [0003](0003-extension-trust.md): the app now ships one repo.

## Context
ADR 0003 ships no repo, so a first run is empty until the user finds a repo URL. That keeps the app clear of scrapers, but it also hides the sources that carry no legal risk at all: servers the user runs with their own media, and public-domain works.

## Decision
- **The app ships one repo pre-added: `tyba-official-extensions`.** It carries the repo's `index.json` URL (`https://marcosfariasdevops.github.io/tyba-official-extensions/index.json`, the repo's GitHub Pages, published by its release workflow) and its Ed25519 public key, so this repo needs no trust-on-first-use step. Updates signed with another key are refused, as for any repo.
- **Admission rule.** The official repo only holds extensions for (1) servers the user runs with their own content (Jellyfin, Plex, Subsonic, OPDS, Audiobookshelf), and (2) public-domain or openly licensed media from the publisher's own API or feed (Project Gutenberg, LibriVox, the Internet Archive's public-domain collections). An extension that mixes licences filters to the open ones. Nothing that scrapes a commercial site, works around a paywall, DRM or sign-in, or breaks a source's terms for automated clients. The rule lives in that repo's README and is checked in review.
- **Nothing is installed by default.** The user picks extensions from the repo, as from any other.
- **The user can remove the repo** and re-add it with one action in Settings > Extensions.
- Every other repo works as ADR 0003 says: added by URL, trusted on first use.

- **The URL moved with the forge (#533).** The repo started on GitLab Pages (`https://marcosfariasdev.gitlab.io/tyba-official-extensions/index.json`), which now only redirects. The key is unchanged. At every start the app moves a repo row stored under the old URL, and the extensions installed from it, to the new URL; a repo the user removed stays removed.

## Alternatives
- **No default repo, suggest the URL in onboarding.** Keeps 0003 whole, but the user still has to trust a key by hand for sources that need no warning.
- **Bundle the extensions in the app.** Updates would wait for app releases, and the sandbox and signing would be skipped for them.
- **Ship `tyba-extensions` pre-added.** It holds sources that scrape commercial sites; shipping it is what 0003 exists to avoid.

## Consequences
- The official repo's signing key is now a release-critical secret: a leak lets anyone sign into every install. Rotation still has no path (ADR 0003), so a leaked key means an app release with the new key.
- The official repo has to stay to its rule: one scraper in it would undo the reason it ships.
- First run can offer the official extensions instead of an empty screen.
