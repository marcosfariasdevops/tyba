# 0034: An in-app QR scanner on Android

Status: accepted, 2026-11-21. Amends [0030](0030-pairing-qr-and-network-check.md). Issue #59.

## Context
ADR 0030 left scanning to the phone's camera app. In practice Google Camera and Lens only offer to copy a `tyba://` link instead of opening it, so a phone could not pair from the QR code without pasting.

## Decision
- **Android gets a Scan QR button** in the pairing dialog. It opens a camera screen (CameraX for the preview and frames, ZXing core to decode them) and asks for the camera permission only then, when the user taps the button. No ML Kit and no Play Services: ZXing core is already in the app to draw the code.
- **A scanned link is an opened link.** The scanner returns the text of the first `tyba://pair?` code it reads, and it goes where an opened link goes: `PairLink.parse`, then `pair(..., expect = id)`, held until the app is unlocked (ADR 0017). Other QR codes are ignored.
- **The ui module sees a `QrScanner` interface**, provided through a composition local by `App`; the desktop passes none and shows no button. The button is also hidden on a phone without a camera.
- **The manifest** declares the CAMERA permission and the camera features as not required, so a device without a camera still installs.
- **The address field takes a pasted link** on both platforms, as in 0030.
- The system-camera route of 0030 stays: `tyba://pair` links still open tyba.

## Alternatives
- **ML Kit or the Play Services code scanner:** a Google dependency the project avoids (a F-Droid style build has none).
- **Asking for the permission at install or app start:** a permission for something most users never do.

## Consequences
- Android builds add four CameraX libraries.
- The camera is used only while the scan screen is open, and nothing is recorded.
