package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HEAVY_SUBSCRIPTIONS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MeteredImagesOffPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SOURCE_LIMIT_PREFIX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.heavyNow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.sourceStatsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.NetworkVerdict
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncNetworkPolicyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncWifiNetworksPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncWifiVpnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.networkVerdict
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * What the network allows now, from the platform's [DeviceState] and the settings: whether a source is under heavy load, whether network
 * images are blocked or spared, and where device sync may run (docs/network.md, docs/sync.md). Koin holds one ([coreModule]).
 */
public class NetworkPolicy(
    private val device: DeviceState,
    private val prefs: PrefStore,
    private val subscriptions: SubscriptionDao,
    /** [Clock]. */
    private val clock: () -> Long,
    private val syncHost: SyncHost,
) {
    /** Whether [source] is under heavy load now: the last round said so, or it has more than [HEAVY_SUBSCRIPTIONS] subscriptions. */
    public suspend fun isHeavyLoad(source: String): Boolean = heavyNow(source, { prefs.prefValue(sourceStatsPref(source)) }, { subscriptions.countOf(source) })

    /** Automatic image retries wait while [source] is under heavy load or a source limit has not lifted yet (grill #213 Q2); a tap always retries. */
    public suspend fun sparesImages(source: String): Boolean = isHeavyLoad(source) || subscriptions.sourceLimitErrors(source).any {
        (it.removePrefix(SOURCE_LIMIT_PREFIX).toLongOrNull() ?: return@any false) > clock()
    }

    /** True while the network is metered and the Data saver turns network images off. */
    public fun networkImagesBlocked(): Flow<Boolean> = combine(device.metered, prefs.pref(MeteredImagesOffPref)) { m, off -> m && off }

    /** What device sync may do, now and on every change, from the sync network settings and [SyncHost.network] / [SyncHost.onScreen]. */
    public fun syncNetworkVerdict(): Flow<NetworkVerdict> = combine(prefs.pref(SyncNetworkPolicyPref), prefs.pref(SyncWifiNetworksPref), prefs.pref(SyncWifiVpnPref), syncHost.network, syncHost.onScreen, ::networkVerdict).distinctUntilChanged()
}
