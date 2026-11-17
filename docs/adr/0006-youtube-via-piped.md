# 0006: YouTube goes through user-added Piped instances

Status: accepted, 2026-11-17. Refines [0005](0005-user-granted-domains.md).

## Context
Talking to YouTube directly means posing as one of its own clients on a private API and running its player JS, which breaks often. [Piped](https://github.com/TeamPiped/Piped) instances already do that and serve a stable public JSON API, with media and images proxied through the instance.

## Decision
- The `youtube` extension (in `tyba-extensions`) calls only Piped API hosts the user adds (`userDomains: true`, empty `domains`).
- Unlike federated sources, every instance serves the same content, so ids stay bare YouTube ids (video id, `UC…` channel id), not `host/…`. That matches the subscriptions the YouTube imports store.
- The extension tries the user's instances in order and falls through on errors.

## Consequences
- YouTube needs a working Piped instance. Public ones are often down or bot-blocked by YouTube, so self-hosting is the reliable setup and onboarding has to say so.
- Stream and thumbnail URLs point at the instance's proxy, so playback never contacts YouTube directly; the instance sees what the user watches.
