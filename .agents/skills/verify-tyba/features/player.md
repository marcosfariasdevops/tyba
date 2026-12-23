# Player

Opening an item expands the player: video area, transport controls (captions and one options menu: quality, speed, audio, comments, sleep timer, switches such as Theater, then bookmark, screenshot and stats), title, the line that opens the channel or work, actions (connected Like | Dislike, `Save`, Download, the item menu), the description card, comments, and the side panel's chips (Comments, Queue, Up next, Chapters; Chat on live items).

## Sub-features

- `player-open`: a card opens the expanded player.
- `player-like`: `Like` toggles to `Liked` and saves the item to the Liked playlist ("Saved to Liked").
- `player-save`: `Save` (an icon button, by content description) opens the picker with `New playlist`; Watch later is in `More options`.
- `player-tabs`: `Comments`, `Chapters`, `Up next`, `Queue` (and `Chat` for live).
- `player-minimise`: the chevron at top-left collapses to the mini player.
- `player-panes`: the side tabs are a supporting pane, beside the video on desktop (Theater hides them) and a bottom sheet under the video on a phone (`Show panel`).

## How to get to it (user POV)

- Click any media card in the Feed, Browse, a channel page or the Library.

## Driving it with journey.sh

Preconditions:

- `seed showcase`. Browse `cats` results are served by the fake-channel extension, which also provides detail, chapters and comments.

- **Open.** Commands: `click Browse`, `submit cats`, `card cats 1`, `expect-desc Like`, `shot player`.
- **Like.** Commands: `desc Like`, `expect-desc Liked`, `shot liked`. The button is an icon described "Liked" and the snackbar says "Saved to Liked".
- **Save picker.** Commands: `desc Save`, `expect New playlist`, `shot save-picker`.
- **Stored.** `sql.py build/verify/<run> "SELECT p.name FROM playlist_items i JOIN playlists p ON p.id=i.playlistId WHERE i.title='cats 1'"` returns `Liked`.
- **Proof.** `journeys/player-like-save.journey`.
- **Panes.** `size phone`, `click Browse`, `card Trending 1` (the phone's Browse search sits behind an icon), `expect-desc Like`, `desc Show panel`, `expect-desc Queue`; on `size desktop` the panel is already beside the video, and `hover`, `desc Settings`, `click Theater` hides it. Proof: `journeys/player-panes-phone.journey` and `journeys/player-panes-desktop.journey`.

## Gotchas

- The engine is `FakeEngine`. It always reports 12:34 / 30:22, playing at 1080p, and the video area is a dark box. Nothing about real playback, seeking, audio or mpv is proven by a journey: use `live.sh` (installed Flatpak) and say which build it was.
- The ellipsis in the item menu's `Save to playlist…` is one character (…), not three dots.
- On a phone the player opens full-screen with the tabs closed; `Show panel` lifts them as a sheet under the video.
