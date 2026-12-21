package com.zr.zr_gallery.data

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.zr.zr_gallery.ZrApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Lets the smart index finish big libraries while the phone charges and
 * isn't used. Android decides when, and may stop it at any time.
 */
class SmartScanJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as ZrApp
        app.repo.load()
        work = scope.launch {
            try { app.insights.scan() } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }

    companion object {
        private const val ID = 71

        fun schedule(context: Context, on: Boolean) {
            val s = context.getSystemService(JobScheduler::class.java) ?: return
            if (!on) { s.cancel(ID); return }
            if (s.getPendingJob(ID) != null) return
            s.schedule(
                JobInfo.Builder(ID, ComponentName(context, SmartScanJob::class.java))
                    .setRequiresCharging(true).setRequiresDeviceIdle(true)
                    .setPeriodic(6 * 3_600_000L).build(),
            )
        }
    }
}
