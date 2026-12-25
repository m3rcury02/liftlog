package io.github.m3rcury02.liftlog.sync

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import io.github.m3rcury02.liftlog.LiftLogApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Syncs a few minutes after the app was left, once there's a connection. */
class SyncJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val sync = (application as LiftLogApp).container.sync
        work =
            CoroutineScope(Dispatchers.Default).launch {
                val done = sync.sync()
                jobFinished(params, !done)
            }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }

    companion object {
        const val ID = 1

        /** Long enough that a workout, which leaves the app after every set, is one upload and not twenty. */
        private const val WAIT_MS = 5 * 60 * 1000L

        /** Asking again starts the wait again. */
        fun schedule(context: Context) {
            val job =
                JobInfo.Builder(ID, ComponentName(context, SyncJob::class.java))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setMinimumLatency(WAIT_MS)
                    .setPersisted(true)
                    .build()
            context.getSystemService(JobScheduler::class.java).schedule(job)
        }

        fun cancel(context: Context) = context.getSystemService(JobScheduler::class.java).cancel(ID)
    }
}
