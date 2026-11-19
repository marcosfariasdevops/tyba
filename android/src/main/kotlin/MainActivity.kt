package io.gitlab.marcosfariasdev.tyba

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import android.view.WindowManager
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import io.gitlab.marcosfariasdev.tyba.core.download.watchPlayback
import io.gitlab.marcosfariasdev.tyba.core.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.core.lock.AppLock
import io.gitlab.marcosfariasdev.tyba.core.lock.appLock
import io.gitlab.marcosfariasdev.tyba.download.AndroidDownloads
import io.gitlab.marcosfariasdev.tyba.lock.AndroidOsAuth
import io.gitlab.marcosfariasdev.tyba.player.AndroidPlayerPlatform
import io.gitlab.marcosfariasdev.tyba.ui.App
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerUi
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private var player: PlayerUi? = null

// why: one lock per process, so a cold start locks and a recreated Activity does not (ADR 0017)
private var lock: AppLock? = null

// why: BiometricPrompt needs a FragmentActivity
class MainActivity : FragmentActivity() {
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val lib = AndroidDownloads.library(applicationContext)
        val platform = AndroidPlayerPlatform.get(applicationContext)
        val p = player ?: run {
            val downloads = AndroidDownloads.get(applicationContext)
            val controller = PlayerController(lib, platform.engine, MainScope())
            downloads.watchPlayback(controller, MainScope(), lib.clock)
            PlayerUi(lib, controller, platform, downloads)
        }.also { player = it }
        platform.attach(this)
        // without the permission downloads still run; only the notification is hidden
        lifecycleScope.launch {
            AndroidDownloads.get(applicationContext).busy.first { it }
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val l = lock ?: lib.appLock(MainScope(), needsSecret = false).also { lock = it }
        val auth = AndroidOsAuth(this)
        lifecycleScope.launch { l.enabled.collect(::hideFromRecents) }
        setContent { App(lib, p, lock = l, osAuth = auth) }
    }

    override fun onStart() {
        super.onStart()
        lock?.back()
    }

    override fun onStop() {
        super.onStop()
        lock?.away()
    }

    // why: API 33+ can skip only the Overview snapshot; below, FLAG_SECURE is the one way, and it also blocks screenshots of the app
    private fun hideFromRecents(hide: Boolean) {
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!hide)
        else if (hide) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}
