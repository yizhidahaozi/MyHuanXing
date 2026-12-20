package com.myhuanxing.app.manager.ui.navigation

sealed class Screen(val route: String) {
    object About : Screen("about")
    object Diagnostics : Screen("diagnostics")
    object Favorites : Screen("favorites")
    object Guide : Screen("guide")
    object Map : Screen("map")
    object Modes : Screen("modes")
    object Permissions : Screen("permissions")
    object PermissionsCenter : Screen("permissions_center")
    object ScopeConfig : Screen("scope_config")
    object Scenes : Screen("scenes")
    object Settings : Screen("settings")
    object TargetApps : Screen("target_apps")
}
