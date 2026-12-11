# Player manual checklist

Run by hand on real hardware; not automated (PRD § Testing). Shortcuts: `?` in the app lists them ([navigation](navigation.md#keyboard-shortcuts)).

## How to run

- Desktop: `sh scripts/package/flatpak.sh`.
- Android: `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :androidApp:installDebug`.
- Media: a PeerTube repo from `tyba-extensions` for extension items; an RSS podcast feed for MP3; these public test streams, reached through a dev extension or a local fixture:
  - separate A/V (GPAC): video `https://download.tsi.telecom-paristech.fr/gpac/DASH_CONFORMANCE/TelecomParisTech/mp4-onDemand/mp4-onDemand-h264bl_hd.mp4`, audio `.../mp4-onDemand-aaclc_high.mp4` in the same folder;
  - DASH (Akamai): `https://dash.akamaized.net/akamai/bbb_30fps/bbb_30fps.mpd`;
  - live HLS (Unified Streaming): `https://demo.unified-streaming.com/k8s/live/stable/scte35.isml/.m3u8`.

## Core cases

| Case | Desktop Flatpak | Android |
|---|---|---|
| DASH separate A/V in sync (`avsync` small; no 7 s offset on desktop, EDL path) | [ ] | [ ] |
| Live HLS opens at the edge | [ ] | [ ] |
| Live HLS: DVR seek back, "Live" returns to the edge | [ ] | [ ] |
| Live HLS: no speed control, no resume | [ ] | [ ] |
| Podcast MP3 plays the enclosure | [ ] | [ ] |
| Podcast MP3 resumes after 10 s | [ ] | [ ] |
| Podcast MP3 marked finished in the last 5 % | [ ] | [ ] |

## Features

| Feature | Desktop Flatpak | Android |
|---|---|---|
| Entry from the feed and the item menu | [ ] | [ ] |
| Quality: Auto vs fixed; the default-quality setting | [ ] | [ ] |
| Audio track: last pick (original or a language), else system language, else original | [ ] | [ ] |
| Audio language in the options menu (2+ tracks), labels from the source | [ ] | [ ] |
| Captions: Auto-translate list; the language carries to the next video | [ ] | [ ] |
| Settings › Watching & listening › Subtitles › Preferred language: on (own or translated) for videos in another language, off for videos in it | [ ] | [ ] |
| Bar (ADR 0160): edge-to-edge gradient top and bottom scrims with M3 Expressive controls (morphing filled Play/Pause, tonal skips and chapter chip); SeekBar flanked by current time and clickable duration / `-remaining · Ends at HH:MM` toggle; 3-zone row on medium/expanded (volume + chapter pill left, centered transport with ±10 s on expanded, right aspect/pickers/panel/PiP/fullscreen); compact bottom bar + center transport overlay with ±10 s under 600 dp with lock, captions and options in the top bar; fullscreen/theater adaptive M3 side sheet (`>= 600 dp`) or `ModalBottomSheet` (`< 600 dp`) with `ConnectedTabs` for Options, Subtitles (with size/background/delay), Chapters and Queue; lock controls, hold-to-speed, pinch-to-zoom, aspect ratio (`Fit`/`Fill`/`Stretch`), volume boost up to 200 %, A–B loop, and expressive speed slider | [ ] | [ ] |
| Details: Like and Dislike connected with counts; Save opens Watch later and Save to playlist…; Download is an icon under 480 dp; the ⋮ opens the item menu; views, date and category sit under the channel's name; the arrow at the channel row's right end (with its tooltip) shows the description under that row (ADR 0137) | [ ] | [ ] |
| Subtitles on/off (and `c`) | [ ] | [ ] |
| Chapters on the seek bar and in the Chapters tab | [ ] | [ ] |
| Seek bar frame preview (ADR 0132, 0143): hover (desktop) or drag (Android) over the buffered part shows a small frame above the time label within ~200 ms, for progressive, HLS and DASH sources; past the buffered part, the label only; no frame on live | [ ] | [ ] |
| Side panel tabs: hidden when empty; Queue by default when the queue has items, else Up next | [ ] | [ ] |
| Up next: tap plays the suggestion; nothing autoplays at the end | [ ] | [ ] |
| Like / Dislike exclude each other; Disliked playlist in Library | [ ] | [ ] |
| Return YouTube Dislike on: count next to Dislike on a YouTube video, none on PeerTube | [ ] | [ ] |
| Segments (fixture extension): skip toast + Undo, ask, ignore | [ ] | [ ] |
| Speed 0.25-3x, remembered | [ ] | [ ] |
| Resume; History tab: grouping, search, remove, clear with confirm | [ ] | [ ] |
| Pause history records nothing | [ ] | [ ] |
| Queue: add, play next, reorder, clear, auto-advance | [ ] | [ ] |
| Queue: Shift+N / Shift+P; notification next/previous | [ ] | [ ] |
| Queue keeps played items: dimmed above Now playing, list opens at the current row, tap plays without removing, X and swipe remove, Clear played, survives a restart | [ ] | [ ] |
| Queue feedback: Add to queue bounces the Library nav item with a +1 badge (replacing the downloads badge for 1.5 s), snackbar says Added / Already in queue [Play next] / Playing next / Moved to play next / Already playing next, Undo restores; inside the expanded player the Queue tab bounces; a queued item's menu offers Remove from queue; with reduce motion there is no bounce but the badge and snackbar still show | [ ] | [ ] |
| Background audio and mini-player | [ ] | [ ] |
| Movable mini player (floating card on rail and desktop-header layouts; the phone strip stays docked): drag the card (desktop: from the title row, not the video) and it follows the pointer with anchor outlines, then snaps to the nearest of six anchors (left/right by top/middle/bottom), top anchors sit below the app bar, the choice survives a restart and is not in a backup, a snackbar on a bottom anchor rises above the card, screen reader actions move it, reduce motion jumps instead of gliding | [ ] | [ ] |
| Lock-screen/notification controls | n/a | [ ] |
| Auto PiP on Home with video | n/a | [ ] |
| Video clicks: a mouse click on the video plays or pauses with a play/pause badge that fades in the middle; a double-click toggles fullscreen without changing play state; a click between the control bar's buttons does nothing. Touch: a tap shows or hides the controls, which carry a big previous / play-pause / next row in the middle (a spinner instead while loading). A touch double-tap on the right half skips 10 s forward, on the left 10 s back, with a badge on that side that adds up on repeated double-taps (+20 s); Settings > Watching & listening > Gestures > Double-tap to skip turns it off; a mouse double-click never seeks | [ ] | [ ] |
| PiP button (video only): desktop shrinks to an always-on-top corner player (about 20% of the screen wide, video aspect, bottom right), controls and seek bar on mouse move or while paused, drag moves it, double-click or the back button restores the old size and position, color correction still applies; Android enters system PiP | [ ] | [ ] |
| Audio-only mode | [ ] | [ ] |
| Music player: music in audio-only mode opens the music layout; phone: cover, like/dislike/save/download, seek, loop/prev/play/next/speed, "Next" bar pulls up to Queue / Up next / About; tablet and desktop: queue beside the cover, "More like this" row, bottom dock (volume on desktop); the camera button switches back to video | [ ] | [ ] |
| Every shortcut of grill §9 | [ ] | [ ] (hardware keyboard) |
| Description links (ADR 0016, needs an extension with `resolveUrl`): a claimed video link opens the item menu at the tap with "Play: <title>" on top; a channel or playlist link opens its page and collapses the player; a spinner shows beside the link while it resolves (at most 3 s) | [ ] | [ ] |
| Description timestamps seek; a link to the playing video with `t=` seeks; an unclaimed link asks (domain in bold, Open / Copy / Cancel, "Don't ask again for <domain>"), and a trusted domain is listed under Settings > Watching & listening > Links and can be removed there | [ ] | [ ] |
| Links in channel descriptions and community posts behave the same; tapping a post's link does not also open the post | [ ] | [ ] |
| Screenshot: `~/Pictures/tyba/` inside the Flatpak (xdg-pictures) / `Pictures/tyba` | [ ] | [ ] |
| Theater and fullscreen | [ ] | [ ] |
| Stats overlay values | [ ] | [ ] |
| Comments over the video (time-synced and live chat): scroll, lanes, normal view | [ ] (mpv) | [ ] (Media3) |
| Comments over the video in fullscreen | [ ] | [ ] |
| Comments Off stops chat traffic; Side panel and Over the video switch live | [ ] | [ ] |
| Comments mode survives a restart | [ ] | [ ] |
| Comments with reduce motion: latest 3 lines, no scrolling | [ ] | [ ] |

## Downloads

| Case | Desktop Flatpak | Android |
|---|---|---|
| Manual download from the feed menu, history menu, queue button and player button; "Download audio only" | [ ] | [ ] |
| Download quality setting ("Same as playback" by default) is honoured | [ ] | [ ] |
| Separate A/V (DASH test stream through an extension) muxes into one file that plays in sync (desktop `.mkv` via ffmpeg, Android `.mp4` via the Media3 muxer) | [ ] | [ ] |
| HLS/DASH manifest-only item: desktop downloads it; Android shows "Download unavailable" | [ ] | [ ] |
| Live item: no download entry | [ ] | [ ] |
| Archive as you go: off by default; the feed card's Turn on / Not now shows once; after 30 s of playing (pauses and seeks don't count) the item appears under Archive at the height being played; audio-only mode archives audio | [ ] | [ ] |
| "Always archive" on a subscription: a later refresh queues only newly published items, with the toggle off | [ ] | [ ] |
| Wi-Fi only: an archive download waits on mobile data; a manual one runs | n/a | [ ] |
| Pause, resume, cancel, delete (file removed), pin; a failed download retries, then shows Failed with Retry | [ ] | [ ] |
| Offline playback: airplane mode / network off, a downloaded item plays from the file with title, chapters, description and sidecar subtitles; the feed shows "Downloaded" | [ ] | [ ] |
| Eviction: with a small cap (Settings › Downloads & data › Archive), the oldest-watched archive item goes first; pinned and manual items stay; the header shows space used and the cap | [ ] | [ ] |
| Location: desktop "Move to ~/Videos/tyba" works inside the Flatpak (`xdg-videos/tyba`); Android moves to the SD card volume | [ ] | [ ] |
| Background: Android keeps downloading with the app in the background and shows a progress notification; desktop resumes unfinished downloads at the next launch | [ ] | [ ] |
| Backup restore on another device: downloads show "File missing" with "Download again"; always-archive flags and pinned state survive | [ ] | [ ] |

## App lock (ADR 0017)

| Check | Android | Desktop |
|---|---|---|
| Off by default; with it on, a cold start shows the lock screen and nothing else | [ ] | [ ] |
| Android: the prompt opens by itself; fingerprint, face and the screen-lock PIN all unlock, on API 29 and 30+; with no screen lock the switch is disabled with "Set a screen lock first" | [ ] | n/a |
| Android: Overview shows no app content while the lock is on (13+: recents snapshot off; 8-12: FLAG_SECURE, and screenshots of the app come out black; the player's own screenshot still saves) | [ ] | n/a |
| Desktop: setup shows the recovery code once and Done waits for "I saved this code"; the code sets a new PIN and shows a new code; the old code no longer works | n/a | [ ] |
| Desktop: 5 wrong tries start a 30 s wait that doubles, and a restart keeps it | n/a | [ ] |
| Timeout: 1 min away (Activity stopped / window minimised or unfocused) locks, a shorter absence does not; Immediately locks on leaving; opening one of the app's own dialogs does not count as away | [ ] | [ ] |
| Desktop: Ctrl+L and Settings › Privacy & network › Lock now lock at once; Enter in the PIN field unlocks | n/a | [ ] |
| Locked, playback goes on: audio, video, the media notification, headset and lock-screen controls; PiP keeps playing and expanding it shows the lock screen; downloads continue | [ ] | [ ] |
| Unlocking returns to the screen that was open | [ ] | [ ] |
| A backup restored on another device neither sets nor clears its lock | [ ] | [ ] |

## Hardware (open from ADR 0001)

Not blocking step 5 (grill §10).

- [ ] VA-API hwdec with `--device=dri`
- [ ] An OpenGL render path
- [ ] 1080p CPU cost
- [ ] HiDPI and fractional scaling

## Result log

| Date | Device | Build | Pass/fail | Notes |
|---|---|---|---|---|
| | | | | |
