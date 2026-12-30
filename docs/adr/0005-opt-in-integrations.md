# 0005: Third-party services are built-in, off by default and as private as the API allows

Status: accepted

## Context
Several public services help with media without being content sources: SponsorBlock and DeArrow, Return YouTube Dislike, AniSkip, and the AniList and MyAnimeList trackers. They are two HTTP calls each, so built-in clients are lighter than extensions with new capabilities and settings UI. Each one tells a server something about what the user does.

## Decision
- Each integration is a built-in client, off by default, sending nothing while off, with its own server URL so a mirror or self-hosted instance works.
- The settings text states what each one sends.
- Where an API offers a hash-prefix endpoint, only the prefix leaves the device; the one that cannot says so.
- Trackers get what the user does and give nothing back by themselves. Their lists are read only for an import the user starts, once each time, and tokens stay on the device.
- Each person signs in to a tracker with a client of their own, whose id they paste once. The project registers none, and never asks for a client secret.

The specification, with default servers and keys, is in [docs/extensions.md](../extensions.md).

## Alternatives
- **One extension per service:** a new capability and settings UI for two calls.
- **Always-on with an opt-out:** tells servers what the user watches before they chose.
- **One client registered by the project:** both services tie a client to one redirect per platform and one owner, so every fork and self-built copy would share, or lack, the project's.
- **Two-way tracker sync:** no clear owner of conflicting data. An import has one: what is here stays, and the lists only fill in what it lacks.
- **Import from files alone:** no account needed, but a service need not offer a file, and AniList documents nothing of its own.

## Consequences
- Core holds YouTube URL parsing and small JSON clients; a server API change is an app release.
- Turning an integration on tells its server what the user browses or watches.
- The first sign-in to a tracker takes a visit to its developer page.
- The sign-in comes back over plain HTTP on the loopback address. The app holds the port on both loopback addresses before the page opens and while it waits, so another program that has either makes the sign-in fail instead of receiving the answer. Once it stops waiting, a page still open in the browser reaches whoever holds the port then.
