# Grill: feedback-net-slots (umbrella #221)

Items: #199, #200, #211, #219, #210. #209 was closed (its intent was #210). #182 is out of scope.

## Q1 #211 scope and approach — answered
Bundle `wireproxy` (Go, ISC), a userspace WireGuard client that exposes a local SOCKS5/HTTP proxy on 127.0.0.1. `AppNetwork` (ADR 0024) uses it as its upstream, so extensions, images (Coil), Media3 and, through the existing loopback bridge, mpv and ffmpeg all go through the tunnel. App traffic only, no system VPN. Desktop and Android in this batch. Import configs from files; QR import is a separate follow-up issue (file it). New ADR next to 0024.

## Q2 #211 when to switch servers — answered
After 3 consecutive refusals (HTTP 429/403) from the same source, move to the next configured server (round robin) and retry the call once. A tunnel that cannot connect fails the request (fail closed, no direct fallback, as in ADR 0024). Configs are device-only (`device.*` prefs), never in a backup.

## Q7 #211 GotaTun vs wireproxy — answered
User asked about Mullvad's GotaTun (Rust, BSD-3, BoringTun fork). It drives a TUN device (setcap on Linux, VpnService on Android), so app-only use would need our own smoltcp + SOCKS layer in Rust plus a Rust/NDK build. Decision: wireproxy now, behind a small `Tunnel` interface (start, switch server, local port); the ADR records GotaTun as the planned replacement once it has a no-TUN mode or a bridge.

## Q5 #199 image URL rule — answered
Accept only http(s) image URLs from extensions, checked in one place (the image fetcher). Local files are accepted only from the app's own download and cover folders. Anything else is treated as a broken image.

## Q4 + Q8 #210 weekly slot — answered
- Slot detection: at least 4 of the last 6 uploads on the same weekday within ±2 h of the same time, in local time.
- A channel with a slot is checked ONLY in its slot window: first check 30 min after the slot, then hourly until 6 h after; nothing outside the window except one safety check every 7 days (catches off-slot uploads and slot changes). Opening the channel page by hand still refreshes it at once.
- Channels without a clear slot keep the current gap-based cadence (`uploadCadence` / `nextCheckAt` in SmartUpdates.kt).
- Settings > Updates shows the slot in the channel's line (e.g. "Tuesdays ~18:00").

## #219 — no questions
Inject a clock into the stats screen / library under test; fixed clock in the test.

## #200 — no questions
Fix the race in HandoffTest (wait for the settled state, not the first item); fix the code if the double delivery is a real bug.

## Q6 + Q9 waves — answered
- Wave 001 (parallel): #199, #200, #219, #211.
- Wave 002: #210 (shares UpdatesSettings with #219).

## Assumptions
- Each implementer ends a commit with `Closes #<n>` for its issue.
- UI follows Material 3 adaptive guidelines, same pattern as other settings pages.
- Strings need translations in every locale the app already ships.
