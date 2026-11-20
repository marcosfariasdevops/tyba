package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.runBlocking
import io.gitlab.marcosfariasdev.tyba.core.network.watchNetwork
import io.gitlab.marcosfariasdev.tyba.core.network.applyNetwork
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.room.Room

public fun openLibrary(context: Context): Library {
    val app = context.applicationContext
    return Library(Room.databaseBuilder<TybaDatabase>(app, app.getDatabasePath("tyba.db").absolutePath).tyba()).withNetwork().also { trackMetered(app, it) }
}

// why: the stored proxy and resolver are read before anything can make a request, so the first one cannot go around them
internal fun Library.withNetwork(): Library = apply {
    runBlocking { applyNetwork() }
    watchNetwork()
}

private fun trackMetered(app: Context, library: Library) {
    app.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            library.metered.value = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        }
        override fun onLost(network: Network) { library.metered.value = false }
    })
}
