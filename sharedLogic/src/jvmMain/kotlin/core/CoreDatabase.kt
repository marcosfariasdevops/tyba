package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import androidx.room.Room
import androidx.room.RoomDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import okio.Path
import org.koin.core.scope.Scope

internal actual fun Scope.tybaDatabaseBuilder(file: Path): RoomDatabase.Builder<TybaDatabase> = Room.databaseBuilder<TybaDatabase>(file.toString())
