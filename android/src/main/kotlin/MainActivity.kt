package io.gitlab.marcosfariasdev.tyba

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.openLibrary
import io.gitlab.marcosfariasdev.tyba.core.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.player.AndroidPlayerPlatform
import io.gitlab.marcosfariasdev.tyba.ui.App
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerUi
import kotlinx.coroutines.MainScope

private var library: Library? = null
private var player: PlayerUi? = null

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val lib = library ?: openLibrary(applicationContext).also { library = it }
        val platform = AndroidPlayerPlatform.get(applicationContext)
        val p = player ?: PlayerUi(lib, PlayerController(lib, platform.engine, MainScope()), platform).also { player = it }
        platform.attach(this)
        setContent { App(lib, p) }
    }
}
