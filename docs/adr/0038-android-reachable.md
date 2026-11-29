# 0038: Android can stay reachable in the background

Status: accepted, 2026-11-22. Amends [0028](0028-device-sync.md). Issue #73. Amended by [0102](0102-sync-on-battery.md): lighter locks, network policy and battery saver.

## Context
ADR 0028 runs sync on Android only while the app is on screen (and a minute after) and before each background new-upload check, because Doze does not let an app keep a listening socket. That suits a phone that only follows the desktop. It does not suit a tablet or a spare phone left at home as the always-on member of the group, nor a phone that should relay a source for another device (ADR 0037).

## Decision
- **"Keep this device reachable"** (`device.sync.reachable`, off by default) in Settings › Devices, shown on Android only.
- **A foreground service runs the sync service** while it is on and sync is on: `SyncKeepAliveService`, type `connectedDevice`, with a low-priority ongoing notification ("Reachable for your devices", with a Stop action). It holds the multicast lock and a Wi-Fi lock, so mDNS and connections keep working with the screen off. It does not hold a CPU wake lock: incoming connections wake the app.
- **Not `dataSync`**: Android 15 limits `dataSync` foreground services to 6 hours a day. `connectedDevice` covers an app that talks to the user's other devices over the network; it needs `FOREGROUND_SERVICE_CONNECTED_DEVICE` and `CHANGE_WIFI_MULTICAST_STATE`, which the app already has.
- **Battery optimisation.** Turning the switch on asks the system to let tyba ignore battery optimisation (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, the system dialog); without it Doze cuts the network while the screen is off. Settings shows whether the exemption is granted, offers to ask again, and links to dontkillmyapp.com, as some makers stop background apps regardless. Refusing the exemption keeps the switch on: the service still helps while the device is awake.
- **After a reboot** the service starts again if the switch is on (`RECEIVE_BOOT_COMPLETED`; `connectedDevice` may start from boot).
- **Off** returns to ADR 0028's behaviour: sync while on screen and a minute after, and before the background check.
- The app is distributed as an APK, so Google Play's limits on asking for the battery exemption do not apply; the request is still made only when the user turns the switch on.

## Alternatives
- **Ask for the exemption at first start.** Most users never need it; asking without a reason looks like a grab.
- **A `dataSync` service.** Limited to 6 hours a day on Android 15.
- **Periodic WorkManager jobs.** At most every 15 minutes and deferred by Doze: no live sync, no relay.

## Consequences
- A reachable phone uses more battery: the Wi-Fi radio stays on and the mDNS announcements continue. The notification makes the cost visible and stoppable.
- Some makers kill the service anyway; the link explains how to stop that on each.
