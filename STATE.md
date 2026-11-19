# State

## Working

- Color correction (#5, ADR 0014/0015): protan/deutan/tritan at three intensities over any theme, picked with color plates in Accessibility settings; App colors everywhere, Whole app (images and video too) on desktop where the OS has no readable correction; OS state read on Android, Windows and KDE.


## Not yet


## Known limits

- Color correction: Windows registry values and KDE `kwinrc` keys are unverified on real systems; tritan correction brings some green/blue pairs closer; in Whole app an image inside a popup without `Modifier.mediaCorrection()` stays uncorrected.


## Modules

<!-- mstack:begin modules -->
| module | path | stage | since | flag | notes |
|---|---|---|---|---|---|
| `**` | `**` | alpha | 2026-11-19 |  |  |
| `extension-api` | `extension-api/**` | beta | 2026-11-19 |  |  |

Release channel: **alpha** (the lowest stage among reachable modules).
<!-- mstack:end modules -->
