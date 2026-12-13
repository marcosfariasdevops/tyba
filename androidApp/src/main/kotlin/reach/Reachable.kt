package io.gitlab.marcosfariasdev.tyba.reach

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.PowerManager
import android.provider.Settings
import androidx.core.net.toUri
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncReachablePref
import io.gitlab.marcosfariasdev.tyba.sharedui.BackgroundReach
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

/** Runs [SyncKeepAliveService] while sync is on and "Keep this device reachable" is on (ADR 0007). */
object Reachable {
    fun attach(context: Context, lib: Library) {
        val app = context.applicationContext
        MainScope().launch {
            combine(lib.pref(SyncOnPref), lib.pref(SyncReachablePref)) { on, reachable -> on && reachable }.distinctUntilChanged().collect { run ->
                if (run) SyncKeepAliveService.start(app) else SyncKeepAliveService.stop(app)
            }
        }
    }
}

/** The battery-optimisation exemption of this app, asked through the system dialog from [activity]. */
class AndroidBackgroundReach(private val activity: Activity) : BackgroundReach {
    private val power = activity.getSystemService(PowerManager::class.java)
    private val exempt = MutableStateFlow(read())
    private val wifiName = MutableStateFlow(readWifiName())

    override val batteryExempt: StateFlow<Boolean> get() = exempt

    override val wifiNameAllowed: StateFlow<Boolean> get() = wifiName

    /** Reads the exemption and the Wi-Fi name permission again; the user may have changed them in the system settings. */
    fun refresh() {
        exempt.value = read()
        wifiName.value = readWifiName()
        SyncNetworkMonitor.recheck()
    }

    override fun requestWifiName() {
        activity.requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), REQUEST_WIFI_NAME)
    }

    // why: ADR 0007, a keep-reachable sync service only works if Doze lets it hold its sockets; the list of all apps is the Play-policy-safe fallback below
    @SuppressLint("BatteryLife")
    override fun requestBatteryExemption() {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:${activity.packageName}".toUri())
        // why: some makers remove the direct dialog; the list of all apps is the fallback
        runCatching { activity.startActivity(direct) }.onFailure {
            runCatching { activity.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }
    }

    private fun read(): Boolean = power?.isIgnoringBatteryOptimizations(activity.packageName) == true

    private fun readWifiName(): Boolean = activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val REQUEST_WIFI_NAME = 4107
    }
}

/** Starts the service again after a reboot when both switches are on. */
class BootReceiver :
    BroadcastReceiver(),
    KoinComponent {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        MainScope().launch {
            try {
                val lib = get<Library>()
                if (lib.prefValue(SyncOnPref) && lib.prefValue(SyncReachablePref)) SyncKeepAliveService.start(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}
