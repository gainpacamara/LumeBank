package com.example.notekeeper.services

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Lab 8: downloads the monthly statement in the background. JobScheduler only starts it when the
 * device has a network connection and the battery is not low, and retries it if it is stopped.
 */
class StatementSyncJobService : JobService() {

    private val scope = CoroutineScope(Dispatchers.IO + Job())

    override fun onStartJob(params: JobParameters): Boolean {
        Log.d(TAG, "Statement sync started (job ${params.jobId})")
        scope.launch {
            delay(2000) // simulated statement download
            val count = 18
            context().getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putLong(KEY_LAST_SYNC, System.currentTimeMillis())
                .putInt(KEY_LAST_COUNT, count)
                .apply()
            BankNotifications.statementSynced(context(), count)
            Log.d(TAG, "Statement sync finished: $count transactions")
            jobFinished(params, false)
        }
        return true // work continues on a background thread
    }

    override fun onStopJob(params: JobParameters): Boolean {
        Log.d(TAG, "Statement sync stopped by the system, will retry")
        scope.cancel()
        return true // reschedule
    }

    private fun context(): Context = this

    companion object {
        private const val TAG = "StatementSyncJob"
        const val JOB_ID = 42
        const val PREFS = "statement_sync"
        const val KEY_LAST_SYNC = "last_sync"
        const val KEY_LAST_COUNT = "last_count"

        /** Schedules the sync to run once the constraints are met (at the earliest in 3 s). */
        fun schedule(context: Context): Int {
            val job = JobInfo.Builder(JOB_ID, ComponentName(context, StatementSyncJobService::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setRequiresBatteryNotLow(true)
                .setMinimumLatency(3_000)
                .setBackoffCriteria(10_000, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .setPersisted(true) // survives reboot (RECEIVE_BOOT_COMPLETED)
                .build()
            return context.getSystemService(JobScheduler::class.java).schedule(job)
        }

        fun isPending(context: Context): Boolean =
            context.getSystemService(JobScheduler::class.java).getPendingJob(JOB_ID) != null
    }
}
