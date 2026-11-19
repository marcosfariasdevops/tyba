# Grill: feed-player-polish

Items (user, 2026-11-18):
1. Progress bar on the feed update.
2. Failed subscriptions list.
3. When importing subscriptions, load their channel icons on the subscriptions page (slow load fine; many subs).
4. Mini player buttons hard to see depending on the background.
5. Player goes dark when using SponsorBlock and after a fullscreen; looks like a desync.
6. Image quality controls for thumbnail, channel icon and banner, where the site offers sizes.
7. Desktop: player too big after clicking a video; make it smaller.

## Answers

- Q1 Progress: determinate linear bar under the app bar with a "n / total" count while the feed refreshes; `Library.refresh()` reports progress through a callback/flow. Pull-to-refresh keeps its own indicator.
- Q2 Failed subscriptions: a dedicated page in app Settings lists each failed subscription (name, source, error), with Retry, Open channel, Unsubscribe per row. Failures are persisted (survive restart, cleared on a later successful refresh of that sub). Subscriptions page shows a warning badge on failed subs. Import failures go to the same list.
- Q3 Channel icons: after an import, a background job fetches missing avatars through the extension's channel call, throttled (~2 concurrent), saved in the DB, resumable; also runs once at startup for subs still missing an avatar. Placeholder until the icon arrives.
- Q4 Image quality: extension-api gains a list of sized images (e.g. `Image(url, width, height)`) beside the existing single URL fields for thumbnail, avatar, banner; minor API version bump. Host Settings: Low / Medium / High / Original per image kind, picking the nearest size; falls back to the single URL when the extension gives no sizes. Updating extensions in `tyba-extensions` is out of scope: file a follow-up issue there.
- Q5 Desktop player: cap at ~70% of window height, 16:9 kept, centred; on windows wider than 1200 dp the details/side panel sits beside the player.
- Q6 Mini player: fixed scrim (dark gradient) behind the controls, white icons with a subtle shadow. No colour sampling.

## Assumptions

- Item 5 is a bug: diagnose and fix. Reproduce on the desktop Flatpak build (`mst flatpak`; the player only works there). No user repro steps known: SponsorBlock auto-skip of a segment, then toggle fullscreen, video renders black while audio continues.
- The "N failed" notice after refresh gets a "Show" action opening the new Settings page.
