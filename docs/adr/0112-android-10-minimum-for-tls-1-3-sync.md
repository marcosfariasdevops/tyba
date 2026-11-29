# 0112: Android 10 minimum for TLS 1.3 sync

Status: accepted, 2026-11-28. Issue #368. Amends [0028](0028-device-sync.md), [0017](0017-app-lock-gates-ui.md) and [0102](0102-sync-on-battery.md).

## Context
ADR 0028 says sync runs over mutual TLS 1.3, but the sync sockets took the platform's default protocols and accepted TLS 1.2. Android 8 and 9 have no TLS 1.3 in the platform provider, so enforcing it there needs another provider or a higher minimum.

## Decision
- The Android minimum is API 29 (Android 10). Every sync socket enables only `TLSv1.3`.
- The version checks API 29 makes obsolete are gone: the foreground service types, the media muxer buffer size, the MediaStore screenshot path, the Wi-Fi lock and the confirm-credential branch of the app lock.
- Also in this change: a hello sent before the peer is known as a member carries the name only (no app version, no platform), and connections not yet admitted are capped per remote address (4) and overall (16), the oldest evicted when a new one arrives. A tunnel is closed with its peer, when the peer is removed, and when the relay turns off.

## Alternatives
- **BouncyCastle's JSSE provider on Android 8 and 9.** Rejected: a second TLS stack of about 1.5 MB, exercised only on old devices.
- **Keep TLS 1.2 for them.** Rejected: a weaker protocol for every pair, as the stronger side could not insist on 1.3.

## Consequences
- Android 8 and 9 devices get no more updates.
- The lock prompt and screenshot paths lose their old-Android branches.
- Every device must update for the TLS change to apply between them.
- Eviction by address treats every device behind one NAT address as one source; four silent connections per address is still enough for a device that dials and pairs at once.
