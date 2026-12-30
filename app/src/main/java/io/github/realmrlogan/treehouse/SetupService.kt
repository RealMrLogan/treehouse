package io.github.realmrlogan.treehouse

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.IOException
import java.net.NetworkInterface
import java.security.GeneralSecurityException
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Sets Treehouse up without a computer: it connects to Android's wireless debugging on this same device and runs the
 * command that a computer would. The code goes into a notification, because it is only good while its screen is open.
 */
class SetupService : Service() {
    override fun onBind(intent: Intent) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION, status(R.string.pair_running), ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE)
        val code = intent?.let(RemoteInput::getResultsFromIntent)?.getCharSequence(CODE)?.filter(Char::isDigit)?.toString()
        thread {
            val problem = setUp(code.orEmpty())
            Handler(Looper.getMainLooper()).post { finish(problem) }
        }
        return START_NOT_STICKY
    }

    /** Android allows this for three minutes, which only a hanging connection could reach. */
    override fun onTimeout(startId: Int) = finish(getString(R.string.pair_no_connection))

    private fun finish(problem: String?) {
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (problem == null) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } else {
            ask(this, problem)
        }
        stopSelf()
    }

    /** Returns what went wrong, or null. */
    private fun setUp(code: String): String? {
        if (code.length != 6) return getString(R.string.pair_wrong)
        val adb = Adb()
        try {
            val pairing = findPort(PAIRING) ?: return getString(R.string.pair_no_code)
            try {
                adb.pair(pairing, code)
            } catch (e: IOException) {
                Log.w(TAG, "Not paired", e)
                return getString(R.string.pair_wrong)
            } catch (e: GeneralSecurityException) {
                Log.w(TAG, "Not paired", e)
                return getString(R.string.pair_wrong)
            }
            val port = findPort(CONNECTION) ?: return getString(R.string.pair_no_connection)
            val output = adb.run(port, Lock(this).ownerCommand)
            Log.i(TAG, output)
            if (!Lock(this).isOwner) {
                return if ("account" in output) getString(R.string.pair_accounts) else getString(R.string.pair_failed, output)
            }
            stopDebugging(adb, port)
            return null
        } catch (e: IOException) {
            Log.w(TAG, "No connection", e)
        } catch (e: GeneralSecurityException) {
            Log.w(TAG, "No connection", e)
        }
        return getString(R.string.pair_no_connection)
    }

    /** Setup is done, so the device does not have to stay open to the network. This also ends the connection. */
    private fun stopDebugging(adb: Adb, port: Int) = try {
        adb.run(port, "settings put global adb_wifi_enabled 0")
    } catch (e: IOException) {
        Log.i(TAG, "Wireless debugging is off", e)
    }

    /** The port of a service that this same device announces on the local network. */
    private fun findPort(type: String): Int? {
        val network = getSystemService(NsdManager::class.java)
        val ports = ArrayBlockingQueue<Int>(8)
        val listener = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(service: NsdServiceInfo) =
                network.registerServiceInfoCallback(service, mainExecutor, object : NsdManager.ServiceInfoCallback {
                    override fun onServiceUpdated(service: NsdServiceInfo) {
                        val here = service.hostAddresses.any { NetworkInterface.getByInetAddress(it) != null }
                        if (here) ports.offer(service.port)
                    }

                    override fun onServiceInfoCallbackRegistrationFailed(error: Int) = Unit
                    override fun onServiceLost() = Unit
                    override fun onServiceInfoCallbackUnregistered() = Unit
                })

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
            return ports.poll(15, TimeUnit.SECONDS)
        } finally {
            network.stopServiceDiscovery(listener)
        }
    }

    private fun status(text: Int) = builder(this).setContentText(getString(text)).setOngoing(true).build()

    companion object {
        private const val TAG = "Treehouse"
        private const val CHANNEL = "setup"
        private const val CODE = "code"
        private const val NOTIFICATION = 1
        private const val QUESTION = 2
        private const val PAIRING = "_adb-tls-pairing._tcp"
        private const val CONNECTION = "_adb-tls-connect._tcp"

        /** To show the notification, and to find the port of this device's own wireless debugging. */
        val PERMISSIONS = arrayOf(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.ACCESS_LOCAL_NETWORK)

        /** Shows the notification that takes the code. */
        fun ask(context: Context, text: String = context.getString(R.string.pair_notification)) {
            val field = RemoteInput.Builder(CODE).setLabel(context.getString(R.string.pair_code)).build()
            // Mutable, because Android adds the code to it.
            val answer = PendingIntent.getForegroundService(
                context, 0, Intent(context, SetupService::class.java),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val icon = Icon.createWithResource(context, R.drawable.icon)
            val action = Notification.Action.Builder(icon, context.getString(R.string.pair_enter), answer)
                .addRemoteInput(field)
                .build()
            val notification = builder(context).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
                .addAction(action).setOngoing(true).build()
            manager(context).notify(QUESTION, notification)
        }

        fun cancel(context: Context) = manager(context).cancel(QUESTION)

        private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

        private fun builder(context: Context): Notification.Builder {
            manager(context).createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.pair_channel), NotificationManager.IMPORTANCE_HIGH),
            )
            return Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.icon)
                .setContentTitle(context.getString(R.string.pair_title))
        }
    }
}
