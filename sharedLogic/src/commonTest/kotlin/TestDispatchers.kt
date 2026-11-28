package io.gitlab.marcosfariasdev.tyba.sharedlogic

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

internal fun defaultTestDispatcher(dispatcher: CoroutineDispatcher = Dispatchers.Default): CoroutineDispatcher = dispatcher

internal fun ioTestDispatcher(dispatcher: CoroutineDispatcher = Dispatchers.IO): CoroutineDispatcher = dispatcher

internal fun unconfinedTestDispatcher(dispatcher: CoroutineDispatcher = Dispatchers.Unconfined): CoroutineDispatcher = dispatcher
