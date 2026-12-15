package kotlinx.coroutines.android

import io.gitlab.marcosfariasdev.tyba.sharedui.ImmediateMainDispatcherFactory
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.internal.MainDispatcherFactory

/**
 * The Main of the Android host run, the one `ImmediateMainDispatcherFactory` gives the JVM run.
 */
// why: android.jar is on the host classpath, so kotlinx.coroutines takes the host for Android and skips `ServiceLoader`: it loads the class
// named `kotlinx.coroutines.android.AndroidDispatcherFactory` (and the test module's factory) by name. Without kotlinx-coroutines-android on the classpath,
// this class of the same name is the way to give the host a Main
@OptIn(InternalCoroutinesApi::class)
class AndroidDispatcherFactory : MainDispatcherFactory by ImmediateMainDispatcherFactory()
