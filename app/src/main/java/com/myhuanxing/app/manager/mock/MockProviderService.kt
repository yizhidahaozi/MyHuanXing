package com.myhuanxing.app.manager.mock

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
import androidx.core.content.ContextCompat
import com.myhuanxing.app.R
import com.myhuanxing.app.data.repository.PreferencesRepository
import com.myhuanxing.app.manager.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service that keeps MyHuanXing unfrozen while [MockProviderEngine] pushes
 * test-provider locations at 1 Hz.
 *
 * Developer mode has no LSPosed hook in the target app: its location only stays mocked while
 * this process keeps calling `setTestProviderLocation`. Without a foreground service, switching
 * to the target app lets Android (especially OEM ROMs) freeze MyHuanXing within seconds; the
 * 1 Hz push stops, the injected fix goes stale, and the target app falls back to the real fix.
 */
class MockProviderService : Service() {

    companion object {
        private const val CHANNEL_ID = "mock_provider"
        private const val NOTIFICATION_ID = 4202
        private const val ACTION_START = "com.myhuanxing.app.mock.START"
        private const val ACTION_STOP = "com.myhuanxing.app.mock.STOP"

        /** Starts (or refreshes) the keep-alive foreground service. Never throws. */
        fun start(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(
                    context.applicationContext,
                    Intent(context.applicationContext, MockProviderService::class.java)
                        .setAction(ACTION_START)
                )
            }
        }

        /** Stops the keep-alive service when no test-provider session is running. */
        fun stop(context: Context) {
            runCatching {
                context.applicationContext.stopService(
                    Intent(context.applicationContext, MockProviderService::class.java)
                )
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startInForeground()
        if (intent?.action == ACTION_STOP) {
            SpoofEngine.stop(this)
            scope.launch { PreferencesRepository(applicationContext).saveIsPlaying(false) }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun startInForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.mock_notification_channel),
                NotificationManager.IMPORTANCE_LOW
            )
        )
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 0,
            Intent(this, MockProviderService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(getString(R.string.mock_notification_title))
            .setContentText(getString(R.string.mock_notification_text))
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.mock_notification_stop), stopIntent)
            .setOngoing(true)
            .build()
    }
}
