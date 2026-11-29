# 0030: Pairing by QR code through the system camera, and a network check

Status: accepted, 2026-11-21. Amends [0028](0028-device-sync.md). Issue #46. Amended by [0034](0034-android-qr-scanner.md).

## Context
ADR 0028 left QR codes out because scanning needs a camera library. Users on a VPN (even with LAN access allowed and tyba excluded) found that devices did not see each other: most VPNs drop mDNS multicast, and the app gave no hint of which part failed, so typing an address was not obvious.

## Decision
- **The QR code is a link.** The pairing dialog shows a QR code of `tyba://pair?id=<device id>&n=<name>&a=<host:port>...` with every address of this device. Android registers the `tyba://pair` link, so the phone's own camera app (or any QR reader) opens tyba with it; the desktop takes the same link pasted in the address field. tyba ships no camera code and asks for no camera permission. The QR is drawn with ZXing core (Apache 2.0), which only encodes here.
- **A scanned link pins the device.** The scanner dials the link's addresses in turn and pairs only with the device whose certificate fingerprint is the link's id; an address that leads elsewhere is skipped. Both devices still compare the 6-digit code, since the shown device has not authenticated the scanner.
- **Network check.** Settings › Devices › Check the connection lists, each with a working, warning or failing mark: whether this device listens and on which port, its LAN and VPN addresses (a VPN gets a warning that discovery rarely crosses it), whether mDNS runs and how many devices it found, and for each paired device every address it is dialed at (manual, found, last) with a test connection: reachable (and in how many ms), refused, timed out, no route, leads back here, another device, or not tyba. Any typed address can be tested too. A test is a TLS handshake and nothing more.

## Alternatives
- **A camera scanner in the app** (CameraX with ZXing or ML Kit): a camera permission, a native library or Play Services for something the system camera already does. It can come later for phones whose camera does not read QR codes.
- **A QR code that skips the code comparison**, with a one-time secret the scanner proves: a protocol change, left for later.

## Consequences
- A phone whose camera app does not read QR codes pairs by the found list or an address, as before.
- The QR code shows this device's addresses to whoever sees the screen; they are local addresses and the pairing still needs both confirmations.

## Amendment (2026-11-28): an opened link asks first
- A `tyba://pair` link opened from outside the app (a web page, another app, the system camera) shows "Pair with <name> at <address>?" and starts the server and dials only after the user agrees; a link read by the in-app scanner (ADR 0034) or typed in the address field pairs at once.
