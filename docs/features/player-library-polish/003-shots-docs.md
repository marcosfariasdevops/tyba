---
id: 003.1
title: Finish - screenshots of every new state (with assertions), PRD, navigation doc and player checklist
wave: 003
depends_on: [001.1, 001.2, 001.3, 001.4, 001.5, 002.1, 002.2, 002.3]
---

## Goal
Close the batch: screenshot every new state at phone, tablet and desktop sizes, with in-shot assertions where a state can silently be wrong, look at the images and fix small visual issues found, and bring the docs in line (PRD, `docs/features/ui/navigation.md`, `docs/player-checklist.md`).

## Scope
In: `UiShots.kt` (seed additions and new shots), the three docs, small visual fixes in the files this batch created or changed when a shot shows a defect (spacing, alignment, clipping).
Not in: new behaviour; a network-backed shot (the Return YouTube Dislike count needs the network and stays a manual checklist row); the tyba-extensions repo.

## Files
- `desktop/src/jvmTest/kotlin/shots/UiShots.kt`
- `docs/PRD.md`
- `docs/features/ui/navigation.md`
- `docs/player-checklist.md`
- only if a shot shows a defect: `ui/src/commonMain/kotlin/player/SidePanel.kt`, `ui/src/commonMain/kotlin/ExtensionPage.kt`, `ui/src/commonMain/kotlin/ExtensionIcon.kt`, `ui/src/commonMain/kotlin/player/PlayerActions.kt`

## Steps
Context: read `desktop/src/jvmTest/kotlin/shots/UiShots.kt` (all: `shot`, `click`, `clickDesc`, `settings()`, `library()`, `search()`, `expectText` added by 001.2, and `seed()`), the batch grill `docs/features/player-library-polish/grill.md`, and the plans `001-*.md`/`002-*.md` in this folder for what each feature does. Facts: the seed installs the real fake-channel fixture (`harness/fixtures/fake-channel`; since 001.1 it has a manifest icon, and `detail()` returns 3 chapters "Intro"/"Main part"/"Wrap-up" and 6 related items "Related video 1".."6"); "Fake Tube" and "Fake Live" are seeded installed extensions without icons; the queue is seeded with 4 items. Run `sh scripts/shots.sh '<glob>'`; images land in `build/shots/<size>/<name>.png`. Commit per step.

1. Seed additions in `seed()`:
   - Disliked and Liked: `lib.toggleBuiltin(BuiltinPlaylist.LIKED, items[20].toPlayItem())`, `lib.toggleBuiltin(BuiltinPlaylist.DISLIKED, items[21].toPlayItem())`, `lib.toggleBuiltin(BuiltinPlaylist.DISLIKED, items[22].toPlayItem())`.
   - An extension with instances: give "Fake Live" `"userDomains":true` in its seeded manifest JSON (only that one) and add `Grant("fake-live", "mirror-one.example.net")` and `Grant("fake-live", "mirror-two.example.net")`.
2. New shots (put them after the channel shots; use `expectText` where noted so a wrong state fails the run):
   - `fun ComposeUiTest.fcPlayer(e: Env) = e.ui.open(PlayItem("fake-channel", "up1", ContentType.VIDEO, "Upload 1", "https://fake-channel.example.com/watch/up1", "fc-full", "Fake Channel"))`
   - `player-tabs` `{ e -> fcPlayer(e); expectText("Queue"); expectText("Up next"); expectText("Chapters") }` (queue non-empty: Queue is the default tab)
   - `player-tabs-up-next` `{ e -> fcPlayer(e); click("Up next"); expectText("Related video 1") }`
   - `player-tabs-chapters` `{ e -> fcPlayer(e); click("Chapters"); expectText("Main part") }`
   - `player-tabs-empty-queue` `{ e -> runBlocking { e.library.clearQueue() }; fcPlayer(e); expectText("Related video 1") }` (Up next is the default when the queue is empty)
   - `player-disliked` `{ e -> runBlocking { e.library.toggleBuiltin(BuiltinPlaylist.DISLIKED, item("rss", "p1")) }; e.ui.open(item("rss", "p1")); expectText("Remove from Disliked") }` (on phone and tablet the labelled buttons show; if the desktop size shows icon buttons only, assert with `hasContentDescription` instead)
   - `library-playlists` `{ library("Playlists"); expectText("Disliked") }`
   - `settings-integrations-ryd` `{ e -> runBlocking { e.ui.library.setIntegrationSwitch(IntegrationSwitch.RYD, true) }; settings("Third-party integrations"); onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Return YouTube Dislike")); expectText("Show dislike counts") }`
   - `settings-extension-page` `{ settings("Extensions"); click("Fake Channel"); expectText("Can reach") }`
   - `settings-extension-instances` `{ settings("Extensions"); click("Fake Live"); expectText("mirror-one.example.net") }`
   - `settings-extensions-no-instances-section` `{ settings("Extensions"); check(onAllNodes(hasText("Instances")).fetchSemanticsNodes().isEmpty()) { "Instances section still on the list" } }`
   Adjust a matcher if it hits the wrong node (e.g. a tab label also used as a heading), but keep each assertion's meaning.
3. Render: `sh scripts/shots.sh 'player-tabs*'`, `'player-disliked'`, `'library-playlists'`, `'settings-*'`, `'browse*'`, then the whole set once (`sh scripts/shots.sh`). Open the new images at all three sizes (and `browse-back-from-channel`, which shows the source icons) and fix what looks broken: tab row clipped or scrolling on phone, related rows overflowing the 360dp panel, icon badge misaligned with the members-only badge, the extension page header not on the gutter. Keep fixes small and inside the files listed above.
4. Docs:
   - `docs/PRD.md` Player list: replace "speed, resume position, queue" with "speed, resume position, queue; a side panel with Chapters, Up next (the source's suggestions, tap to play, no autoplay) and Queue tabs" and add "Return YouTube Dislike counts ([ADR 0008](adr/0008-return-youtube-dislike.md))" after the DeArrow line. Extensions: add "an optional icon in the manifest, shown on search results; suggested items with the detail (API 1.3.0)". Library: mention Liked and Disliked built-in playlists (mutually exclusive) if the section lists playlists anywhere; otherwise add one bullet.
   - `docs/features/ui/navigation.md`: Library: "Playlists lists Liked, Disliked and Watch later first". Browse: "each card carries its source's icon (letter avatar when the extension has none)", and "opening a channel, playlist or video from the results and going back returns to the same query, results and scroll position". Settings: categories "Playback, Third-party integrations, Downloads, Extensions (repos, install; tapping an installed extension opens its page with its instances), Data & backup".
   - `docs/player-checklist.md` Features table: replace "Chapters on the seek bar and in the list" with "Chapters on the seek bar and in the Chapters tab"; add rows "Side panel tabs: hidden when empty; Queue by default when the queue has items, else Up next", "Up next: tap plays the suggestion; nothing autoplays at the end", "Like / Dislike exclude each other; Disliked playlist in Library", "Return YouTube Dislike on: count next to Dislike on a YouTube video, none on PeerTube".

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileTestKotlinJvm :desktop:jvmTest
sh scripts/shots.sh 'player*'
sh scripts/shots.sh 'settings-*'
sh scripts/shots.sh 'library-playlists'
sh scripts/shots.sh 'browse*'
test -f build/shots/phone/player-tabs.png
test -f build/shots/desktop/player-tabs-up-next.png
test -f build/shots/tablet/player-tabs-chapters.png
test -f build/shots/phone/player-tabs-empty-queue.png
test -f build/shots/phone/player-disliked.png
test -f build/shots/desktop/library-playlists.png
test -f build/shots/phone/settings-integrations-ryd.png
test -f build/shots/desktop/settings-extension-page.png
test -f build/shots/phone/settings-extension-instances.png
grep -q 'Disliked' docs/features/ui/navigation.md
grep -q 'Up next' docs/PRD.md
grep -q '0008-return-youtube-dislike' docs/PRD.md
grep -q 'Up next' docs/player-checklist.md
sh scripts/check.sh
```

## Risks
- Shots run headless with no network: fake-channel thumbnails fail and show the fallback icon, which is expected. Nothing here may call Return YouTube Dislike.
- `shots.sh` with no glob renders everything and takes several minutes; run it in the background and keep working on docs meanwhile. The acceptance runs the globs separately because each command has a 10-minute limit.
- `UiShots.kt` is the shared shots file; 001.2 already added the `browse-back-*` shots and `expectText`. Do not duplicate them.
