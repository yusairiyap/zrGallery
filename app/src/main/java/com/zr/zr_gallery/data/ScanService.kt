package com.zr.zr_gallery.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.zr.zr_gallery.MainActivity
import com.zr.zr_gallery.R
import com.zr.zr_gallery.ZrApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Keeps a long look through the library going after you leave the app, and
 * shows how far it is in a notification with Pause and Stop. The looking
 * itself is done by [Insights]; this only keeps the app awake for it.
 */
class ScanService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var awake: PowerManager.WakeLock? = null
    private var going = false
    private val insights get() = (application as ZrApp).insights
    private val settings get() = (application as ZrApp).settings

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            ServiceCompat.startForeground(this, ID, working(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } catch (e: Exception) {
            // Android allows a few hours a day of this; the scan then goes on while the app is open.
            Log.w("ScanService", "Can't go on in the background", e)
            stopSelf()
            return START_NOT_STICKY
        }
        running = this
        if (intent?.action == RESUME) {
            (application as ZrApp).repo.load()
            settings.changeSmartHold("")
            insights.start()
        }
        if (!going) {
            going = true
            awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "zrgallery:scan")
                .apply { setReferenceCounted(false); acquire(6 * 3_600_000L) }
            scope.launch {
                while (tick()) delay(1000)
                going = false
            }
        }
        return START_NOT_STICKY
    }

    /** Brings the notification up to date. False when there is nothing left to keep going for. */
    fun tick(): Boolean {
        val n = getSystemService(NotificationManager::class.java)
        if (settings.smartHold.isEmpty() && insights.isBusy && insights.progress.value.waiting == null) {
            n.notify(ID, working())
            return true
        }
        // The paused notification takes the place of this one; otherwise it goes.
        ServiceCompat.stopForeground(this, if (settings.smartHold == "paused") ServiceCompat.STOP_FOREGROUND_DETACH else ServiceCompat.STOP_FOREGROUND_REMOVE)
        val p = insights.progress.value
        if (settings.smartHold == "paused") n.notify(ID, paused())
        else if (settings.smartHold.isEmpty() && !insights.isBusy && p.total > 0 && p.done >= p.total && !insights.onScreen) n.notify(DONE_ID, finished(p.total))
        stopSelf()
        return false
    }

    private fun base(): NotificationCompat.Builder {
        channel(this)
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_scan).setContentIntent(open)
            .setOnlyAlertOnce(true).setSilent(true).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
    }

    private fun button(action: String) =
        PendingIntent.getBroadcast(this, 0, Intent(this, ScanButtons::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE)

    private fun working(): Notification {
        val p = insights.progress.value
        return base().setContentTitle("Looking through your photos").setContentText(p.text())
            .setOngoing(true).setProgress(p.total, p.done, p.total == 0)
            .addAction(0, "Pause", button(PAUSE)).addAction(0, "Stop", button(STOP)).build()
    }

    private fun paused(): Notification {
        val p = insights.progress.value
        val resume = PendingIntent.getForegroundService(this, 1, Intent(this, ScanService::class.java).setAction(RESUME), PendingIntent.FLAG_IMMUTABLE)
        return base().setContentTitle("Paused").setContentText("${p.done} of ${p.total} photos and videos")
            .setProgress(p.total, p.done, false)
            .addAction(0, "Resume", resume).addAction(0, "Stop", button(STOP)).build()
    }

    private fun finished(n: Int) = base().setContentTitle("Your photos are sorted")
        .setContentText("$n photos and videos are ready to search").setAutoCancel(true).build()

    /** Android 15 and newer: today's time for background work is used up. */
    override fun onTimeout(startId: Int, fgsType: Int) = stopSelf()

    override fun onDestroy() {
        if (running === this) running = null
        scope.cancel()
        awake?.let { if (it.isHeld) it.release() }
        // Without this service Android may freeze the app at any moment, so stop cleanly.
        if (!insights.onScreen) insights.stop()
        super.onDestroy()
    }

    companion object {
        const val PAUSE = "pause"
        const val STOP = "stop"
        const val RESUME = "resume"
        private const val CHANNEL = "scan"
        private const val ID = 81
        private const val DONE_ID = 82

        /** The service at work, if any. */
        var running: ScanService? = null
            private set

        private fun channel(c: Context) = c.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Smart features", NotificationManager.IMPORTANCE_LOW).apply { description = "How far the look through your photos is" },
        )

        /** Call while the app is on screen. */
        fun start(c: Context) {
            if (running != null) return
            try {
                c.startForegroundService(Intent(c, ScanService::class.java))
            } catch (e: Exception) {
                Log.w("ScanService", "Can't start", e)
            }
        }

        fun clear(c: Context) = c.getSystemService(NotificationManager::class.java).cancel(ID)
    }
}

/** The Pause and Stop buttons of the notification. */
class ScanButtons : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as ZrApp
        when (intent.action) {
            ScanService.PAUSE -> app.settings.changeSmartHold("paused")
            ScanService.STOP -> app.settings.changeSmartHold("stopped")
            else -> return
        }
        ScanService.running?.tick()
    }
}
