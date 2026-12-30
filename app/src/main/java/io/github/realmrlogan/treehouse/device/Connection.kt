package io.github.realmrlogan.treehouse.device

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper

/** Tells [changed] on the main thread how the device is connected, now and after every change, until [close]. */
class Connection(context: Context, private val changed: (State) -> Unit) : AutoCloseable {
    enum class State { NONE, WIFI, OTHER }

    private val connections = context.getSystemService(ConnectivityManager::class.java)
    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, now: NetworkCapabilities) =
            changed(if (now.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) State.WIFI else State.OTHER)

        override fun onLost(network: Network) = changed(State.NONE)
    }

    init {
        // Without any network, Android would not call at all.
        if (connections.activeNetwork == null) changed(State.NONE)
        connections.registerDefaultNetworkCallback(callback, Handler(Looper.getMainLooper()))
    }

    override fun close() = connections.unregisterNetworkCallback(callback)
}
