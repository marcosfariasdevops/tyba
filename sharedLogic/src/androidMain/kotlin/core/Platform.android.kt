package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.os.StatFs
import android.provider.Settings
import androidx.room.Room
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Tunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.WireproxyTunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.okHttpEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.MdnsDiscovery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TdlTelegramClient
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramHost
import kotlinx.coroutines.CoroutineDispatcher
import okio.Path
import okio.Path.Companion.toOkioPath
import org.koin.core.module.Module
import org.koin.dsl.module
import java.io.File

/** Android's Room entry point (ADR 0002): the builder for the database at [DatabaseFile]; `androidModule` includes it. */
// why: a getter, so each graph gets its own module (see repositoryModule)
public val androidDatabaseModule: Module get() = module {
    // why: Room on Android opens the file through a Context, which the entry point's androidContext() puts in the graph
    single { Room.databaseBuilder<TybaDatabase>(get<Context>(), get<Path>(DatabaseFile).toString()) }
}

/** Android's facts for device sync: mDNS under a multicast lock, the device's name and model, and the app's version. */
public fun androidSyncHost(context: Context): SyncHost {
    val app = context.applicationContext
    val version = appVersion(app)
    return SyncHost(
        androidDiscovery(app),
        Settings.Global.getString(app.contentResolver, "device_name")?.takeIf { n -> n.isNotBlank() } ?: Build.MODEL,
        "Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER.replaceFirstChar { c -> c.uppercase() }} ${Build.MODEL}",
    ) { version }
}

/** Android's Telegram client (ADR 0029); its files go where no system backup reaches. */
public fun androidTelegramHost(context: Context, dispatcher: CoroutineDispatcher, ioDispatcher: CoroutineDispatcher): TelegramHost {
    val app = context.applicationContext
    // why: the space only allocateBytes could free is no help to TDLib, which writes by itself; an unreadable folder is not a full one
    val clients = TdlTelegramClient.Factory(dispatcher, ioDispatcher) { folder -> runCatching { StatFs(folder.toString()).availableBytes }.getOrDefault(Long.MAX_VALUE) }
    return TelegramHost(clients, File(app.noBackupFilesDir, "telegram").toOkioPath()) {
        TelegramDevice("${Build.MANUFACTURER.replaceFirstChar { c -> c.uppercase() }} ${Build.MODEL}", "Android ${Build.VERSION.RELEASE}", appVersion(app) ?: "unknown")
    }
}

private fun appVersion(app: Context): String? = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull()

/** Android's WireGuard client over the bundled wireproxy (ADR 0009), which looks its server up through [network]'s resolver. */
public fun androidTunnel(context: Context, network: AppNetwork): Tunnel {
    val app = context.applicationContext
    return WireproxyTunnel(
        { File(app.applicationInfo.nativeLibraryDir, "libwireproxy.so").takeIf { it.canExecute() } },
        File(app.noBackupFilesDir, "tunnel"),
        { network.okHttpEngine.lookupInet(it) },
        { CrashReports.errors?.tunnel?.toFile() },
    )
}

// why: Android drops multicast packets unless an app holds a multicast lock, and mDNS is multicast
private fun androidDiscovery(app: Context): MdnsDiscovery {
    val wifi = app.getSystemService(WifiManager::class.java)
    val lock = wifi?.createMulticastLock("tyba-sync")?.apply { setReferenceCounted(false) }
    return MdnsDiscovery(beforeStart = { lock?.acquire() }, afterStop = { lock?.release() })
}

/** Sets [DeviceState.metered] from the default network as it changes. */
public fun trackMetered(context: Context, device: DeviceState) {
    context.applicationContext.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            device.metered.value = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        }
        override fun onLost(network: Network) {
            device.metered.value = false
        }
    })
}
