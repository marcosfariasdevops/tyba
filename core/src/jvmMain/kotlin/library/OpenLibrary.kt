package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.runBlocking
import io.gitlab.marcosfariasdev.tyba.core.network.watchNetwork
import io.gitlab.marcosfariasdev.tyba.core.network.applyNetwork
import androidx.room.Room
import java.io.File

public fun openLibrary(dataDir: File): Library {
    dataDir.mkdirs()
    return Library(Room.databaseBuilder<TybaDatabase>(File(dataDir, "tyba.db").absolutePath).tyba()).withNetwork()
}

// why: the stored proxy and resolver are read before anything can make a request, so the first one cannot go around them
internal fun Library.withNetwork(): Library = apply {
    runBlocking { applyNetwork() }
    watchNetwork()
}

public fun desktopDataDir(): File =
    File(System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotEmpty() } ?: "${System.getProperty("user.home")}/.local/share", "tyba")
