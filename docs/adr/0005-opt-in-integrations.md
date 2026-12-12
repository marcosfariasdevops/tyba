# 0005: Third-party services are built-in, off by default and as private as the API allows

Status: accepted

## Context
Several public services help with media without being content sources: SponsorBlock and DeArrow, Return YouTube Dislike, AniSkip, and the AniList and MyAnimeList trackers. They are two HTTP calls each, so built-in clients are lighter than extensions with new capabilities and settings UI. Each one tells a server something about what the user does.

## Decision
- Each integration is a built-in client, off by default, sending nothing while off, with its own server URL so a mirror or self-hosted instance works.
- The settings text states what each one sends.
- Where an API offers a hash-prefix endpoint, only the prefix leaves the device; the one that cannot says so.
- Trackers are write-only: nothing a tracker holds is read back, and tokens stay on the device.
- Routing YouTube through a Piped instance is an extension feature the user opts into by adding a host.

The specification, with default servers and keys, is in [docs/extensions.md](../extensions.md).

## Alternatives
- **One extension per service:** a new capability and settings UI for two calls.
- **Always-on with an opt-out:** tells servers what the user watches before they chose.
- **Two-way tracker sync:** no clear owner of conflicting data.

## Consequences
- Core holds YouTube URL parsing and small JSON clients; a server API change is an app release.
- Turning an integration on tells its server what the user browses or watches.
- A build without client ids has no tracker login.
