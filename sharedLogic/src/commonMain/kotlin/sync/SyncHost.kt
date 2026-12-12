package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * What the platform tells device sync about itself, given once when the [io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library] is made (ADR 0007): how it finds other devices, what
 * they call it, what they show of it, and the two switches the platform flips while the app runs.
 */
public class SyncHost(
    /** How this platform finds other devices. */
    public val discovery: Discovery = NoDiscovery,
    /** What the other devices call this one until the user names it ([DeviceNamePref]). */
    public val deviceName: String = "tyba",
    /** This device's system as its peers show it, "Android 16 · Google Pixel 8". */
    public val description: String? = null,
    /** This build's version as its peers show it. */
    public val appVersion: String? = null,
) {
    // why: the platform sets it (Android: only on an unmetered network, ADR 0007); while false the device offers no relay and refuses tunnels
    public val relayAllowed: MutableStateFlow<Boolean> = MutableStateFlow(true)

    // why: Android turns this off a while after the app leaves the screen, since Doze would cut the connections anyway
    public val deviceSyncAllowed: MutableStateFlow<Boolean> = MutableStateFlow(true)

    // why: Android's monitor sets it from the system's network and battery saver state; the desktop keeps the default, which allows everything (docs/sync.md)
    public val network: MutableStateFlow<SyncNetwork> = MutableStateFlow(SyncNetwork())

    // why: Android sets it from the activity's start and stop; the desktop leaves it on, so it never idles (docs/sync.md)
    public val onScreen: MutableStateFlow<Boolean> = MutableStateFlow(true)
}
