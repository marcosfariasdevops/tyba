package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.UploadWork
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.concurrent.Volatile

/**
 * What the platform reports about the device and the app's own on-screen state: the network's cost, the battery, an open reader, the
 * WebView engine and where new uploads are posted. Koin holds one ([coreModule]); `androidApp` and `desktopApp` set it, the shared code reads it.
 */
public class DeviceState {
    // why: the platform sets it (Android's ConnectivityManager, the desktop's network portal); unknown counts as unmetered
    public val metered: MutableStateFlow<Boolean> = MutableStateFlow(false)

    // why: Android and iOS set it from the battery; the desktop counts as plugged in
    public val onBattery: MutableStateFlow<Boolean> = MutableStateFlow(false)

    /** True while a chapter is open in the reader, so the screen stays on under the keep-awake setting (docs/reader.md). */
    public val reading: MutableStateFlow<Boolean> = MutableStateFlow(false)

    /** Platform WebView engine adapter (ADR 0003); null when the platform provides none. */
    @Volatile public var webView: WebViewBackend? = null

    /** The platform posts these; set once at start. See [NewUploadsPref]. */
    @Volatile public var onNewUploads: (suspend (List<UploadWork>) -> Unit)? = null
}
