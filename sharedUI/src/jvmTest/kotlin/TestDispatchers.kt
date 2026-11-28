package io.gitlab.marcosfariasdev.tyba.sharedui

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal fun unconfinedScope(dispatcher: CoroutineDispatcher = Dispatchers.Unconfined): CoroutineScope = CoroutineScope(dispatcher)

internal fun realScope(dispatcher: CoroutineDispatcher = Dispatchers.Default): CoroutineScope = CoroutineScope(dispatcher + SupervisorJob())

internal suspend fun <T> onRealThread(dispatcher: CoroutineDispatcher = Dispatchers.Default, block: suspend CoroutineScope.() -> T): T = withContext(dispatcher, block)

internal suspend fun realDelay(millis: Long) = onRealThread { delay(millis) }
