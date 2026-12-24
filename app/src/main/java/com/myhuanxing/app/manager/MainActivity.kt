package com.myhuanxing.app.manager

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.rememberNavController
import com.myhuanxing.app.manager.localization.LocaleController
import com.myhuanxing.app.manager.mock.MockProviderEngine
import com.myhuanxing.app.manager.mock.MockProviderService
import com.myhuanxing.app.manager.ui.navigation.AppNavGraph
import com.myhuanxing.app.manager.ui.theme.MyHuanXingTheme
import com.myhuanxing.app.manager.ui.theme.isDark
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleController.attachBaseContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Configuration.getInstance().load(this, getPreferences(MODE_PRIVATE))

        enableEdgeToEdge()

        setContent {
            val appViewModel: AppViewModel = viewModel()
            val themeOption by appViewModel.themeOption.collectAsStateWithLifecycle()

            MyHuanXingTheme(darkTheme = themeOption.isDark()) {
                val navController = rememberNavController()
                AppNavGraph(navController = navController)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // App restoration starts the test-provider engine from Application.onCreate, where
        // Android 12+ may reject a foreground-service start (ForegroundServiceStartNotAllowed).
        // Retry once the UI is actually resumed so Developer mode keeps its 1 Hz push alive
        // after the user switches to the target app.
        lifecycleScope.launch {
            delay(500)
            if (MockProviderEngine.isRunning()) {
                MockProviderService.start(this@MainActivity)
            }
        }
    }
}
