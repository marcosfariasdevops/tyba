# 0009: Users can install an unsigned extension by hand

Status: accepted, 2026-11-18. Amends [0003](0003-extension-trust.md).

## Context
Extension authors testing a build, and users given an extension as files, have no repo to add. Running a signed repo just to try one bundle is a lot of setup.

## Decision
- Settings › Extensions › Install manually takes a `.zip`/`.jar`, `.tar` or `.tar.gz` holding `manifest.json` and the bundle `.js` (a lone `.js`, else `index.js`, preferring `dist/`), or both pasted as text. The archive type is read from its bytes, not its name.
- The manifest is checked as for a repo install (`requireLoadable`). There is no signature.
- Before install the user sees a warning that no repo vouches for the code, and approves every domain the manifest lists.
- Such extensions hang off a keyless `local:` repo row (the `extensions.repoUrl` foreign key needs one). It is never fetched, never listed as a repo, and left out of backups.
- No updates: installing again replaces the extension, approving any new domains. An id installed from a repo is refused until it is uninstalled.

## Consequences
- Trust in a manual extension rests on the user alone. The domain allowlist and the sandbox still apply.
- A backup restored on another device does not bring manual extensions; they are reinstalled by hand.
