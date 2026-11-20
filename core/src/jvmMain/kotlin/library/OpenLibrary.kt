package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Room
import java.io.File

public fun openLibrary(dataDir: File): Library {
    dataDir.mkdirs()
    return Library(Room.databaseBuilder<TybaDatabase>(File(dataDir, "tyba.db").absolutePath).tyba()).withNetwork()
}

public fun desktopDataDir(): File =
    File(System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotEmpty() } ?: "${System.getProperty("user.home")}/.local/share", "tyba")
