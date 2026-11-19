# State

## Working

- Auto categories vs user groups (#6): categories are app-owned rows, never adopt a user group, show only as category chips, and sit in their own Manage groups section (By channel) with Hide/Show, Copy to a new group and Remove channels; Off hides them, Settings > Data > Subscriptions > Clear categories deletes them. A one-off split on the first feed start keeps edited groups as the user's.
- Smart updates (#20): refresh walks watch tiers (Frequent, Occasional, Rare from history), skips channels by tier cadence and upload cadence (2/3 of the median gap, never over 30 days unchecked); Refresh all, a channel page and a new subscription always refresh. Heavy load per source (300+ subscriptions, repeated refusals, 10%+ failures) defers avatars and categorizing and drops thumbnails one step; a source limit reads as a limit with its retry time. Settings > Updates has the toggle, tier cadences, per-source stats and per-channel cadence lines.
- Color correction (#5, ADR 0014/0015): protan/deutan/tritan at three intensities over any theme, picked with color plates in Accessibility settings; App colors everywhere, Whole app (images and video too) on desktop where the OS has no readable correction; OS state read on Android, Windows and KDE.


## Not yet


## Known limits

- Smart updates: stats count calls since the app started each round, by hour, on this device only; the feed strip shows only while a round runs; a source-limit retry is lost if the app closes before it.
- Color correction: Windows registry values and KDE `kwinrc` keys are unverified on real systems; tritan correction brings some green/blue pairs closer; in Whole app an image inside a popup without `Modifier.mediaCorrection()` stays uncorrected.


## Modules

<!-- mstack:begin modules -->
| module | path | stage | since | flag | notes |
|---|---|---|---|---|---|
| `**` | `**` | alpha | 2026-11-19 |  |  |
| `extension-api` | `extension-api/**` | beta | 2026-11-19 |  |  |

Release channel: **alpha** (the lowest stage among reachable modules).
<!-- mstack:end modules -->
