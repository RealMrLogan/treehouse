package io.github.realmrlogan.treehouse

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.widget.TextView
import android.window.OnBackInvokedDispatcher
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread

/**
 * Takes the place of Android's installer in kids mode. An approved app that offers its own update hands the file to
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
                Apps(this@UpdateActivity).open(app)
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
            textSize = 24f
            gravity = Gravity.CENTER
        }
        setContentView(message)
        registerReceiver(installed, IntentFilter(ACTION_INSTALLED), RECEIVER_NOT_EXPORTED)
        val file = intent.data
        val lock = Lock(this)
        if (file == null || !lock.isOwner || !Settings(this).kidsMode) return finish()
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
            val update = packageManager.getPackageArchiveInfo(copy.path, PackageManager.PackageInfoFlags.of(0))
            val name = update?.packageName
            if (!mayUpdate(name, update?.longVersionCode, versionOf(name), Settings(this).approved)) {
                Log.w(TAG, "Refused an update of $name")
                return runOnUiThread(::fail)
            }
            updating = name
            commit(name!!, copy)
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

    private fun versionOf(name: String?): Long? = try {
        name?.let { packageManager.getPackageInfo(it, PackageManager.PackageInfoFlags.of(0)).longVersionCode }
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private fun commit(name: String, file: File) {
        val installer = packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(name)
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("update", 0, file.length()).use { output ->
                file.inputStream().use { it.copyTo(output) }
                session.fsync(output)
            }
            // Mutable, because Android adds the result to it.
            val result = PendingIntent.getBroadcast(
                this,
                id,
                Intent(ACTION_INSTALLED).setPackage(packageName),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            session.commit(result.intentSender)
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

        /** Android itself checks that the update is signed with the same key as the installed app. */
        fun mayUpdate(name: String?, version: Long?, installedVersion: Long?, approved: Set<String>) =
            name != null && name in approved &&
                version != null && installedVersion != null && version > installedVersion
    }
}
