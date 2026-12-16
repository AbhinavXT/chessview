package com.abhinavxt.chessview.data.analysis

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.abhinavxt.chessview.ChessViewApp
import com.abhinavxt.chessview.MainActivity
import com.abhinavxt.chessview.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Keep-alive and notification only: the analysis itself runs in the app scope (AnalysisHost). Started when work
 * begins, stops itself when the host reports nothing running.
 */
class AnalysisService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watching: Job? = null
    private var lastStartId = 0
    private val nm by lazy { getSystemService(NotificationManager::class.java) }
    private val open by lazy { PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE) }
    private val cancel by lazy {
        PendingIntent.getService(this, 1, Intent(this, AnalysisService::class.java).setAction(ACTION_CANCEL), PendingIntent.FLAG_IMMUTABLE)
    }

    override fun onCreate() {
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Analysis", NotificationManager.IMPORTANCE_LOW))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        val host = (application as ChessViewApp).container.analysisHost
        if (intent?.action == ACTION_CANCEL) host.cancelAll()
        // Must call startForeground promptly after startForegroundService, before we know the real state.
        startForeground(ID, build(AnalysisNotice("Analysing", "Starting")), type())
        if (watching == null) watching = scope.launch {
            host.notice.collect { n ->
                if (n == null) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    // Only the latest start request: a newer startForegroundService keeps the service alive.
                    stopSelf(lastStartId)
                } else nm.notify(ID, build(n))
            }
        }
        return START_NOT_STICKY // the work lives in the process; a killed process has nothing to resume
    }

    override fun onDestroy() { scope.cancel() }

    private fun type() = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0

    private fun build(n: AnalysisNotice): Notification {
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_sync).setContentTitle(n.title).setContentText(n.text)
            .setProgress(n.total, n.done, n.total == 0).setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setContentIntent(open).addAction(0, "Cancel", cancel)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE).build()
    }

    companion object {
        private const val ID = 1
        private const val CHANNEL = "analysis"
        private const val ACTION_CANCEL = "com.abhinavxt.chessview.CANCEL_ANALYSIS"

        /** Falls back to running without the service when Android refuses (e.g. a background start). */
        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, AnalysisService::class.java))
            } catch (e: IllegalStateException) { // includes ForegroundServiceStartNotAllowedException
                android.util.Log.w("AnalysisService", "Foreground start not allowed; analysis runs without it", e)
            }
        }
    }
}
