package io.github.realmrlogan.treehouse

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread
import org.json.JSONException
import org.json.JSONObject

/** Keeps Treehouse itself up to date from its GitHub releases. */
class SelfUpdate(private val context: Context) {
    enum class Result { LATEST, INSTALLING, FAILED }

    /** Downloads and installs a newer release. Android closes Treehouse for that. Call it off the main thread. */
    fun run(): Result {
        val file = File(context.cacheDir, "treehouse.apk")
        return try {
            val release = open(BuildConfig.RELEASES_URL).use { it.reader().readText() }
            val address = newer(release, BuildConfig.VERSION_CODE.toLong()) ?: return Result.LATEST
            open(address).use { input -> file.outputStream().use(input::copyTo) }
            val installer = Installer(context)
            val (name, version) = installer.read(file) ?: throw IOException("Not an app")
            val own = context.packageName
            if (!Installer.mayUpdate(name, version, installer.installedVersion(own), setOf(own))) return Result.LATEST
            installer.install(own, file, ACTION_DONE)
            Result.INSTALLING
        } catch (e: IOException) {
            Log.w(TAG, "No update", e)
            Result.FAILED
        } catch (e: JSONException) {
            Log.w(TAG, "GitHub sent something unexpected", e)
            Result.FAILED
        } finally {
            file.delete()
        }
    }

    private fun open(address: String) = (URL(address).openConnection() as HttpURLConnection).run {
        connectTimeout = 20_000
        readTimeout = 20_000
        setRequestProperty("User-Agent", "Treehouse")
        if (responseCode != HttpURLConnection.HTTP_OK) {
            disconnect()
            throw IOException("Answer $responseCode")
        }
        inputStream
    }

    companion object {
        private const val TAG = "Treehouse"
        private const val JOB = 1
        private const val EVERY_12_HOURS = 12 * 3_600_000L

        /** Nobody listens to this. A failed update shows in Android's log, and the next check tries again. */
        private const val ACTION_DONE = "io.github.realmrlogan.treehouse.UPDATED"

        /** The address of the app file in [release], or null if it is not newer. Its tag ends in the version code. */
        @Throws(JSONException::class)
        fun newer(release: String, current: Long): String? {
            val json = JSONObject(release)
            val version = json.getString("tag_name").substringAfterLast('.').toLongOrNull() ?: return null
            if (version <= current) return null
            val files = json.getJSONArray("assets")
            return (0 until files.length()).map(files::getJSONObject)
                .firstOrNull { it.getString("name").endsWith(".apk") }
                ?.getString("browser_download_url")
        }

        /** Checks twice a day, but only while nobody has used the tablet for a while: installing closes Treehouse. */
        fun schedule(context: Context) {
            val jobs = context.getSystemService(JobScheduler::class.java)
            if (jobs.getPendingJob(JOB) != null) return
            jobs.schedule(
                JobInfo.Builder(JOB, ComponentName(context, SelfUpdateJob::class.java))
                    .setPeriodic(EVERY_12_HOURS)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setRequiresDeviceIdle(true)
                    .setPersisted(true)
                    .build(),
            )
        }
    }
}

class SelfUpdateJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        if (!Lock(this).isOwner) return false
        thread {
            SelfUpdate(this).run()
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters) = false
}
