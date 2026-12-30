package io.gitlab.marcosfariasdev.tyba.reach

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import io.gitlab.marcosfariasdev.tyba.AndroidStart
import io.gitlab.marcosfariasdev.tyba.notify.AndroidUploads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AppScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncReachablePref
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.BackgroundLimit
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.BackgroundReach
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.backgroundLimit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

/** Runs [SyncKeepAliveService] while sync is on and "Keep this device reachable" is on (ADR 0007). */
object Reachable {
    fun attach(context: Context, prefs: PrefStore, scope: CoroutineScope) {
        val app = context.applicationContext
        scope.launch {
            combine(prefs.pref(SyncOnPref), prefs.pref(SyncReachablePref)) { on, reachable -> on && reachable }.distinctUntilChanged().collect { run ->
                if (run) SyncKeepAliveService.start(app) else SyncKeepAliveService.stop(app)
            }
        }
    }
}

/** What the system lets this app do in the background, asked and changed through its dialogs and settings from [activity]. */
class AndroidBackgroundReach(
    private val activity: ComponentActivity,
    private val askNotifications: suspend () -> Boolean,
) : BackgroundReach {
    private val power = activity.getSystemService(PowerManager::class.java)
    private val manager = activity.getSystemService(ActivityManager::class.java)
    private val notifications = activity.getSystemService(NotificationManager::class.java)
    private val exempt = MutableStateFlow(read())
    private val limit = MutableStateFlow(readLimit())
    private val notify = MutableStateFlow(readNotify())
    private val wifiName = MutableStateFlow(readWifiName())

    override val batteryExempt: StateFlow<Boolean> get() = exempt

    override val wifiNameAllowed: StateFlow<Boolean> get() = wifiName

    override val backgroundLimit: StateFlow<BackgroundLimit> get() = limit

    override val notificationsAllowed: StateFlow<Boolean> get() = notify

    override val needsNotificationPermission: Boolean
        get() = Build.VERSION.SDK_INT >= 33 && activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    override suspend fun requestNotifications(): Boolean = askNotifications()

    override fun allowNotifications() {
        activity.lifecycleScope.launch {
            // why: after two refusals Android answers no without asking, and only the settings page can allow it
            val granted = askNotifications()
            if (!granted && Build.VERSION.SDK_INT >= 33 && !activity.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) openNotificationSettings()
        }
    }

    /** Reads the exemption, the limit and the permissions again; the user may have changed them in the system settings. */
    fun refresh() {
        exempt.value = read()
        limit.value = readLimit()
        notify.value = readNotify()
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
            val _ = runCatching { activity.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }
    }

    override fun openNotificationSettings() = openPage(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName))

    override fun openAppSettings() = openPage(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${activity.packageName}".toUri()))

    // why: some makers remove a settings page, and a tap on it must not close the app
    private fun openPage(settings: Intent) {
        val _ = runCatching { activity.startActivity(settings) }
    }

    private fun readLimit(): BackgroundLimit = backgroundLimit(exempt = read(), restricted = manager?.isBackgroundRestricted == true)

    // why: a person can block the channel of new uploads alone; it is missing until the first notification makes it
    private fun readNotify(): Boolean = notifications == null ||
        (notifications.areNotificationsEnabled() && notifications.getNotificationChannel(AndroidUploads.CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE)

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
        get<CoroutineScope>(AppScope).launch {
            try {
                get<AndroidStart>()
                val prefs = get<PrefStore>()
                if (prefs.prefValue(SyncOnPref) && prefs.prefValue(SyncReachablePref)) SyncKeepAliveService.start(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}
