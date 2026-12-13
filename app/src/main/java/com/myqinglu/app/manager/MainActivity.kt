package com.myqinglu.app.manager

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.rememberNavController
import com.myqinglu.app.manager.localization.LocaleController
import com.myqinglu.app.manager.ui.navigation.AppNavGraph
import com.myqinglu.app.manager.ui.theme.MyQingLuTheme
import com.myqinglu.app.manager.ui.theme.isDark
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

            MyQingLuTheme(darkTheme = themeOption.isDark()) {
                val navController = rememberNavController()
                AppNavGraph(navController = navController)
            }
        }
    }
}
