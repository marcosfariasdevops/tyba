# State

## Working

- Color correction (#5, ADR 0014/0015): protan/deutan/tritan at three intensities over any theme, picked with color plates in Accessibility settings; App colors everywhere, Whole app (images and video too) on desktop where the OS has no readable correction; OS state read on Android, Windows and KDE.

- App lock (#17, ADR 0017): Settings › Privacy & security; locks at start and after a timeout away, playback and downloads go on. Android uses BiometricPrompt with the device credential and hides the app in Overview; the desktop uses a PBKDF2-hashed PIN or password with a rate limit, a one-time recovery code and Ctrl+L.

## Not yet


## Known limits

- Color correction: Windows registry values and KDE `kwinrc` keys are unverified on real systems; tritan correction brings some green/blue pairs closer; in Whole app an image inside a popup without `Modifier.mediaCorrection()` stays uncorrected.

- App lock: it hides the UI only, data on disk is not encrypted; Android's own Auto Backup (allowBackup defaults on) copies the database, lock settings included, to a new phone; the desktop has no OS prompt (Windows Hello, Touch ID) yet.

## Modules

<!-- mstack:begin modules -->
| module | path | stage | since | flag | notes |
|---|---|---|---|---|---|
| `**` | `**` | alpha | 2026-11-19 |  |  |
| `extension-api` | `extension-api/**` | beta | 2026-11-19 |  |  |

Release channel: **alpha** (the lowest stage among reachable modules).
<!-- mstack:end modules -->
