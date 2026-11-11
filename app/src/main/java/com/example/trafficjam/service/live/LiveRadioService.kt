package com.example.trafficjam.service.live

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.trafficjam.MainActivity
import com.example.trafficjam.R

/** Keeps live radio running while driving and in the background; shows "Live-Funk aktiv". */
class LiveRadioService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_LEAVE) {
            LiveRadio.leave(this)
            return START_NOT_STICKY
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.live_channel_name), NotificationManager.IMPORTANCE_LOW)
        )
        val label = intent?.getStringExtra(EXTRA_LABEL).orEmpty()
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.live_notification_title))
            .setContentText(label)
            .setOngoing(true)
            .setContentIntent(
                PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            )
            .addAction(
                0,
                getString(R.string.live_leave),
                PendingIntent.getService(this, 1, Intent(this, LiveRadioService::class.java).setAction(ACTION_LEAVE), PendingIntent.FLAG_IMMUTABLE)
            )
            .build()
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure { stopSelf() }
        return START_NOT_STICKY
    }

    companion object {
        const val EXTRA_LABEL = "label"
        private const val ACTION_LEAVE = "com.example.trafficjam.LIVE_LEAVE"
        private const val CHANNEL_ID = "live_radio"
        private const val NOTIFICATION_ID = 1002
    }
}
