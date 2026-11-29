# 0007: SponsorBlock and DeArrow are built-in, opt-in integrations

Status: accepted, 2026-11-18. Amends [0002](0002-extension-format.md) (the `segments` hook stays) and the PRD's "segment provider extension hook". Extended by [0118](0118-aniskip-read-only-opt-in.md): AniSkip.

## Context
[SponsorBlock](https://sponsor.ajay.app) (skip segments) and [DeArrow](https://dearrow.ajay.app) (crowd-sourced titles and thumbnails) are public, CC BY-NC-SA crowd databases keyed by YouTube video id. They are not content sources and they do not scrape. Shipping them as extensions would need a new `branding` capability and per-extension settings UI, for what are two HTTP calls.

## Decision
- The app has a **Third-party integrations** settings page. Each integration is off by default and has its own server URL, so a mirror or self-hosted instance works.
- An item counts as a YouTube video when its `url` is a YouTube watch, shorts, live or `youtu.be` URL. Core never reads a source or extension id for this.
- Lookups use the hash-prefix endpoints: only the first 4 hex characters of `sha256(videoId)` leave the device, never the id.
- SponsorBlock segments are merged with segments from extensions declaring `segments`. The per-category action (skip, ask, ignore) and colour live on the integrations page and apply to both.
- DeArrow replaces titles and thumbnails in lists and the player, only for submissions that are locked or have votes >= 0. Without a usable submission the original stays.

## Consequences
- Core holds YouTube URL parsing and two small JSON clients. A server API change is an app release, not an extension update.
- Turning an integration on tells its server, by hash prefix, what the user browses and watches.
