# Android: keep this device reachable for sync and relay

Issue: #73 (https://gitlab.com/marcosFariasDev/tyba/-/work_items/73)
Branch: `feat/73-android-reachable`

## Goal
An Android device can stay a live member of the sync group (and a relay, ADR 0037) while the app is in the background.

## Approach
[ADR 0038](../../docs/adr/0038-android-reachable.md). An opt-in `device.sync.reachable` switch runs a `connectedDevice` foreground service holding the multicast and Wi-Fi locks; turning it on asks for the battery optimisation exemption; it starts again after a reboot.

## Steps
- [x] ADR 0038, plan.
- [x] Core: `device.sync.reachable` pref; the Android sync lifecycle keeps sync running while it is on.
- [ ] Android: `SyncKeepAliveService` (connectedDevice, notification with Stop, multicast and Wi-Fi locks), manifest permissions, boot receiver, battery exemption request and status.
- [ ] UI: switch in Settings › Devices (Android only), exemption status, ask again, dontkillmyapp link. Strings in every locale.
- [ ] STATE.md, PRD, docs.
