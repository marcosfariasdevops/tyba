# 0012: App lock gates the UI only

Status: accepted

## Context
Users want to keep someone holding their phone or sitting at their computer from seeing what they watch. Android and iOS have an OS prompt for the device credential. The desktop has no common equivalent: Flatpak exposes no portal that verifies the user.

## Decision
- One optional lock over the whole UI; it hides the UI and does not encrypt.
- Android and iOS use the device credential, never an app secret.
- The desktop uses an in-app PIN or password, rate limited, with a one-time recovery code.
- OS prompts sit behind one port; Windows Hello or Touch ID on the Mac would be later adapters, and any helper or Flatpak permission they need takes its own ADR.
- Locking never stops playback, downloads or refreshes, and nothing new starts from outside while locked.
- Lock settings are device-local: they never sync, and only the Secrets section of an encrypted backup carries them. The PIN and the recovery code travel from desktop to desktop only, and a desktop with no PIN does not take a lock it could not open.
- Details: [docs/ui.md](../ui.md).

## Alternatives
- An app PIN on Android or iOS: one more secret to forget, weaker than the screen lock.
- Per-area locks: the feed, history and search leak each other.
- "Forgot PIN" erases app data: too high a price; the recovery code replaces it.
- polkit or fprintd on Linux: the system bus is closed to Flatpak.

## Consequences
- Someone with file access, or a backup file, can still read the library. Encryption at rest would need its own ADR.
- The recovery code is as strong as the PIN's rate limit.
- On some Android versions screenshots of the app come out black while the lock is on.
