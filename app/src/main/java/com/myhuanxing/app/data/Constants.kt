//Constants.kt
package com.myhuanxing.app.data

// APP
const val MANAGER_APP_PACKAGE_NAME = "com.myhuanxing.app"
const val SHARED_PREFS_FILE = "xposed_shared_prefs"
const val REMOTE_PREFS_GROUP = "settings"

// KEYS
const val KEY_IS_PLAYING = "is_playing"

const val KEY_LAST_CLICKED_LOCATION = "last_clicked_location"

/** Recent map picks, newest first (list of LastClickedLocation, capped at LOCATION_HISTORY_LIMIT). */
const val KEY_LOCATION_HISTORY = "location_history"
const val LOCATION_HISTORY_LIMIT = 30

const val KEY_USE_ACCURACY = "use_accuracy"
const val KEY_ACCURACY  = "accuracy"

const val KEY_USE_ALTITUDE = "use_altitude"
const val KEY_ALTITUDE  = "altitude"

const val KEY_USE_RANDOMIZE  = "use_randomize"
const val KEY_RANDOMIZE_RADIUS = "randomize_radius"

/**
 * Small per-fix coordinate jitter. Unlike [KEY_RANDOMIZE_RADIUS], which picks a random
 * offset from the chosen point, noise simulates ordinary GNSS measurement variation and
 * is applied on every fix. Off by default so location precision is never degraded silently.
 */
const val KEY_GPS_NOISE = "gps_noise"
const val DEFAULT_GPS_NOISE = "OFF"

const val KEY_USE_VERTICAL_ACCURACY = "use_vertical_accuracy"
const val KEY_VERTICAL_ACCURACY = "vertical_accuracy"

const val KEY_USE_MEAN_SEA_LEVEL = "use_mean_sea_level"
const val KEY_MEAN_SEA_LEVEL = "mean_sea_level"

const val KEY_USE_MEAN_SEA_LEVEL_ACCURACY = "use_mean_sea_level_accuracy"
const val KEY_MEAN_SEA_LEVEL_ACCURACY = "mean_sea_level_accuracy"

const val KEY_USE_SPEED = "use_speed"
const val KEY_SPEED = "speed"

const val KEY_USE_SPEED_ACCURACY = "use_speed_accuracy"
const val KEY_SPEED_ACCURACY = "speed_accuracy"

const val KEY_FAVORITES = "favorites"

const val KEY_TARGET_APPS = "target_apps"

const val KEY_HIDE_FAKE_LOCATION_TOAST = "hide_fake_location_toast"
/** One-time local marker for preference migrations that need a bound remote preference group. */
const val KEY_PREF_MIGRATION_VERSION = "pref_migration_version"

/**
 * One-time local marker: the startup permission page was shown and the user entered the app.
 * Subsequent cold starts go straight to the map. The permission center stays reachable from
 * the drawer at any time, so hiding the gate never removes access to the switches.
 */
const val KEY_PERMISSIONS_GATE_DONE = "permissions_gate_done"

const val KEY_ENABLE_BROADCAST_CONTROL = "enable_broadcast_control"
const val KEY_LANGUAGE_TAG = "language_tag"

const val KEY_ENABLE_SYSTEM_HOOKS = "enable_system_hooks"
const val KEY_ENABLE_WIFI_IDENTITY = "enable_wifi_identity"

const val KEY_THEME_OPTION = "theme_option"

const val KEY_WIFI_SSID = "wifi_ssid"
const val KEY_WIFI_BSSID = "wifi_bssid"
const val KEY_WIFI_RSSI = "wifi_rssi"

const val KEY_GNSS_ORBITS = "gnss_orbits"
const val KEY_GNSS_ORBITS_VERSION = "gnss_orbits_version"

// Packages added/removed from module scope when system-level hooks are toggled.
// Modern libxposed uses `system` as the virtual package name for system_server.
val SYSTEM_HOOK_PACKAGES = listOf("system", "com.android.phone")

 // DEFAULT VALUES
const val DEFAULT_USE_ACCURACY = false
const val DEFAULT_ACCURACY = 0.0

const val DEFAULT_USE_ALTITUDE = false
const val DEFAULT_ALTITUDE = 0.0

const val DEFAULT_USE_RANDOMIZE = false
const val DEFAULT_RANDOMIZE_RADIUS = 0.0

/** Selectable GPS noise levels. Radii are in metres and intentionally small. */
enum class GpsNoise(val tag: String, val radiusMeters: Double) {
    OFF("OFF", 0.0),
    LOW("LOW", 0.5),
    NORMAL("NORMAL", 2.0),
    HIGH("HIGH", 6.0);

    companion object {
        fun fromTag(tag: String?): GpsNoise = entries.firstOrNull { it.tag == tag } ?: OFF
    }
}

const val DEFAULT_USE_VERTICAL_ACCURACY = false
const val DEFAULT_VERTICAL_ACCURACY = 0.0f

const val DEFAULT_USE_MEAN_SEA_LEVEL = false
const val DEFAULT_MEAN_SEA_LEVEL = 0.0

const val DEFAULT_USE_MEAN_SEA_LEVEL_ACCURACY = false
const val DEFAULT_MEAN_SEA_LEVEL_ACCURACY = 0.0f

const val DEFAULT_USE_SPEED = false
const val DEFAULT_SPEED = 0.0f

const val DEFAULT_USE_SPEED_ACCURACY = false
const val DEFAULT_SPEED_ACCURACY = 0.0f

/** Activation feedback is opt-in: most users do not want a toast in every target app. */
const val DEFAULT_HIDE_FAKE_LOCATION_TOAST = true

const val DEFAULT_ENABLE_BROADCAST_CONTROL = false
const val DEFAULT_LANGUAGE_TAG = ""

const val DEFAULT_ENABLE_SYSTEM_HOOKS = false
const val DEFAULT_ENABLE_WIFI_IDENTITY = false

const val DEFAULT_THEME_OPTION = ""

const val DEFAULT_WIFI_SSID = "AndroidAP"
const val DEFAULT_WIFI_BSSID = "02:00:00:00:00:00"
const val DEFAULT_WIFI_RSSI = -60
const val MAX_WIFI_SSID_BYTES = 32
const val MIN_WIFI_RSSI = -127
const val MAX_WIFI_RSSI = 0
val MAC_ADDRESS_REGEX = Regex("(?i)^[0-9a-f]{2}(:[0-9a-f]{2}){5}$")

fun normalizeWifiSsid(rawSsid: String?): String {
    val trimmed = rawSsid?.trim().orEmpty()
    val utf8 = trimmed.toByteArray(Charsets.UTF_8)
    val isValidUtf8 = utf8.toString(Charsets.UTF_8) == trimmed
    return if (trimmed.isNotEmpty() && isValidUtf8 && utf8.size <= MAX_WIFI_SSID_BYTES) {
        trimmed
    } else {
        DEFAULT_WIFI_SSID
    }
}

// MATH & PHYS
const val PI = 3.14159265359
const val RADIUS_EARTH = 6378137.0 // Approximately Earth's radius in meters

// MAP SETTINGS
const val KEY_MAP_ZOOM = "map_zoom"
const val DEFAULT_MAP_ZOOM = 18.0
const val WORLD_MAP_ZOOM = 2.0
const val LOCATION_DETECTION_MAX_ATTEMPTS = 80
const val LOCATION_DETECTION_DELAY_MS = 100L

// JOYSTICK
const val KEY_JOYSTICK_STATE = "joystick_state"
const val KEY_JOYSTICK_MODE = "joystick_mode"
const val KEY_JOYSTICK_MAX_SPEED = "joystick_max_speed"
const val KEY_JOYSTICK_PRESET_WALK = "joystick_preset_walk"
const val KEY_JOYSTICK_PRESET_RUN = "joystick_preset_run"
const val KEY_JOYSTICK_PRESET_BIKE = "joystick_preset_bike"
const val KEY_JOYSTICK_PRESET_DRIVE = "joystick_preset_drive"
const val KEY_JOYSTICK_SELECTED_PRESET = "joystick_selected_preset"
const val KEY_JOYSTICK_OVERLAY_X = "joystick_overlay_x"
const val KEY_JOYSTICK_OVERLAY_Y = "joystick_overlay_y"
const val KEY_ROUTES = "routes"
const val KEY_ROUTE_DRAFT = "route_draft"
const val KEY_MAP_MODE = "map_mode"
const val KEY_ROUTE_OVERLAY_X = "route_overlay_x"
const val KEY_ROUTE_OVERLAY_Y = "route_overlay_y"
// Draggable start/stop FAB position, stored as 0..1 fractions of the usable screen area so it
// survives rotation and different display sizes (unlike raw pixel coordinates).
const val KEY_FAB_POSITION_X = "fab_position_x"
const val KEY_FAB_POSITION_Y = "fab_position_y"
// Draggable route panel position, stored as 0..1 fractions like the FAB so the whole card
// stays on screen across rotation / display-size changes.
const val KEY_ROUTE_PANEL_POSITION_X = "route_panel_position_x"
const val KEY_ROUTE_PANEL_POSITION_Y = "route_panel_position_y"
const val ROUTE_POINT_LABEL_MAX_LENGTH = 200

// Optional local-only diagnostic run log. Off by default; never uploaded.
const val KEY_RUN_LOG_ENABLED = "run_log_enabled"

// When enabled, starting spoofing in ROOT / developer modes force-stops and cold-starts every
// app in the local target list so cache-happy apps re-read the injected location immediately.
// Local-only: does not touch the LSPosed scope and never requests authorization.
const val KEY_AUTO_RELAUNCH_TARGETS = "auto_relaunch_targets"
const val DEFAULT_AUTO_RELAUNCH_TARGETS = false
// Local set of packages starred for auto-relaunch (JSON array), independent of LSPosed scope.
const val KEY_AUTO_RELAUNCH_PACKAGES = "auto_relaunch_packages"

// Cached "an update is available" result so the drawer can show a badge without a network call.
// Stored as the available version tag (blank = none / unknown).
const val KEY_UPDATE_AVAILABLE_TAG = "update_available_tag"

// ADDRESS SEARCH
const val KEY_GEOCODING_SERVER_URL = "geocoding_server_url"
const val DEFAULT_GEOCODING_SERVER_URL = "https://photon.komoot.io"
// Optional AMap Web-service key for Chinese address search. Empty means use Photon only.
const val KEY_AMAP_SEARCH_KEY = "amap_search_key"
const val DEFAULT_AMAP_SEARCH_KEY = ""
const val SEARCH_RESULT_LIMIT = 6
const val SEARCH_MIN_QUERY_LENGTH = 3
const val SEARCH_DEBOUNCE_MS = 400L
const val SEARCH_TIMEOUT_MS = 8_000

// ROAD ROUTING
const val KEY_ROUTING_SERVER_URL = "routing_server_url"
const val ROUTING_PROFILE_PLACEHOLDER = "{profile}"
const val DEFAULT_ROUTING_SERVER_URL = "https://routing.openstreetmap.de/routed-{profile}"
const val ROUTING_TIMEOUT_MS = 8_000
const val ROAD_FETCH_DEBOUNCE_MS = 600L
const val ROAD_FETCH_SPACING_MS = 1_000L
const val ROAD_PATH_DRAW_MAX_POINTS = 500
const val ROAD_PATH_DRAW_TOLERANCE_M = 2.0

// MAP RENDERER
const val KEY_MAP_RENDERER = "map_renderer"
const val KEY_MAP_STYLE_URL = "map_style_url"
const val OPENFREEMAP_LIGHT_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
const val OPENFREEMAP_DARK_STYLE_URL = "https://tiles.openfreemap.org/styles/dark"
/**
 * Key-free AMap (高德) raster tile source. Renders Chinese labels and streets for the
 * mainland region without needing a developer key, avoiding the "science internet" and
 * English/Pinyin labelling of the default OpenFreeMap styles. `{z}/{x}/{y}` is substituted
 * at load time. Web/矢量 tiles (webrd0*.is.autonavi.com) also work but the raster endpoint
 * is the most stable without a key.
 */
const val AMAP_RASTER_TILE_URL =
    "https://webrd01.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=7&x={x}&y={y}&z={z}"

// Map source selection: AUTO picks the region-appropriate source (AMap in China, OpenFreeMap
// elsewhere) and is the default; the other two force a specific source.
const val KEY_MAP_SOURCE = "map_source"
const val MAP_SOURCE_AUTO = "AUTO"
const val MAP_SOURCE_OPENFREEMAP = "OPENFREEMAP"
const val MAP_SOURCE_AMAP = "AMAP"
const val DEFAULT_MAP_SOURCE = MAP_SOURCE_AUTO
const val OFFLINE_MAX_ZOOM = 16
const val OFFLINE_MAX_TILES = 30_000L
const val OFFLINE_AREA_NAME_MAX_LENGTH = 60

const val MPS_TO_KMH = 3.6f
const val DEFAULT_JOYSTICK_MAX_SPEED = 50f / MPS_TO_KMH
const val DEFAULT_JOYSTICK_PRESET_WALK = 1.4f
const val DEFAULT_JOYSTICK_PRESET_RUN = 3.0f
const val DEFAULT_JOYSTICK_PRESET_BIKE = 5.5f
const val DEFAULT_JOYSTICK_PRESET_DRIVE = 14.0f

/** Hooks ignore a joystick state older than this, so a killed overlay can't freeze the motion override. */
const val JOYSTICK_STALE_MS = 5_000L
const val JOYSTICK_SPEED_ACCURACY = 0.5f
/** Accepted joystick speed range (m/s), matching the 1..200 km/h Settings sliders. */
const val JOYSTICK_MIN_SPEED_MPS = 1f / MPS_TO_KMH
const val JOYSTICK_MAX_SPEED_MPS = 200f / MPS_TO_KMH
const val ROUTE_MIN_POINTS = 2
const val ROUTE_MAX_DWELL_SECONDS = 3_600
const val ROUTE_MAX_VARIATION_PERCENT = 50

// MyHuanXing additions — free, account-free, entitlement-free runtime options.
/**
 * Coordinate system used for coordinates picked on the map. The map itself renders WGS-84;
 * when a target app expects GCJ-02 / BD-09 (common in Chinese map SDKs), the hook side
 * converts the picked WGS-84 coordinate into the selected system before building a Location.
 */
const val KEY_COORDINATE_SYSTEM = "coordinate_system"
/** AUTO picks the target system: follow the map datum, refined by the target app package. */
const val COORDINATE_SYSTEM_AUTO = "AUTO"
const val DEFAULT_COORDINATE_SYSTEM = COORDINATE_SYSTEM_AUTO

/** Datum of the tiles the user picked the point on (WGS84 for OpenFreeMap, GCJ02 for AMap). */
const val KEY_MAP_DATUM = "map_datum"
const val MAP_DATUM_WGS84 = "WGS84"
const val MAP_DATUM_GCJ02 = "GCJ02"
const val DEFAULT_MAP_DATUM = MAP_DATUM_WGS84

/** Opt-in hook set that hides the "mock location" flag, adapted from auag0/HideMockLocation. */
const val KEY_ENABLE_MOCK_LOCATION_MASK = "enable_mock_location_mask"
const val DEFAULT_ENABLE_MOCK_LOCATION_MASK = false

/**
 * Runtime mode: XPOSED_HOOK (default), SYSTEM_HOOK, or MOCK_PROVIDER.
 * MOCK_PROVIDER needs no Root / LSPosed; it uses Android's public test-provider API.
 */
const val KEY_RUNTIME_MODE = "runtime_mode"
const val DEFAULT_RUNTIME_MODE = "XPOSED_HOOK"
const val MODE_XPOSED_HOOK = "XPOSED_HOOK"
const val MODE_SYSTEM_HOOK = "SYSTEM_HOOK"
const val MODE_MOCK_PROVIDER = "MOCK_PROVIDER"
/**
 * ROOT mode: uses root to grant the mock-location app-op on-device, then runs the public
 * test-provider engine without LSPosed and without a computer/adb. Root-only by design.
 */
const val MODE_ROOT = "ROOT"

// region Scope / LSPosed injection (remote: read by the hook side)
/** JSON map of `packageName -> ScopeProfile`, stored in remote preferences. */
const val KEY_PER_APP_PROFILES = "per_app_profiles"

/**
 * When hooks are installed relative to the target app's `Application.onCreate`:
 * [INJECTION_FAST] at process-ready, [INJECTION_CLASSIC] after onCreate,
 * [INJECTION_TWO_STAGE] at both points (idempotent) for late-loading location SDKs.
 */
const val KEY_INJECTION_MODE = "injection_mode"
const val INJECTION_FAST = "FAST"
const val INJECTION_TWO_STAGE = "TWO_STAGE"
const val INJECTION_CLASSIC = "CLASSIC"
const val DEFAULT_INJECTION_MODE = INJECTION_CLASSIC
// endregion
