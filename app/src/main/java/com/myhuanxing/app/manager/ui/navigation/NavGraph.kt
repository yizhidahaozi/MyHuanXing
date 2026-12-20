package com.myhuanxing.app.manager.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.myhuanxing.app.BuildConfig
import com.myhuanxing.app.data.CoordinateAuto
import com.myhuanxing.app.data.model.MapMode
import com.myhuanxing.app.data.repository.PreferencesRepository
import com.myhuanxing.app.manager.geo.AmapFirstSearchClient
import com.myhuanxing.app.manager.geo.AmapGeocodingClient
import com.myhuanxing.app.manager.geo.AmapSearchClient
import com.myhuanxing.app.manager.geo.CompositeGeocodingClient
import com.myhuanxing.app.manager.geo.ConfiguredGeocodingClient
import com.myhuanxing.app.manager.geo.photonLanguage
import com.myhuanxing.app.manager.localization.LocaleController
import com.myhuanxing.app.manager.ui.about.AboutScreen
import com.myhuanxing.app.manager.ui.diagnostics.DiagnosticsScreen
import com.myhuanxing.app.manager.ui.favorites.FavoritesScreen
import com.myhuanxing.app.manager.ui.favorites.FavoritesTab
import com.myhuanxing.app.manager.ui.guide.GuideScreen
import com.myhuanxing.app.manager.ui.map.MapScreen
import com.myhuanxing.app.manager.ui.map.MapViewModel
import com.myhuanxing.app.manager.ui.map.route.RouteEditorViewModel
import com.myhuanxing.app.manager.ui.map.search.AddressSearchViewModel
import com.myhuanxing.app.manager.ui.mode.ModeScreen
import com.myhuanxing.app.manager.ui.permissions.PermissionsScreen
import com.myhuanxing.app.manager.ui.scenes.ScenesScreen
import com.myhuanxing.app.manager.ui.scope.ScopeConfigScreen
import com.myhuanxing.app.manager.ui.settings.SettingsScreen
import com.myhuanxing.app.manager.ui.targetapps.TargetAppsScreen
import org.osmdroid.util.GeoPoint

@Composable
fun AppNavGraph(
    navController: NavHostController,
) {
    val context = LocalContext.current
    val repository = remember { PreferencesRepository(context.applicationContext) }
    // The permission gate is a first-run onboarding step, not a permanent wall. Once the user
    // has completed it, every cold start goes straight to the map; the permission center stays
    // reachable from the drawer. Remembered so recompositions don't re-read/re-pick a start route.
    val startDestination = remember {
        // Also skip for upgrades: an existing install already granted location but has no
        // gate-done marker yet. Don't force those users through onboarding a second time.
        val locationGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (repository.isPermissionsGateDone() || locationGranted) {
            Screen.Map.route
        } else {
            Screen.Permissions.route
        }
    }

    val mapViewModel: MapViewModel = viewModel()
    val routeEditorViewModel: RouteEditorViewModel = viewModel()
    val addressSearchViewModel: AddressSearchViewModel = viewModel {
        val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]!!
        val repository = PreferencesRepository(app)
        val locale = { LocaleController.attachBaseContext(app).resources.configuration.locales[0] }
        val photon = ConfiguredGeocodingClient(
            serverUrl = repository::getGeocodingServerUrl,
            language = { photonLanguage(locale()) },
            userAgent = "MyHuanXing/${BuildConfig.VERSION_NAME}",
        )
        val isChinese = { locale().language.startsWith("zh") }
        val tileDatum = { CoordinateAuto.datumOfMapSource(repository.getMapSource(), isChinese()) }
        val userAgent = "MyHuanXing/${BuildConfig.VERSION_NAME}"
        // Reverse lookups prefer AMap's regeo in Chinese locales: OSM/Photon barely covers
        // residential communities. AMap expects GCJ-02, so convert from the current tile datum.
        val amapReverse = AmapGeocodingClient(
            userAgent = userAgent,
            chineseLocale = isChinese,
            tileDatum = tileDatum,
        )
        val reverseClient = CompositeGeocodingClient(primary = amapReverse, fallback = photon)
        // Forward search: with a user-supplied AMap Web-service key, try AMap input-tips first
        // (much better Chinese POI coverage) and fall back to Photon. Without a key, search is
        // Photon-only, exactly as before.
        val amapSearch = AmapSearchClient(
            apiKey = repository::getAmapSearchKey,
            userAgent = userAgent,
            chineseLocale = isChinese,
            tileDatum = tileDatum,
        )
        AddressSearchViewModel(
            AmapFirstSearchClient(amap = amapSearch, fallback = photon, reverseClient = reverseClient)
        )
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
    ) {
        composable(route = Screen.About.route) {
            AboutScreen(navController = navController)
        }
        composable(route = Screen.Diagnostics.route) {
            DiagnosticsScreen(navController = navController)
        }
        composable(route = Screen.Guide.route) {
            GuideScreen(navController = navController)
        }
        composable(route = Screen.Favorites.route) {
            val initialTab = remember {
                if (routeEditorViewModel.consumeOpenRoutesTabRequest()) FavoritesTab.ROUTES else FavoritesTab.LOCATIONS
            }
            FavoritesScreen(
                navController = navController,
                onFavoriteSelected = { favorite ->
                    mapViewModel.updateClickedLocation(GeoPoint(favorite.latitude, favorite.longitude))
                    routeEditorViewModel.setMapMode(MapMode.LOCATION)
                },
                onRouteSelected = routeEditorViewModel::requestLoadRoute,
                initialTab = initialTab,
            )
        }
        composable(route = Screen.Map.route) {
            MapScreen(navController = navController, mapViewModel, routeEditorViewModel, addressSearchViewModel)
        }
        composable(route = Screen.Modes.route) {
            ModeScreen(navController = navController)
        }
        composable(route = Screen.Permissions.route) {
            PermissionsScreen(navController = navController, gate = true)
        }
        composable(route = Screen.PermissionsCenter.route) {
            PermissionsScreen(navController = navController, gate = false)
        }
        composable(route = Screen.ScopeConfig.route) {
            ScopeConfigScreen(navController = navController)
        }
        composable(route = Screen.Scenes.route) {
            ScenesScreen(navController = navController)
        }
        composable(route = Screen.Settings.route) {
            SettingsScreen(navController = navController)
        }
        composable(route = Screen.TargetApps.route) {
            TargetAppsScreen(navController = navController)
        }
    }
}
