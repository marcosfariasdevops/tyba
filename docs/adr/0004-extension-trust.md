# 0004: No default scrapers; repos are signed, trusted on first use, and the user controls domains

Status: accepted

## Context
The app is a public release and must neither ship nor point at scrapers. Extensions are third-party code with network access. Federated platforms such as PeerTube run on thousands of hosts that no signed domain list can cover. Backups and manual installs are new ways to introduce keys, hosts and code.

## Decision
- Repos are signed; the user trusts a repo's key once, and a change of key is refused until the repo is removed and re-added.
- The signature covers the manifest and the bundle, so a repo cannot widen an extension's domains without re-signing.
- One official repo is pre-added and installs nothing by default; it admits only user-run servers and openly licensed media. Any other repo is one the user adds.
- In the introduction, pressing Install on a row of the official repo approves the domains the row names, all of the extension's. It holds only for the official address under the key built into the app and a first install: any other domain, the hidden browser, any other repo and every later change of domains asks first.
- The user, not the repo, grants extra hosts, and only to extensions that declare they take them.
- The hidden browser needs approval as a new domain does, on a first install or an update that adds it, from a repo or by hand. A restored or synced extension keeps its approval.
- Manual installs are unsigned, after a warning, and never travel in backups; restoring a backup asks which repos to trust.
- One module writes the trust tables, and links and images leaving the app are limited to http(s).

The specification is in [docs/extensions.md](../extensions.md).

## Alternatives
- **No default repo:** the user trusts a key by hand even for sources that need no warning.
- **Bundle extensions in the app:** updates wait for app releases and the sandbox and signing are skipped.
- **Pre-add a repo that holds scrapers:** the app would then ship scrapers.
- **The domain question for the official repo in the introduction too:** it repeats what the row says, once per source.
- **Approve by the repo's address alone:** another key pinned for that address would inherit the approval.
- **Wildcard domains for federated sources:** guts the allowlist.

## Consequences
- A first run without the official repo has nothing until the user adds one.
- Trust in a manual extension rests on the user alone.
- The official repo must keep to its admission rule.
- A row of the introduction never cuts its domains short.
