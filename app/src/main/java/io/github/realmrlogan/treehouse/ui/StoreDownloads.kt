package io.github.realmrlogan.treehouse.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Handler
import android.os.Looper
import android.util.Log
import io.github.realmrlogan.treehouse.data.Store
import io.github.realmrlogan.treehouse.rules.StoreApp
import java.io.IOException
import java.util.concurrent.Executors

/** Gets apps from the store one after the other, and knows how far each one is. Only for the main thread. */
class StoreDownloads(private val context: Context, private val store: Store, private val changed: () -> Unit) {

    sealed interface State {
        data object Waiting : State
        data class Downloading(val percent: Int) : State
        data object Installing : State
        data object Failed : State
    }

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val states = mutableMapOf<String, State>()

    private val installed = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val name = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME) ?: return
            val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
            if (status != PackageInstaller.STATUS_SUCCESS) {
                Log.w(TAG, "Not installed: $status ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
            }
            report(name, if (status == PackageInstaller.STATUS_SUCCESS) null else State.Failed)
        }
    }

    init {
        context.registerReceiver(installed, IntentFilter(ACTION_INSTALLED), Context.RECEIVER_NOT_EXPORTED)
    }

    /** Null for an app that nobody asked for, or that is ready. */
    fun state(packageName: String) = states[packageName]

    fun start(app: StoreApp) {
        val name = app.packageName
        if (states[name] !in setOf(null, State.Failed)) return
        report(name, State.Waiting)
        worker.execute {
            try {
                store.install(app, ACTION_INSTALLED) { percent ->
                    main.post { report(name, if (percent < 100) State.Downloading(percent) else State.Installing) }
                }
            } catch (e: IOException) {
                Log.w(TAG, "Could not get $name", e)
                main.post { report(name, State.Failed) }
            }
        }
    }

    fun close() {
        context.unregisterReceiver(installed)
        worker.shutdown()
    }

    private fun report(name: String, state: State?) {
        if (state == null) states -= name else states[name] = state
        changed()
    }

    private companion object {
        const val TAG = "Treehouse"
        const val ACTION_INSTALLED = "io.github.realmrlogan.treehouse.STORE_INSTALLED"
    }
}
