package io.gitlab.marcosfariasdev.tyba

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import io.gitlab.marcosfariasdev.tyba.core.download.watchPlayback
import io.gitlab.marcosfariasdev.tyba.core.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.download.AndroidDownloads
import io.gitlab.marcosfariasdev.tyba.player.AndroidPlayerPlatform
import io.gitlab.marcosfariasdev.tyba.ui.App
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerUi
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private var player: PlayerUi? = null

class MainActivity : ComponentActivity() {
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
        setContent { App(lib, p) }
    }
}
