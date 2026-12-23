package com.myhuanxing.app.manager.control

import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.myhuanxing.app.R
import com.myhuanxing.app.data.repository.PreferencesRepository
import com.myhuanxing.app.manager.mock.SpoofEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Quick Settings tile that toggles the plain location spoof on/off without opening the app.
 *
 * It mirrors the map's Start/Stop button: it flips the `isPlaying` preference that the Xposed
 * hooks and the mock provider read. Route playback is a separate foreground service and is not
 * affected here (use its notification / overlay controls). State is refreshed on every tile
 * click and whenever the tile becomes visible so it stays in sync with in-app changes.
 */
@RequiresApi(Build.VERSION_CODES.N)
class MockToggleTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        // Locked devices must not expose a state-changing control.
        if (isLocked) {
            unlockAndRun { toggle() }
            return
        }
        toggle()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun toggle() {
        scope.launch {
            val context = applicationContext
            val repo = PreferencesRepository(context)
            val active = repo.getIsPlayingFlow().first()

            if (active) {
                SpoofEngine.stop(context)
                repo.saveIsPlaying(false)
                updateTileState(false)
                return@launch
            }

            val point = repo.getLastClickedLocation()
            if (point == null) {
                updateTileState(false)
                return@launch
            }
            val result = SpoofEngine.start(
                context, repo.getRuntimeMode(), point.latitude, point.longitude, repo
            )
            if (result.error != null || result.cancelled) {
                updateTileState(false)
                return@launch
            }
            repo.saveIsPlaying(true)
            updateTileState(true)
        }
    }

    private fun refreshTile() {
        scope.launch {
            val repo = PreferencesRepository(applicationContext)
            updateTileState(repo.getIsPlayingFlow().first())
        }
    }

    private fun updateTileState(active: Boolean) {
        // TileService APIs should be touched on the main thread; callers run on Dispatchers.IO.
        mainHandler.post {
            qsTile?.let { tile ->
                tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                tile.label = getString(if (active) R.string.tile_label_active else R.string.tile_label)
                tile.contentDescription = getString(if (active) R.string.tile_cd_active else R.string.tile_cd)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.icon = android.graphics.drawable.Icon.createWithResource(this, R.mipmap.ic_launcher_monochrome)
                }
                tile.updateTile()
            }
        }
    }

    /** Opens the app (used by the long-press / settings intent path). */
    private fun openAppIntent(): Intent =
        Intent(this, com.myhuanxing.app.manager.MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
}
