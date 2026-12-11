# 0012: App lock gates the UI only

Status: accepted

## Context
Users want to keep someone holding their phone or sitting at their computer from seeing what they watch. Android has an OS prompt for the device credential (BiometricPrompt). The desktop has no common equivalent: Flatpak exposes no portal that verifies the user, and Windows Hello and macOS LocalAuthentication need native helpers.

## Decision
- One lock over the whole UI, off by default, in Settings > Privacy & security. It locks at every cold start and after the app has been away longer than the timeout (Immediately, 1 min by default, 5 or 15 min). Away is the Activity stopped on Android, the window minimised or unfocused on the desktop. The desktop also has Lock now (Ctrl+L).
- Threat model: the lock hides the UI, it does not encrypt. Library data and settings stay readable on disk, and the setting's hint says so.
- Android uses the device credential, never an app secret: `androidx.biometric` BiometricPrompt with biometrics or the screen-lock PIN, pattern or password. API 29 asks for `BIOMETRIC_WEAK | DEVICE_CREDENTIAL` (the library refuses the strong combination there); other levels ask for `BIOMETRIC_STRONG | DEVICE_CREDENTIAL`. With no screen lock set, the switch is disabled. While the lock is on, the app is hidden in Overview: `setRecentsScreenshotEnabled(false)` on API 33+, `FLAG_SECURE` below, which also blocks screenshots of the app there.
- The desktop uses an in-app PIN (4-12 digits) or password (6 or more characters), stored as salted PBKDF2-HMAC-SHA256 from the JDK (600,000 iterations, the count kept with the hash). From the 5th failed attempt in a row each failure starts a wait of 30 s that doubles up to one hour; the count survives restarts. Setup shows a one-time 12-character recovery code, which the user confirms saving; entering it allows a new PIN and issues a new code.
- The `OsAuth` port (`available()`, `verify(reason)`) is the seam for OS prompts. Android implements it; the desktop has no adapter and uses the in-app secret. Windows Hello or Touch ID would be later adapters; any helper binary or Flatpak permission they need takes its own ADR.
- Locking never stops anything: playback, the media notification, headset and lock-screen controls, picture-in-picture, downloads and refreshes go on. Expanding PiP asks to unlock. Nothing new starts from outside while locked: an item opened from a notification, the tray or a link waits for the unlock and is dropped if the app goes away again without one.
- Every setting is a `device.lock.*` key, so backups neither carry nor restore a lock.

## Alternatives
- An app PIN on Android: one more secret to forget, weaker than the screen lock.
- Per-area locks (history only, search only): the feed, history and search leak each other.
- "Forgot PIN" erases app data: too high a price; the recovery code replaces it.
- polkit or fprintd on Linux: the system bus is closed to Flatpak.

## Consequences
- Someone with file access, or a backup file, can still read the library. Encryption at rest would need its own ADR.
- The recovery code is as strong as the PIN's rate limit: both share one failure count.
- On Android 10-12 with the lock on, screenshots of the app come out black.
