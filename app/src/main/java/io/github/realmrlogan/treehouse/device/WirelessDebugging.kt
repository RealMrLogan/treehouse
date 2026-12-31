package io.github.realmrlogan.treehouse.device

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import java.net.NetworkInterface
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit

private const val TAG = "Treehouse"
private const val SECONDS = 15L

/** Finds this device's own wireless debugging. Android picks a new port for it each time and announces it on the Wi-Fi. */
class WirelessDebugging(private val context: Context) {
    private val network = context.getSystemService(NsdManager::class.java)

    /** The port that takes a pairing code. It is only open while Android shows one. */
    fun pairingPort() = findPort("_adb-tls-pairing._tcp")

    /** The port that takes commands from paired computers. */
    fun commandPort() = findPort("_adb-tls-connect._tcp")

    private fun findPort(type: String): Int? {
        val ports = ArrayBlockingQueue<Int>(8)
        val callbacks = ConcurrentLinkedQueue<NsdManager.ServiceInfoCallback>()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(service: NsdServiceInfo) {
                val callback = PortCallback(ports::offer)
                callbacks += callback
                network.registerServiceInfoCallback(service, context.mainExecutor, callback)
            }

            override fun onStartDiscoveryFailed(type: String, error: Int) {
                Log.w(TAG, "Cannot look for $type: $error")
            }

            override fun onDiscoveryStarted(type: String) = Unit
            override fun onDiscoveryStopped(type: String) = Unit
            override fun onServiceLost(service: NsdServiceInfo) = Unit
            override fun onStopDiscoveryFailed(type: String, error: Int) = Unit
        }
        network.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
        try {
            return ports.poll(SECONDS, TimeUnit.SECONDS)
        } finally {
            stop { network.stopServiceDiscovery(listener) }
            callbacks.forEach { stop { network.unregisterServiceInfoCallback(it) } }
        }
    }

    /** Android throws if it had already given up on a search by itself. */
    private fun stop(search: () -> Unit) = try {
        search()
    } catch (e: IllegalArgumentException) {
        Log.i(TAG, "The search had ended", e)
    }

    /** Leaves out other devices on the same Wi-Fi, which announce theirs too. */
    private class PortCallback(private val found: (Int) -> Unit) : NsdManager.ServiceInfoCallback {
        override fun onServiceUpdated(service: NsdServiceInfo) {
            if (service.hostAddresses.any { NetworkInterface.getByInetAddress(it) != null }) found(service.port)
        }

        override fun onServiceInfoCallbackRegistrationFailed(error: Int) = Unit
        override fun onServiceLost() = Unit
        override fun onServiceInfoCallbackUnregistered() = Unit
    }
}
