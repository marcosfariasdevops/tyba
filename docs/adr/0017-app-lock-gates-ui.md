# 0017: App lock gates the UI only

Status: accepted, 2026-11-19. Decided in [[Security] App lock behavior](https://gitlab.com/marcosFariasDev/tyba/-/work_items/17), after the research in [#16](https://gitlab.com/marcosFariasDev/tyba/-/work_items/16).
Amended 2026-11-28 (#377): an item opened from outside waits for the unlock.

## Context
Users asked for a way to keep someone holding their phone or sitting at their computer from seeing what they watch. Android has an OS prompt for the device credential (BiometricPrompt). The desktop has no common equivalent: Flatpak exposes no portal that verifies the user, and Windows Hello and macOS LocalAuthentication need native helpers.

## Decision
- **One lock over the whole UI,** off by default, in Settings > Privacy & security. It locks at every cold start and after the app has been away longer than the timeout (Immediately, 1 min by default, 5 or 15 min). Away is the Activity stopped on Android, the window minimised or unfocused on the desktop. The desktop also has Lock now (Ctrl+L).
- **Threat model: the lock hides the UI, it does not encrypt.** Library data and settings stay readable on disk by anyone with file access, and the setting's hint says so. Encryption at rest would need its own ADR.
- **Android uses the device credential, never an app secret:** `androidx.biometric` BiometricPrompt with biometrics or the screen-lock PIN, pattern or password. The library refuses `BIOMETRIC_STRONG | DEVICE_CREDENTIAL` on API 29, so that level asks for `BIOMETRIC_WEAK | DEVICE_CREDENTIAL`; every other level asks for `BIOMETRIC_STRONG | DEVICE_CREDENTIAL`. With no screen lock set, the switch is disabled.
- **Android hides the app in Overview while the lock is on:** `setRecentsScreenshotEnabled(false)` on API 33+, and `FLAG_SECURE` below, which also blocks screenshots and screen recording of the app there.
- **The desktop uses an in-app PIN (4–12 digits) or password (6 or more characters),** stored as salted PBKDF2-HMAC-SHA256 from the JDK (600,000 iterations, the count kept with the hash). From the 5th failed attempt in a row, each failure starts a wait of 30 s that doubles, up to one hour; the count survives restarts. Setup shows a one-time 12-character recovery code, which the user confirms saving; entering it lets them set a new PIN, which issues a new code.
- **The `OsAuth` port** (`available()`, `verify(reason)`) is the seam for OS prompts, shaped like `MpvPort`. Android implements it; the desktop has no adapter yet and falls back to the in-app secret. Windows Hello and Touch ID would be later adapters; any helper binary or Flatpak permission they need takes its own ADR.
- **Locking never stops anything:** playback (audio, video under the lock, the media notification, headset and lock-screen controls), picture-in-picture, downloads and refreshes go on. Expanding PiP asks to unlock. Nothing new starts from outside while locked: an item opened from a notification, the tray or a link waits for the unlock and is dropped when the app goes away again without one.
- **Device-local:** every setting is a `device.lock.*` key, so backups neither carry nor restore a lock.
- `androidx.biometric` (Apache-2.0, Jetpack, 1.1.0 stable) joins the libraries of [ADR 0001](0001-stack.md).

## Alternatives
- **An app PIN on Android too.** Rejected: one more secret to forget, weaker than the screen lock.
- **Per-area locks** (history only, search only). Rejected: the feed, history and search leak each other.
- **"Forgot PIN" erases app data.** Rejected in favour of the recovery code: losing the library is too high a price for a forgotten PIN.
- **polkit or fprintd on Linux.** Rejected: the system bus is closed to Flatpak.

## Consequences
- Someone with file access, or a backup file, can still read the library.
- The recovery code is as strong as the PIN's rate limit: both share one failure count.
- On Android 10–12, with the lock on, screenshots of the app come out black.

## Amendment (2026-11-28): Android 10 minimum

- The Android minimum is API 29, so the `KeyguardManager` branch for API 26-27 is gone and only API 29 asks for `BIOMETRIC_WEAK | DEVICE_CREDENTIAL`. See [0112](0112-android-10-minimum-for-tls-1-3-sync.md).
