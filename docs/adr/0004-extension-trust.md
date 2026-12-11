# 0004: No default scrapers; repos are signed, trusted on first use, and the user controls domains

Status: accepted

## Context
The app is a public release and its legal survival depends on neither shipping nor pointing at scrapers. Extensions are third-party code with network access. Federated platforms such as PeerTube run on thousands of hosts that no signed `domains` list can cover. Backups, links and manual installs are new ways to introduce keys, hosts and code.

## Decision
- **Repos.** A repo publishes `index.json` (`{publicKey, extensions: [{id, name, version, manifest, bundle, signature}]}`) and an Ed25519 key. The signature covers `sha256(manifest.json) || sha256(bundle.js)`, so a repo cannot widen `domains` without re-signing. When adding a repo the user sees the key fingerprint (first 16 bytes of `sha256(publicKey)`, hex in groups of 4) and trusts it once. An update signed with another key is refused; rotation means removing and re-adding the repo. A version that asks for more domains needs approval again.
- **One official repo.** `tyba-official-extensions` is pre-added with its URL and key (no trust step), and nothing is installed by default. It holds only sources for servers the user runs (Jellyfin, Plex, Subsonic, OPDS, Audiobookshelf) and public-domain or openly licensed media from the publisher's own API or feed. Nothing that scrapes a commercial site, bypasses a paywall, DRM or sign-in, or breaks a source's terms. The user can remove it and re-add it in Settings > Extensions. Its key is release-critical: a leak needs an app release with a new key. Scraper extensions live in the separate `tyba-extensions` repo and never in this one.
- **User-granted domains.** A manifest with `userDomains: true` may have empty `domains`. The user adds hosts (validated like manifest domains) and a `server` setting also grants its host. The allowlist is the signed `domains` plus the grants, stored per extension on the device; a repo update cannot add, see or remove them. The extension reads them from the frozen `grants.domains`. Grants to an extension without `userDomains` are refused. Items of federated extensions carry the host in their id (`host/...`).
- **Manual install.** Settings > Extensions > Install manually takes a zip, jar, tar, tar.gz or pasted text with `manifest.json` and the bundle, checked like a repo install but unsigned, after a warning and approval of every listed domain. It hangs off a keyless `local:` repo row that is never fetched, listed or backed up. It has no updates; installing again replaces it. An id installed from a repo is refused.
- **Restore.** Restoring a backup previews its repos against the pinned ones (new, same key, different key) and the user ticks which to trust; only same-key repos start ticked. Ticking a different key replaces the pinned one like remove and re-add, taking the old extensions and their grants. An unticked repo is not restored and its extensions' grants are dropped. Grants are normalised and validated, bad ones dropped and counted. A grant for a not-yet-installed extension stays pending until a trusted repo installs it and its signed manifest accepts it; a manual install never inherits pending grants. `Trust.kt` is the only writer of the repos, extensions and grants tables.
- **Outside the app.** Image URLs load only over http(s), and local files only under the download folders and the app cache. A link from an extension, a peer or a backup opens in the system only if it is an http(s) address with a host, and an HLS variant or audio URI must be one too.

## Alternatives
- **No default repo, suggest a URL in onboarding:** the user still trusts a key by hand for sources that need no warning.
- **Bundle extensions in the app:** updates wait for app releases and the sandbox and signing are skipped.
- **Pre-add `tyba-extensions`:** shipping scrapers is what this decision avoids.
- **Wildcard domains for federated sources:** guts the allowlist.

## Consequences
- A first run without the official repo has nothing until the user adds one.
- Trust in a manual extension rests on the user alone; the allowlist and sandbox still apply.
- Manual extensions do not travel in backups or sync.
- The official repo must keep to its admission rule: one scraper in it undoes why it ships.
