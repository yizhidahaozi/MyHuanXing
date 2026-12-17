package com.myhuanxing.app.manager.ui.map.maplibre

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.myhuanxing.app.R
import com.myhuanxing.app.data.DEFAULT_MAP_ZOOM
import com.myhuanxing.app.manager.geo.LatLon
import com.myhuanxing.app.manager.ui.map.MapZoom
import com.myhuanxing.app.manager.ui.map.InitialCameraSource
import com.myhuanxing.app.manager.ui.map.getLastKnownDeviceLocation
import com.myhuanxing.app.manager.ui.map.hasLocationPermission
import com.myhuanxing.app.manager.ui.map.resolveInitialCamera
import com.myhuanxing.app.manager.ui.map.toTileDatum
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.osmdroid.util.GeoPoint

internal fun GeoPoint.toLatLng(): LatLng = LatLng(latitude, longitude)

internal fun MapLibreMap.animateTo(point: GeoPoint) {
    animateCamera(CameraUpdateFactory.newLatLng(point.toLatLng()))
}

/** Pans to [point] and zooms in to street/community level, keeping the current zoom if closer. */
internal fun MapLibreMap.animateToStreetLevel(point: GeoPoint) {
    val streetZoom = MapZoom.toMapLibre(DEFAULT_MAP_ZOOM)
    val zoom = maxOf(cameraPosition.zoom, streetZoom)
    animateCamera(CameraUpdateFactory.newLatLngZoom(point.toLatLng(), zoom))
}

/** The blue dot's latest fix, or `null` before the location component has one. */
@SuppressLint("MissingPermission")
internal fun MapLibreMap.currentFix(): LatLon? {
    val component = locationComponent
    if (!component.isLocationComponentActivated || !component.isLocationComponentEnabled) return null
    return component.lastKnownLocation?.let { LatLon(it.latitude, it.longitude) }
}

/**
 * Shows the device location (blue dot) once the first style has loaded, if location permission is
 * granted. Re-checked on every resume, so a permission granted later still shows it. The
 * component re-adds itself on later style loads.
 */
@SuppressLint("MissingPermission")
@Composable
internal fun ActivateBlueDot(map: MapLibreMap, style: Style?, tileIsAmap: Boolean) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(map, style, lifecycle, tileIsAmap) {
        if (style == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!hasLocationPermission(context)) return@repeatOnLifecycle
            val component = map.locationComponent
            if (!component.isLocationComponentActivated) {
                // For GCJ-02 tiles the default engine's WGS-84 fix would render ~500 m off,
                // so drive the blue dot ourselves with datum-converted fixes.
                component.activateLocationComponent(
                    LocationComponentActivationOptions.builder(context, style)
                        .useDefaultLocationEngine(!tileIsAmap)
                        .build()
                )
                component.setLocationComponentEnabled(true)
                component.setCameraMode(CameraMode.NONE)
                component.setRenderMode(RenderMode.NORMAL)
            }
            if (!tileIsAmap) return@repeatOnLifecycle

            val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return@repeatOnLifecycle
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    val converted = LatLon(location.latitude, location.longitude).toTileDatum(true)
                    val shown = Location(location).apply {
                        latitude = converted.latitude
                        longitude = converted.longitude
                    }
                    component.forceLocationUpdate(shown)
                }
            }
            // Seed with the latest cached fix so the dot appears immediately.
            getLastKnownDeviceLocation(context)?.let { cached ->
                val shown = Location("converted").apply {
                    latitude = cached.latitude
                    longitude = cached.longitude
                    accuracy = 10f
                }
                val converted = cached.toTileDatum(true)
                shown.latitude = converted.latitude
                shown.longitude = converted.longitude
                component.forceLocationUpdate(shown)
            }
            val enabled = locationManager.getProviders(true)
            enabled.forEach { provider ->
                try {
                    locationManager.requestLocationUpdates(provider, 1000L, 5f, listener)
                } catch (_: SecurityException) { /* permission revoked meanwhile */ }
            }
            try {
                awaitCancellation()
            } finally {
                locationManager.removeUpdates(listener)
            }
        }
    }
}

/**
 * Animates the camera for go-to-point (also moving the marker), search camera moves and
 * center-on-me. Collected only while the screen is started, like the osmdroid map.
 */
@Composable
internal fun HandleMapLibreCameraEvents(
    map: MapLibreMap,
    goToPointEvent: Flow<GeoPoint>,
    centerMapEvent: Flow<Unit>,
    cameraMoveEvent: Flow<GeoPoint>,
    onClickedLocationChange: (GeoPoint?) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val userLocationNotAvailable = stringResource(R.string.toast_user_location_not_available)
    val currentOnClickedLocationChange by rememberUpdatedState(onClickedLocationChange)
    LaunchedEffect(map, lifecycleOwner, goToPointEvent, centerMapEvent, cameraMoveEvent) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch {
                goToPointEvent.collect { point ->
                    map.animateToStreetLevel(point)
                    currentOnClickedLocationChange(point)
                }
            }
            launch { cameraMoveEvent.collect { map.animateTo(it) } }
            launch {
                centerMapEvent.collect {
                    val fix = map.currentFix()
                    if (fix != null) {
                        map.animateToStreetLevel(GeoPoint(fix.latitude, fix.longitude))
                    } else {
                        Toast.makeText(context, userLocationNotAvailable, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }
}

/**
 * Positions the camera once per map, with the same rules as the osmdroid map: first load uses
 * [resolveInitialCamera]; re-entry restores the saved zoom around the marker, or the last device
 * location when there is no marker.
 */
@Composable
internal fun PositionInitialMapLibreCamera(
    map: MapLibreMap,
    positioned: Boolean,
    lastClickedLocation: GeoPoint?,
    userLocation: GeoPoint?,
    mapZoom: Double?,
    hasResolvedInitialLocation: Boolean,
    tileIsAmap: Boolean,
    onUserLocationChange: (GeoPoint) -> Unit,
    onMapZoomChange: (Double) -> Unit,
    onLoadingFinished: () -> Unit,
    onInitialLocationResolved: () -> Unit,
    onPositioned: () -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(map, lastClickedLocation) {
        if (positioned) return@LaunchedEffect
        if (hasResolvedInitialLocation) {
            val zoom = MapZoom.toMapLibre((mapZoom ?: DEFAULT_MAP_ZOOM).coerceAtLeast(DEFAULT_MAP_ZOOM))
            val center = lastClickedLocation ?: userLocation
            if (center != null) {
                map.moveCamera(CameraUpdateFactory.newLatLngZoom(center.toLatLng(), zoom))
            } else {
                map.moveCamera(CameraUpdateFactory.zoomTo(zoom))
            }
            onPositioned()
            return@LaunchedEffect
        }
        val camera = resolveInitialCamera(
            marker = lastClickedLocation?.let { LatLon(it.latitude, it.longitude) },
            savedZoom = mapZoom,
            lastKnown = { getLastKnownDeviceLocation(context)?.toTileDatum(tileIsAmap) },
            liveFix = { map.currentFix() },
        )
        val point = GeoPoint(camera.target.latitude, camera.target.longitude)
        if (camera.source.isDeviceLocation) onUserLocationChange(point)
        val update = CameraUpdateFactory.newLatLngZoom(point.toLatLng(), MapZoom.toMapLibre(camera.zoom))
        if (camera.source.animates) map.animateCamera(update) else map.moveCamera(update)
        onMapZoomChange(camera.zoom)
        onLoadingFinished()
        onInitialLocationResolved()
        // A WORLD camera is a zoomed-out fallback because no marker/device fix was available yet.
        // Don't lock it: a saved marker may still be loading, and when it arrives this effect re-runs
        // (keyed on lastClickedLocation) and the re-entry branch centres it at street level.
        if (camera.source != InitialCameraSource.WORLD) onPositioned()
    }
}

/**
 * Reports the map center (for search bias) and the visible area (for offline downloads) whenever
 * the camera settles. Nothing is reported until [enabled] (the initial camera is placed).
 */
@Composable
internal fun ReportMapLibreCamera(
    map: MapLibreMap,
    enabled: Boolean,
    onMapCenterChange: (GeoPoint) -> Unit,
    onVisibleAreaChange: (VisibleArea) -> Unit,
) {
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnMapCenterChange by rememberUpdatedState(onMapCenterChange)
    val currentOnVisibleAreaChange by rememberUpdatedState(onVisibleAreaChange)
    DisposableEffect(map) {
        val listener = MapLibreMap.OnCameraIdleListener {
            if (!currentEnabled) return@OnCameraIdleListener
            val camera = map.cameraPosition
            val target = camera.target ?: return@OnCameraIdleListener
            currentOnMapCenterChange(GeoPoint(target.latitude, target.longitude))
            val bounds = map.projection.visibleRegion.latLngBounds
            currentOnVisibleAreaChange(
                VisibleArea(
                    bounds = AreaBounds(bounds.latitudeNorth, bounds.longitudeEast, bounds.latitudeSouth, bounds.longitudeWest),
                    centerLatitude = target.latitude,
                    centerLongitude = target.longitude,
                    zoom = camera.zoom,
                )
            )
        }
        map.addOnCameraIdleListener(listener)
        onDispose { map.removeOnCameraIdleListener(listener) }
    }
}
