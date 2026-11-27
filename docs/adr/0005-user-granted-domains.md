# 0005: Users can grant domains to federated-source extensions

Status: accepted, 2026-11-17. Extends [0003](0003-extension-trust.md).

## Context
Federated platforms such as PeerTube run on thousands of independent hosts. A signed, fixed `domains` list can't cover them, and a wildcard would gut the allowlist.

## Decision
- A manifest may set `userDomains: true`. Its `domains` may then be empty.
- The user adds hosts (for example a PeerTube instance) to that extension. Each host is a grant the user makes, and it is validated like a manifest domain.
- The allowlist is the signed `domains` plus the user's grants. Grants are stored per extension on the device. A repo update can't add, see or remove them; only the user can.
- The extension reads its grants from a frozen `grants.domains` array.
- Grants to an extension without `userDomains` are refused.

## Consequences
- A federated extension does nothing until the user adds a host, so onboarding asks for one.
- Items from such extensions carry the host in their id (`host/…`), so each call knows which grant to use.
- The app needs a UI to add and remove grants (with the library step).

## Update (2026-11-27): server settings
A `server` setting also grants its host, and may name an IP literal or a single-label LAN name, matched exactly ([0108](0108-server-text-and-secret-settings.md)).
