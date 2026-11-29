# 0013: Restoring a backup asks which repos to trust

Status: accepted, 2026-11-18. Amends [0003](0003-extension-trust.md) and [0005](0005-user-granted-domains.md).

## Context
Restore inserted every repo of the backup silently and replaced the grants verbatim. A backup file is a new way to pin a repo key, and ADR 0003 says a changed key has "no path in v1". A tampered backup could pin an attacker's key or grant hosts an extension never accepted.

## Decision
- Restore is two steps: core previews the backup's repos against the pinned ones (new, same key, different key), the user picks which to trust, then core restores. A repo whose key does not decode, and `local:`, are never offered or restored.
- The dialog checks same-key repos by default and leaves new and different-key ones unchecked. Checking a different key replaces the pinned one like remove and re-add: the extensions installed under the old key go with their grants.
- An unchecked repo is not restored and the pinned key, if any, stays. Grants of extensions installed from it are dropped.
- Grants are normalised and validated. For an installed extension a grant is restored only when its manifest accepts it (`userDomains`, valid domain). Bad grants are dropped and counted, never fatal; the dialog's result says how many.
- A grant for an extension that is not installed stays pending: a grant row holds no repo. `install` from a trusted repo checks the pending grants against the signed manifest and deletes or normalises those it does not accept. A manual install never inherits them (ADR 0009).
- A stored grant a manifest no longer accepts no longer stops the extension loading: it is skipped.
- All of this lives in `Trust.kt`, the only writer of the repos, extensions and grants tables.

## Consequences
- Restoring on a fresh device keeps a `userDomains` extension's hosts until it is reinstalled; they apply only if the trusted manifest accepts them.
- Grants are not always tied to an installed extension.
- The backup wire format is unchanged.

## Amendment (2026-11-28): new repos start unchecked
- A backup is untrusted input, so a repo this device has never pinned needs the user's tick (issue #369).
