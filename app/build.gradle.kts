import java.io.File
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
        freeCompilerArgs.add("-XXLanguage:+PropertyParamAnnotationDefaultTargetMode")
    }
}

// Version is derived from the release tag in CI (passed via -PappVersionName=vX.Y.Z.B or the
// APP_VERSION_NAME env var). Local builds fall back to the dev version below.
val fallbackVersionName = "2.5.0.32"

fun resolveVersionName(): String {
    val provided = (project.findProperty("appVersionName") as String?)
        ?: System.getenv("APP_VERSION_NAME")
    return provided?.trim()?.removePrefix("v")?.takeIf { it.isNotEmpty() } ?: fallbackVersionName
}

// Maps a version name to a monotonically increasing integer. Four-part names (e.g. "2.5.0.7")
// use the 4th segment as a build counter so every release in the 2.5.0.1..2.5.0.100 train gets a
// distinct, increasing versionCode. Layout: major*1_000_000 + minor*10_000 + patch*100 + build.
// Three-part legacy names still work (build defaults to 0).
fun resolveVersionCode(versionName: String): Int {
    val core = versionName.substringBefore("-")
    val parts = core.split(".").map { it.toIntOrNull() ?: 0 }
    val major = parts.getOrNull(0) ?: 0
    val minor = parts.getOrNull(1) ?: 0
    val patch = parts.getOrNull(2) ?: 0
    val build = parts.getOrNull(3) ?: 0
    return major * 1_000_000 + minor * 10_000 + patch * 100 + build
}

val appVersionName = resolveVersionName()
val appVersionCode = resolveVersionCode(appVersionName)

// Release signing: a local keystore.properties (gitignored) takes precedence for custom
// distributor keys. Otherwise use the fixed key committed under signing/ so every clone and CI
// build produces the same certificate, keeping in-app upgrades installable over each other.
// Certificate fingerprints are recorded in dist/CERT_FINGERPRINT.txt.
val signingProps: Properties? = listOf("keystore.properties", "signing/signing.properties")
    .map { rootProject.file(it) }
    .filter { it.isFile }
    .mapNotNull { file ->
        Properties().apply { file.inputStream().use { load(it) } }.takeIf { props ->
            props.getProperty("storeFile")?.let { path ->
                val candidate = File(path)
                (if (candidate.isAbsolute) candidate else rootProject.file(path)).isFile
            } == true
        }
    }
    .firstOrNull()
val releaseKeyFile = signingProps?.getProperty("storeFile")?.let { path ->
    val candidate = File(path)
    if (candidate.isAbsolute) candidate else rootProject.file(path)
}

android {
    namespace = "com.myhuanxing.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.myhuanxing.app"
        minSdk = 29
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    signingConfigs {
        create("release") {
            if (releaseKeyFile != null && signingProps != null) {
                storeFile = releaseKeyFile
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
                // v2 covers every supported device (minSdk 29) and is understood by the
                // widest range of installers and verification tools; v3 is intentionally off.
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (releaseKeyFile != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }

    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }


    packaging {
        resources {
            merges += "META-INF/xposed/*"
        }
        // Compressed native libs and dex shrink the download (mostly MapLibre's native code);
        // Android extracts them on install.
        jniLibs {
            useLegacyPackaging = true
        }
        dex {
            useLegacyPackaging = true
        }
    }

    lint {
        // Lifecycle's detector crashes lint with Kotlin 2.2 (IncompatibleClassChangeError), which
        // fails release builds. The app doesn't use MutableLiveData.
        disable += "NullSafeMutableLiveData"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.osmdroid.android)
    implementation(libs.maplibre.android.sdk)
    implementation(libs.maplibre.annotation)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.line.awesome.android)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.gson)
    implementation(libs.hiddenapibypass)
    implementation(libs.coil.compose)
    implementation(libs.reorderable)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)

    compileOnly(libs.libxposed.api)
    implementation(libs.libxposed.service)
}

// Regression guard for the 1.1.3 crash: Gson-reflected model classes MUST keep their
// original names and fields after R8. If a keep rule regresses (e.g. a stale package
// name after a rename), the release build fails loudly instead of shipping a broken APK.
val releaseObfuscationGuard = tasks.register("verifyReleaseObfuscation") {
    group = "verification"
    description = "Fails the release build if a Gson-reflected model class was renamed by R8."
    doLast {
        val mapping = file("build/outputs/mapping/release/mapping.txt")
        check(mapping.isFile) { "Release mapping.txt not found: ${mapping.path}" }
        // Every class here is deserialized reflectively by Gson by field name / generic type.
        val mustKeep = listOf(
            "com.myhuanxing.app.data.model.Route",
            "com.myhuanxing.app.data.model.RoutePoint",
            "com.myhuanxing.app.data.model.RouteDraft",
            "com.myhuanxing.app.data.model.FavoriteLocation",
            "com.myhuanxing.app.data.model.LastClickedLocation",
            "com.myhuanxing.app.data.model.OfflineAreaMetadata",
            "com.myhuanxing.app.data.model.SettingsBackup",
            "com.myhuanxing.app.data.ScopeProfile",
            "com.myhuanxing.app.manager.ui.about.AboutViewModel\$GithubContributor",
        )
        val lines = mapping.readLines()
        val obfuscated = mustKeep.filter { name ->
            lines.none { it.startsWith("$name -> $name:") }
        }
        check(obfuscated.isEmpty()) {
            "Gson models were renamed by R8 and would crash at runtime: $obfuscated"
        }
        println("verifyReleaseObfuscation: all ${mustKeep.size} Gson model classes kept their names.")
    }
}
tasks.matching { it.name == "assembleRelease" }.configureEach { finalizedBy(releaseObfuscationGuard) }