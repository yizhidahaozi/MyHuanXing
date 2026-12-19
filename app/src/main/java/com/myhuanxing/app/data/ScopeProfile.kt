package com.myhuanxing.app.data

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * Per-app overrides for a package in the LSPosed scope.
 *
 * `null` means "follow the global setting" for every field, so a profile only ever
 * stores what the user explicitly changed for that app. Hooks read this through the
 * remote preference group, keyed by the package name of the process they run in.
 */
data class ScopeProfile(
    val coordinateSystem: String? = null,
    val useRandomize: Boolean? = null,
    val randomizeRadius: Double? = null,
    val gpsNoise: String? = null,
)

/**
 * Pure-Kotlin codec + resolver for [ScopeProfile] maps, shared by the manager app
 * (PreferencesRepository) and the hook side (PreferencesUtil) and unit-testable on the JVM.
 */
object ScopeProfiles {
    private val gson = Gson()
    private val mapType = object : TypeToken<Map<String, ScopeProfile>>() {}.type

    fun parse(json: String?): Map<String, ScopeProfile> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching {
            gson.fromJson<Map<String, ScopeProfile>>(json, mapType)
                .orEmpty()
                .filterKeys { it.isNotBlank() }
        }.getOrDefault(emptyMap())
    }

    fun encode(profiles: Map<String, ScopeProfile>): String = gson.toJson(profiles)

    /** Per-app coordinate system, falling back to the global tag. */
    fun coordinateSystemFor(
        profiles: Map<String, ScopeProfile>,
        packageName: String?,
        globalTag: String,
    ): String = packageName
        ?.let { profiles[it]?.coordinateSystem?.takeIf(String::isNotBlank) }
        ?: globalTag

    /** Per-app randomize flag, falling back to the global value. */
    fun useRandomizeFor(
        profiles: Map<String, ScopeProfile>,
        packageName: String?,
        globalValue: Boolean,
    ): Boolean = packageName
        ?.let { profiles[it]?.useRandomize }
        ?: globalValue

    /** Per-app randomize radius, falling back to the global value. */
    fun randomizeRadiusFor(
        profiles: Map<String, ScopeProfile>,
        packageName: String?,
        globalValue: Double,
    ): Double = packageName
        ?.let { profiles[it]?.randomizeRadius }
        ?: globalValue

    /** Per-app GPS noise tag, falling back to the global value. */
    fun gpsNoiseFor(
        profiles: Map<String, ScopeProfile>,
        packageName: String?,
        globalTag: String,
    ): String = packageName
        ?.let { profiles[it]?.gpsNoise?.takeIf(String::isNotBlank) }
        ?: globalTag
}
