package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import okio.Path
import org.koin.core.scope.Scope

// why: Room on Android opens the file through a Context, which the entry point's androidContext() puts in the graph
internal actual fun Scope.tybaDatabaseBuilder(file: Path): RoomDatabase.Builder<TybaDatabase> = Room.databaseBuilder<TybaDatabase>(get<Context>(), file.toString())
