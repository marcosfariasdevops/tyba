# State

## Working

- Description links (#14, ADR 0016): links and timestamps are tappable in player, music player, channel and post text; a link an extension claims through `resolveUrl` (API 1.17.0) opens in the app (video: item menu with Play on top; channel, playlist: their page); other links ask first, with per-domain trust in Settings > Playback > Links (backed up).
- Color correction (#5, ADR 0014/0015): protan/deutan/tritan at three intensities over any theme, picked with color plates in Accessibility settings; App colors everywhere, Whole app (images and video too) on desktop where the OS has no readable correction; OS state read on Android, Windows and KDE.


## Not yet


## Known limits

- Description links: no shipped extension implements `resolveUrl` yet, so every link takes the "open in browser?" path until tyba-extensions adds it; a `t=` on a link to another video is ignored (it plays from the start or its resume point).
- Color correction: Windows registry values and KDE `kwinrc` keys are unverified on real systems; tritan correction brings some green/blue pairs closer; in Whole app an image inside a popup without `Modifier.mediaCorrection()` stays uncorrected.


## Modules

<!-- mstack:begin modules -->
| module | path | stage | since | flag | notes |
|---|---|---|---|---|---|
| `**` | `**` | alpha | 2026-11-19 |  |  |
| `extension-api` | `extension-api/**` | beta | 2026-11-19 |  |  |

Release channel: **alpha** (the lowest stage among reachable modules).
<!-- mstack:end modules -->
