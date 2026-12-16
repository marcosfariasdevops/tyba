package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

// why: Room runs queries and invalidation on its own IO dispatcher, which a Compose test clock never sees, so waitForIdle returned before the first rows arrived; Unconfined runs them on the caller, inside the frame the test waits for
public fun testDatabase(queryDispatcher: CoroutineDispatcher = Dispatchers.Unconfined): TybaDatabase = Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(queryDispatcher).build()
