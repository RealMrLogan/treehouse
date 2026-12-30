package io.github.realmrlogan.treehouse

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.widget.TextView
import android.window.OnBackInvokedDispatcher
import io.github.realmrlogan.treehouse.rules.Font
import io.github.realmrlogan.treehouse.rules.mayUpdate
import io.github.realmrlogan.treehouse.ui.Colors
import io.github.realmrlogan.treehouse.ui.typeface
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread

/**
 * Takes the place of Android's installer in user mode. An approved app that offers its own update hands the file to
 * this screen, which installs it without questions. Anything but a newer version of an approved app is refused.
 */
class UpdateActivity : Activity() {
    private lateinit var message: TextView
    private var updating: String? = null

    private val installed = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
            val app = updating
            if (status == PackageInstaller.STATUS_SUCCESS && app != null) {
                treehouse.apps.open(app)
                finish()
            } else {
                Log.w(TAG, "Not installed: $status ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
                fail()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        message = TextView(this).apply {
            setText(R.string.update_running)
            textSize = 28f
            setTextColor(Color.WHITE)
            typeface = context.typeface(Font.CLEAN, 600)
            gravity = Gravity.CENTER
            setBackgroundColor(Colors.BACKGROUND)
        }
        setContentView(message)
        registerReceiver(installed, IntentFilter(ACTION_INSTALLED), RECEIVER_NOT_EXPORTED)
        val file = intent.data
        if (file == null || !treehouse.userMode.isWanted) return finish()
        // Leaving halfway would hide the result.
        onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) {
            if (updating == null) finish()
        }
        // A rotation does not start this again: the manifest keeps the activity through every change.
        thread { install(file) }
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(installed)
    }

    private fun install(source: Uri) {
        // Checked and installed from a copy of our own, which the other app cannot swap in between.
        val copy = File.createTempFile("update", ".apk", cacheDir)
        try {
            contentResolver.openInputStream(source)?.use { input -> copy.outputStream().use(input::copyTo) }
                ?: throw IOException("Nothing to read")
            val installer = treehouse.installer
            val update = installer.read(copy)
            val name = update?.first
            val current = name?.let(installer::installedVersion)
            if (name == null || !mayUpdate(name, update.second, current, treehouse.settings.approved)) {
                Log.w(TAG, "Refused an update of $name")
                return runOnUiThread(::fail)
            }
            updating = name
            installer.install(name, copy, ACTION_INSTALLED)
        } catch (e: IOException) {
            Log.w(TAG, "Could not read the update", e)
            runOnUiThread(::fail)
        } catch (e: SecurityException) {
            Log.w(TAG, "Could not read the update", e)
            runOnUiThread(::fail)
        } finally {
            copy.delete()
        }
    }

    private fun fail() {
        updating = null
        message.setText(R.string.update_failed)
        message.setOnClickListener { finish() }
    }

    companion object {
        private const val TAG = "Treehouse"
        private const val ACTION_INSTALLED = "io.github.realmrlogan.treehouse.INSTALLED"
    }
}
