package io.gitlab.marcosfariasdev.tyba

import android.Manifest
import android.content.ContentResolver
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import io.gitlab.marcosfariasdev.tyba.download.AndroidDownloads
import io.gitlab.marcosfariasdev.tyba.lock.AndroidOsAuth
import io.gitlab.marcosfariasdev.tyba.notify.AndroidUploads
import io.gitlab.marcosfariasdev.tyba.player.AndroidPlayerPlatform
import io.gitlab.marcosfariasdev.tyba.reach.AndroidBackgroundReach
import io.gitlab.marcosfariasdev.tyba.scan.ScanActivity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AppScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.Diagnostics
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.watchPlayback
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Awake
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.awake
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncReachablePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.MetadataTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.playingTitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ActiveWatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether
import io.gitlab.marcosfariasdev.tyba.sharedui.App
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PairRequest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.QrScanner
import io.gitlab.marcosfariasdev.tyba.sharedui.torrents.TorrentRequest
import io.gitlab.marcosfariasdev.tyba.voice.AndroidMicrophoneAccess
import io.gitlab.marcosfariasdev.tyba.watch.WatchSessionService
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.get

private var player: PlayerUi? = null

// why: per process, so an invite opened before the Activity is recreated is still shown
private val pairLink = MutableStateFlow<PairRequest?>(null)
private val watchLink = MutableStateFlow<String?>(null)
private val torrentRequest = MutableStateFlow<TorrentRequest?>(null)
private val watchEnd = MutableStateFlow<ActiveWatch.Hosting?>(null)

// why: one lock per process, so a cold start locks and a recreated Activity does not (ADR 0012)
private var lock: AppLock? = null

// why: per process, so the Activity that comes back cancels the grace job an earlier one started
private var syncOff: Job? = null

private const val SYNC_GRACE_MILLIS = 60_000L

// why: BiometricPrompt needs a FragmentActivity
class MainActivity : FragmentActivity() {
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { backgroundReach?.refresh() }

    private val microphone = registerForActivityResult(ActivityResultContracts.RequestPermission()) { get<AndroidMicrophoneAccess>().answered(it) }

    // why: use the same inboxes as opened links so the dialogs wait for an unlock
    private val scanned = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringExtra(ScanActivity.EXTRA_TEXT)?.let { link ->
            if (link.startsWith("tyba://watch?")) watchLink.value = link else pairLink.value = PairRequest(link, scanned = true)
        }
    }

    // why: the config text holds a private key, so it goes to the one waiting caller and is never stored or logged
    private var pendingConfig: ((String) -> Unit)? = null
    private val scannedConfig = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringExtra(ScanActivity.EXTRA_TEXT)?.let { text -> pendingConfig?.invoke(text) }
        pendingConfig = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        get<AndroidStart>()
        val prefs = get<PrefStore>()
        val clock = get<() -> Long>(Clock)
        val watch = get<WatchTogether>()
        val platform = get<AndroidPlayerPlatform>()
        val p = player ?: get<PlayerUi>().also { ui ->
            val downloads = AndroidDownloads.start(applicationContext, get())
            platform.media3.playController = { ui.controller }
            platform.media3.watchController = { ui.controller.takeIf { watch.session.value != null } }
            get<CoroutineScope>(AppScope).launch(Dispatchers.Main) {
                get<MetadataTranslator>().playingTitle(ui.controller.nowPlaying, get<ContentGatekeeper>().contentGate()).collect(platform.media3::showTitle)
            }
            // why: docs/ui.md, "SFW toggle", the lock screen and the notifications name only what the gate shows, also when it changes while something plays
            get<CoroutineScope>(AppScope).launch { get<ContentGatekeeper>().contentGate().combine(ui.controller.nowPlaying, ::Pair).collect { (gate, playing) -> platform.follow(gate, playing) } }
            downloads.watchPlayback(ui.controller, get<CoroutineScope>(AppScope), clock)
            Diagnostics.watchPlayback(ui.controller.nowPlaying, get<CoroutineScope>(AppScope))
        }.also { player = it }
        platform.attach(this)
        get<AndroidMicrophoneAccess>().asks = microphone
        // without the permission downloads still run; only the notification is hidden
        lifecycleScope.launch {
            get<DownloadManager>().busy.first { it }
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val l = lock ?: AppLock.following(prefs, clock, get<CoroutineScope>(AppScope), get()).also { lock = it }
        val auth = AndroidOsAuth(this)
        val reach = AndroidBackgroundReach(this).also { backgroundReach = it }
        // why: the ongoing notification of the keep-alive service shows only with the permission, asked when the user turns the switch on
        lifecycleScope.launch {
            prefs.pref(SyncReachablePref).first { it }
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        lifecycleScope.launch { l.enabled.collect(::hideFromRecents) }
        lifecycleScope.launch { p.controller.awake(prefs, get()).collect { keepScreenOn(it == Awake.SCREEN) } }
        // why: Android 13+ shows new-upload notifications only with the permission, asked when the user turns them on
        lifecycleScope.launch {
            prefs.pref(NewUploadsPref).first { it }
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        // why: after process death a relaunch from Recents redelivers the original intent, which would replay a notification's item or a pairing link
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) openFrom(intent)
        val scanner = if (packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
            object : QrScanner {
                override fun scan() = scanned.launch(Intent(this@MainActivity, ScanActivity::class.java))

                override fun scanWatch() = scanned.launch(Intent(this@MainActivity, ScanActivity::class.java).putExtra(ScanActivity.EXTRA_MODE, ScanActivity.MODE_WATCH))

                override fun scanWireGuard(onText: (String) -> Unit) {
                    pendingConfig = onText
                    scannedConfig.launch(Intent(this@MainActivity, ScanActivity::class.java).putExtra(ScanActivity.EXTRA_MODE, ScanActivity.MODE_WIREGUARD))
                }
            }
        } else {
            null
        }
        setContent { App(lock = l, osAuth = auth, pairLink = pairLink, qrScanner = scanner, watchLink = watchLink, backgroundReach = reach, watchEnd = watchEnd, torrentRequest = torrentRequest) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFrom(intent)
    }

    private fun openFrom(intent: Intent?) {
        if (intent?.action == WatchSessionService.ACTION_CONFIRM_END) {
            val watch = get<WatchTogether>()
            WatchSessionService.creatorForEndRequest(intent.identifier, watch)?.let { watchEnd.value = it }
            intent.identifier = null
            return
        }
        intent?.data?.takeIf { it.scheme == "tyba" && it.host == "pair" }?.let { uri ->
            pairLink.value = PairRequest(uri.toString(), scanned = false)
            intent.data = null
            return
        }
        intent?.data?.takeIf { it.scheme == "tyba" && it.host == "watch" }?.let { uri ->
            watchLink.value = uri.toString()
            intent.data = null
            return
        }
        intent?.data?.takeIf { it.scheme.equals("magnet", ignoreCase = true) }?.let { uri ->
            torrentRequest.value = TorrentRequest.Link(uri.toString())
            intent.data = null
            return
        }
        intent?.data?.takeIf { it.scheme == ContentResolver.SCHEME_CONTENT }?.let { uri ->
            lifecycleScope.launch { torrentRequest.value = withContext(get<CoroutineDispatcher>(IoDispatcher)) { contentResolver.torrentFile(uri) } }
            intent.data = null
            return
        }
        val source = intent?.getStringExtra(AndroidUploads.EXTRA_SOURCE) ?: return
        val itemId = intent.getStringExtra(AndroidUploads.EXTRA_ITEM) ?: return
        intent.removeExtra(AndroidUploads.EXTRA_SOURCE)
        val feed = get<FeedRepository>()
        val open = {
            lifecycleScope.launch { feed.item(source, itemId)?.let { player?.open(it.toPlayItem()) } }
            Unit
        }
        // why: ADR 0012, an item opened from a notification waits for the unlock
        lock?.whenOpen(open) ?: open()
    }

    override fun onStart() {
        super.onStart()
        AndroidUploads.inForeground = true
        lock?.back()
        syncOff?.cancel()
        get<SyncHost>().run {
            deviceSyncAllowed.value = true
            onScreen.value = true
        }
    }

    override fun onResume() {
        super.onResume()
        // why: the system's battery dialog only pauses the activity, so its answer is read here and not in onStart
        backgroundReach?.refresh()
    }

    override fun onDestroy() {
        super.onDestroy()
        get<AndroidMicrophoneAccess>().run { if (asks === microphone) asks = null }
    }

    override fun onStop() {
        super.onStop()
        AndroidUploads.inForeground = false
        lock?.away()
        val syncHost = get<SyncHost>()
        syncHost.onScreen.value = false
        // why: a quick switch to another app keeps the connections; Doze cuts them a while after the app leaves the screen anyway
        syncOff?.cancel()
        syncOff = get<CoroutineScope>(AppScope).launch {
            delay(SYNC_GRACE_MILLIS)
            syncHost.deviceSyncAllowed.value = false
        }
    }

    private var backgroundReach: AndroidBackgroundReach? = null

    // why: Media3's network wake mode already keeps the CPU up for audio; only video needs the screen
    private fun keepScreenOn(on: Boolean) {
        if (on) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // why: API 33+ can skip only the Overview snapshot; below, FLAG_SECURE is the one way, and it also blocks screenshots of the app
    private fun hideFromRecents(hide: Boolean) {
        if (Build.VERSION.SDK_INT >= 33) {
            setRecentsScreenshotEnabled(!hide)
        } else if (hide) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}
