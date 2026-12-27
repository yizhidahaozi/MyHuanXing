package com.myhuanxing.app.manager.mock

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.myhuanxing.app.R
import com.myhuanxing.app.data.repository.PreferencesRepository
import com.myhuanxing.app.manager.MainActivity
import com.myhuanxing.app.manager.log.RunLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service that keeps MyHuanXing unfrozen while [MockProviderEngine] pushes
 * test-provider locations at high frequency (120 ms startup burst, then 200 ms continuous
 * injection with 120 ms recovery bursts).
 *
 * Developer mode has no LSPosed hook in the target app: its location only stays mocked while
 * this process keeps calling `setTestProviderLocation`. Without a foreground service, switching
 * to the target app lets Android (especially OEM ROMs) kill MyHuanXing within ~1 s; the test
 * providers are removed with the process and the target app immediately falls back to the real
 * fix. On Android 14+ the service requests the `location` FGS type when fine location is
 * granted, so the system treats the process as in-use for location while in the background.
 *
 * Returns START_STICKY so that if the system does reclaim the process the service is recreated
 * and restores the in-memory test-provider engine from the persisted `isPlaying` state.
 */
class MockProviderService : Service() {

    companion object {
        private const val CHANNEL_ID = "mock_provider"
        private const val NOTIFICATION_ID = 4202
        private const val ACTION_START = "com.myhuanxing.app.mock.START"
        private const val ACTION_STOP = "com.myhuanxing.app.mock.STOP"

        /** True once onStartCommand has successfully entered the foreground. */
        @Volatile
        private var started = false

        /** Starts (or refreshes) the keep-alive foreground service. Never throws. */
        fun start(context: Context): Boolean {
            if (started) return true
            return runCatching {
                ContextCompat.startForegroundService(
                    context.applicationContext,
                    Intent(context.applicationContext, MockProviderService::class.java)
                        .setAction(ACTION_START),
                )
                true
            }.onFailure {
                RunLog.w(
                    "Service",
                    "startForegroundService failed: ${it.javaClass.simpleName}: ${it.message}",
                )
            }.getOrDefault(false)
        }

        /** True only after onStartCommand has successfully entered foreground mode. */
        fun isForegroundStarted(): Boolean = started

        /** Stops the keep-alive service when no test-provider session is running. */
        fun stop(context: Context) {
            started = false
            runCatching {
                context.applicationContext.stopService(
                    Intent(context.applicationContext, MockProviderService::class.java),
                )
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Handle the notification's Stop action before the foreground gate: even if the system
        // refuses to start a foreground service from the background, the running engine and its
        // persisted `isPlaying` flag must still be cleared when the user taps Stop.
        if (intent?.action == ACTION_STOP) {
            RunLog.i("Service", "stop action")
            SpoofEngine.stop(this)
            scope.launch { PreferencesRepository(applicationContext).saveIsPlaying(false) }
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            started = false
            stopSelf()
            return START_NOT_STICKY
        }
        if (!startInForeground()) {
            started = false
            stopSelf()
            return START_NOT_STICKY
        }
        started = true
        acquireWakeLock()
        if (intent == null) {
            // START_STICKY restart after the process was reclaimed: bring the test-provider
            // engine back from prefs instead of leaving a notification with nothing running.
            RunLog.i("Service", "system restarted keep-alive, restoring engine")
            restoreEngineIfNeeded()
        } else {
            RunLog.i("Service", "keep-alive foreground started")
        }
        return START_STICKY
    }

    override fun onDestroy() {
        RunLog.i("Service", "destroyed engineRunning=${MockProviderEngine.isRunning()}")
        started = false
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }

    /** Keeps the CPU awake so the 120-200 ms injection cadence is not stretched by deep sleep. */
    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val powerManager = getSystemService(PowerManager::class.java) ?: return
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "MyHuanXing:mock_provider",
        ).apply {
            setReferenceCounted(false)
            runCatching { acquire() }.onFailure {
                RunLog.w("Service", "wakeLock acquire failed: ${it.javaClass.simpleName}: ${it.message}")
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching { wakeLock?.let { if (it.isHeld) it.release() } }
        wakeLock = null
    }

    /** Rebuilds the engine in this process when the system restarts the sticky service. */
    private fun restoreEngineIfNeeded() {
        scope.launch {
            val repo = PreferencesRepository(applicationContext)
            if (!repo.getIsPlaying()) return@launch
            val mode = repo.getRuntimeMode()
            if (!SpoofEngine.usesTestProvider(mode)) return@launch
            if (MockProviderEngine.isRunning()) return@launch
            val point = repo.getLastClickedLocation() ?: return@launch
            val result = SpoofEngine.start(
                applicationContext,
                mode,
                point.latitude,
                point.longitude,
                repo,
            )
            RunLog.i(
                "Service",
                "restore engine mode=$mode " + when {
                    result.cancelled -> "cancelled"
                    result.error == null -> "ok"
                    else -> "FAILED: ${result.error}"
                },
            )
        }
    }

    private fun startInForeground(): Boolean {
        val notification = runCatching { buildNotification() }.getOrElse {
            RunLog.w(
                "Service",
                "build notification failed: ${it.javaClass.simpleName}: ${it.message}",
            )
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val types = buildList {
                if (hasFineLocation()) add(ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
                add(ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            }
            for (type in types) {
                runCatching {
                    startForeground(NOTIFICATION_ID, notification, type)
                }.onSuccess {
                    return true
                }.onFailure {
                    RunLog.w(
                        "Service",
                        "startForeground type=$type failed: ${it.javaClass.simpleName}: ${it.message}",
                    )
                }
            }
            return false
        }
        return runCatching { startForeground(NOTIFICATION_ID, notification) }.isSuccess
    }

    private fun hasFineLocation(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun buildNotification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.mock_notification_channel),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this, 0,
            Intent(this, MockProviderService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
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
