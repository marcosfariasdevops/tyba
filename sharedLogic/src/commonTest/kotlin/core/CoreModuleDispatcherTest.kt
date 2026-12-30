package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import androidx.room.Room
import androidx.room.RoomDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.test.runTest
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private class CountingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
    private val dispatches = AtomicInt(0)

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        val _ = dispatches.incrementAndFetch()
        delegate.dispatch(context, block)
    }

    val count: Int get() = dispatches.load()
}

private fun countingIoDispatcher(delegate: CoroutineDispatcher = Dispatchers.IO): CountingDispatcher = CountingDispatcher(delegate)

class CoreModuleDispatcherTest {
    @Test fun tybaDatabaseUsesInjectedIoDispatcher() = runTest {
        val io = countingIoDispatcher()
        val koin = koinApplication {
            modules(
                coreModule(ioDispatcher = io),
                module { single<RoomDatabase.Builder<TybaDatabase>> { Room.inMemoryDatabaseBuilder<TybaDatabase>() } },
            )
        }.koin
        val db = koin.get<TybaDatabase>()
        try {
            val before = io.count
            db.subscriptions().upsert(Subscription("yt", "channel", "Channel"))
            assertTrue(io.count > before, "query did not run on the injected ioDispatcher")
            assertEquals("Channel", db.subscriptions().get("yt", "channel")?.name)
        } finally {
            db.close()
            koin.close()
        }
    }
}
