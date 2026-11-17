package io.gitlab.marcosfariasdev.tyba

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import io.gitlab.marcosfariasdev.tyba.core.download.watchPlayback
import io.gitlab.marcosfariasdev.tyba.core.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.download.AndroidDownloads
import io.gitlab.marcosfariasdev.tyba.player.AndroidPlayerPlatform
import io.gitlab.marcosfariasdev.tyba.ui.App
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerUi
import kotlinx.coroutines.MainScope

private var player: PlayerUi? = null

class MainActivity : ComponentActivity() {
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
        setContent { App(lib, p) }
    }
}
