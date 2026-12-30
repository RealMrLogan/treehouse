package io.github.realmrlogan.treehouse

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import kotlin.concurrent.thread

/** Updates the apps from the store, then Treehouse itself. */
class SelfUpdateJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        if (!treehouse.lock.isOwner) return false
        thread {
            // Last, because updating Treehouse ends this job.
            treehouse.store.update(treehouse.settings.approved)
            treehouse.selfUpdate.run()
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters) = false

    companion object {
        private const val JOB = 1
        private const val EVERY_12_HOURS = 12 * 3_600_000L

        /** Checks twice a day, but only while nobody has used the device for a while: installing closes the app. */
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
