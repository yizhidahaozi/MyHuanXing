package com.myhuanxing.app.manager.control

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Build
import android.os.Process
import android.util.Log
import androidx.annotation.RequiresApi
import com.myhuanxing.app.data.repository.PreferencesRepository
import com.myhuanxing.app.manager.mock.SpoofEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ControlReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "ControlReceiver"

        const val ACTION_START = "com.myhuanxing.app.action.START"
        const val ACTION_STOP = "com.myhuanxing.app.action.STOP"
        const val ACTION_SET_LOCATION = "com.myhuanxing.app.action.SET_LOCATION"

        const val EXTRA_LATITUDE = "latitude"
        const val EXTRA_LONGITUDE = "longitude"
        const val EXTRA_ACCURACY = "accuracy"
        const val EXTRA_START = "start"

        private const val LAT_MIN = -90.0
        private const val LAT_MAX = 90.0
        private const val LON_MIN = -180.0
        private const val LON_MAX = 180.0
        private const val ACCURACY_MAX_METERS = 100_000f
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        // The receiver is exported (so `adb shell am broadcast` can drive it) but must not let an
        // arbitrary installed app start/stop spoofing or move the coordinate. Only our own app,
        // root, and the adb shell UID are accepted.
        if (!isTrustedSender()) {
            Log.w(TAG, "Rejected control broadcast from untrusted sender action=$action")
            return
        }
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val repository = PreferencesRepository(appContext)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_START -> handleStart(appContext, intent, repository)
                    ACTION_STOP -> {
                        SpoofEngine.stop(appContext)
                        repository.saveIsPlaying(false)
                    }
                    ACTION_SET_LOCATION -> handleSetLocation(appContext, intent, repository)
                    else -> Log.w(TAG, "Unknown action: $action")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error handling $action: ${e.message}", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    /**
     * Only our own app, root, and the adb shell UID may drive external control. The public
     * sender-UID API (`BroadcastReceiver.getSentFromUid`) exists from Android 14; on older
     * releases we cannot reliably learn the sender, so only in-process broadcasts are accepted
     * (fail closed) — use adb on Android 14+ or the in-app controls instead.
     */
    private fun isTrustedSender(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return isTrustedSenderApi34()
        }
        return Binder.getCallingUid() == Process.myUid()
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun isTrustedSenderApi34(): Boolean {
        val senderUid = sentFromUid
        return senderUid == Process.myUid() ||
            senderUid == Process.ROOT_UID ||
            senderUid == Process.SHELL_UID
    }

    private suspend fun handleStart(context: Context, intent: Intent, repository: PreferencesRepository) {
        val coords = if (intent.hasExtra(EXTRA_LATITUDE) && intent.hasExtra(EXTRA_LONGITUDE)) {
            parseCoordinates(intent)
        } else {
            null
        }
        if (coords != null) repository.saveLastClickedLocation(coords.first, coords.second)

        val latitude: Double
        val longitude: Double
        if (coords != null) {
            latitude = coords.first
            longitude = coords.second
        } else {
            val saved = repository.getLastClickedLocation()
            if (saved == null) {
                Log.w(TAG, "START ignored: no target point")
                return
            }
            latitude = saved.latitude
            longitude = saved.longitude
        }
        val result = SpoofEngine.start(
            context, repository.getRuntimeMode(), latitude, longitude, repository
        )
        if (result.error != null) {
            Log.w(TAG, "START failed: ${result.error}")
            return
        }
        if (result.cancelled) return
        repository.saveIsPlaying(true)
    }

    private suspend fun handleSetLocation(context: Context, intent: Intent, repository: PreferencesRepository) {
        val coords = parseCoordinates(intent) ?: return
        repository.saveLastClickedLocation(coords.first, coords.second)

        if (intent.hasExtra(EXTRA_ACCURACY)) {
            val accuracy = intent.getFloatExtra(EXTRA_ACCURACY, Float.NaN)
            if (accuracy.isFinite() && accuracy >= 0f && accuracy <= ACCURACY_MAX_METERS) {
                repository.saveAccuracyEnabled(accuracy.toDouble())
            } else {
                Log.w(TAG, "Ignoring out-of-range accuracy: $accuracy")
            }
        }

        // Keep an already-running test-provider engine in sync with external coordinate writes.
        SpoofEngine.update(context, repository.getRuntimeMode(), coords.first, coords.second, repository)

        if (intent.getBooleanExtra(EXTRA_START, false)) {
            val result = SpoofEngine.start(
                context, repository.getRuntimeMode(), coords.first, coords.second, repository
            )
            if (result.error == null && !result.cancelled) repository.saveIsPlaying(true)
            else if (result.error != null) Log.w(TAG, "SET_LOCATION start failed: ${result.error}")
        }
    }

    private fun parseCoordinates(intent: Intent): Pair<Double, Double>? {
        val lat = intent.getDoubleExtra(EXTRA_LATITUDE, Double.NaN)
        val lon = intent.getDoubleExtra(EXTRA_LONGITUDE, Double.NaN)
        if (!lat.isFinite() || !lon.isFinite()) {
            Log.w(TAG, "Rejecting non-finite latitude/longitude")
            return null
        }
        if (lat < LAT_MIN || lat > LAT_MAX || lon < LON_MIN || lon > LON_MAX) {
            Log.w(TAG, "Rejecting out-of-range coordinates lat=$lat lon=$lon")
            return null
        }
        return lat to lon
    }
}
