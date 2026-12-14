package com.cronoszip.app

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
import android.os.PowerManager

/**
 * Keeps the extraction's process in the foreground and the CPU awake while a
 * run goes. Without this the system is free to background the process once the
 * screen turns off or another app comes forward, and the run crawls (only a
 * few kilobytes a second) instead of finishing at storage speed.
 *
 * The run itself stays in `CronosViewModel`; the service only holds the
 * process and the wake lock, and shows the ongoing notification.
 */
class ExtractionService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Extraction", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
                setSound(null, null)
            },
        )
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_cronoszip)
            .setContentTitle("Extracting archive")
            .setContentText("The extraction continues while the screen is off.")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setContentIntent(open)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        if (wakeLock?.isHeld != true) {
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "cronoszip:extraction")
                .apply {
                    setReferenceCounted(false)
                    acquire(WAKE_LOCK_MILLIS)
                }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "extraction"
        private const val NOTIFICATION_ID = 1

        // Longer than any run needs, so it only guards against a lock that is
        // never released.
        private const val WAKE_LOCK_MILLIS = 7L * 60 * 60 * 1000

        fun start(context: Context) {
            context.startForegroundService(Intent(context, ExtractionService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ExtractionService::class.java))
        }
    }
}
