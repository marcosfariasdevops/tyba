package io.gitlab.marcosfariasdev.tyba.core.library

import android.content.Context
import androidx.room.Room

public fun openLibrary(context: Context): Library {
    val app = context.applicationContext
    return Library(Room.databaseBuilder<TybaDatabase>(app, app.getDatabasePath("tyba.db").absolutePath).tyba())
}
