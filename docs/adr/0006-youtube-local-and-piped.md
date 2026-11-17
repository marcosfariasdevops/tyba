# 0006: YouTube extracts locally, Piped instances are opt-in

Status: accepted, 2026-11-17. Refines [0005](0005-user-granted-domains.md).

## Context
The `youtube` extension (in `tyba-extensions`) can get YouTube data two ways: by calling YouTube's InnerTube API itself, as LibreTube's local mode and FreeTube do, or through a [Piped](https://github.com/TeamPiped/Piped) instance that does it on a server. Public Piped instances are often down or bot-blocked by YouTube.

## Decision
- By default the extension extracts locally, calling only `youtube.com` (its signed `domains`). The ANDROID_VR player client gives direct stream URLs and live HLS without running YouTube's player JS.
- The manifest also sets `userDomains: true`. A Piped API host the user adds is their opt-in to route through it: instances are tried in order, then local extraction as the fallback.
- Unlike federated sources, every backend serves the same content, so ids stay bare YouTube ids (video id, `UC…` channel id), not `host/…`. That matches the subscriptions the YouTube imports store.
- This is extension code, not app code: ADR 0002/0003 stand.

## Consequences
- Local mode depends on pinned client versions and YouTube's response layout. When YouTube changes them, the fix is an extension update, not an app release.
- Signed-out YouTube has no usable home or trending feed, so `feed` is empty unless a Piped instance is added.
- Upload dates for older items are approximate ("3 months ago"); the newest come exact from the channel's RSS feed.
- Through Piped, playback goes via the instance's proxy, so the instance sees what the user watches. Locally, YouTube does.
