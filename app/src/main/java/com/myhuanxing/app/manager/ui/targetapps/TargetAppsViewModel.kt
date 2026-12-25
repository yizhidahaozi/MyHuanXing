package com.myhuanxing.app.manager.ui.targetapps

import android.app.Application
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Process
import android.os.UserManager
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.myhuanxing.app.data.MANAGER_APP_PACKAGE_NAME
import com.myhuanxing.app.data.repository.PreferencesRepository
import com.myhuanxing.app.manager.App
import com.myhuanxing.app.manager.mock.RootModeHelper
import com.myhuanxing.app.manager.mock.SpoofEngine
import io.github.libxposed.service.XposedService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Snapshot of a single installable app as it should be rendered in the target-app list.
 *
 * Every field is immutable; the list is rebuilt by [TargetAppsViewModel.recompute] whenever
 * selection or filter state changes.
 *
 * @property label Human-readable app name returned by [android.content.pm.ApplicationInfo.loadLabel].
 * @property packageName Unique app identifier (e.g. `com.example.app`).
 * @property isSystemApp `true` when the APK carries [android.content.pm.ApplicationInfo.FLAG_SYSTEM].
 * @property isWorkProfile `true` when the app lives in a managed (work) profile.
 * @property userId Android user id of the profile the app lives in (0 for the primary user).
 * @property isSelected `true` when the package is in the active LSPosed scope.
 * @property isPending `true` while a [XposedService.requestScope] callback is awaited.
 * @property isRelaunching `true` while a root force-stop + cold-start is in progress.
 */
@Immutable
data class TargetAppItem(
    val label: String,
    val packageName: String,
    val isSystemApp: Boolean = false,
    val isWorkProfile: Boolean = false,
    val userId: Int = 0,
    val isSelected: Boolean = false,
    val isPending: Boolean = false,
    val isRelaunching: Boolean = false,
    val isRecommended: Boolean = false,
)

/**
 * Complete UI state for the target-apps screen, produced by [TargetAppsViewModel] and consumed
 * by [TargetAppsContent].
 *
 * [apps] is the canonical, ordered list of all installed launcher apps. [filteredApps] is a
 * derived view computed by [TargetAppsViewModel.recompute] and is the only list the UI renders.
 * The three `*Packages` sets are the single source of truth for selection and in-progress states;
 * the corresponding flags on each [TargetAppItem] in [filteredApps] are derived from them.
 *
 * @property apps All installed launcher apps in the current display order. Selected apps are
 *   sorted first after an initial load or a manual refresh.
 * @property selectedPackages Package names currently in the LSPosed scope.
 * @property pendingPackages Package names for which a [XposedService.requestScope] is in flight.
 * @property relaunchingPackages Package names undergoing a root force-stop + cold-start.
 * @property filteredApps Derived list shown in the UI; reflects [searchQuery], [showUserApps], and
 *   [showSystemApps], with per-item flags mapped from the three package sets.
 * @property searchQuery Current text entered in the inline search field.
 * @property showUserApps Whether user-installed apps are included in [filteredApps].
 * @property showSystemApps Whether system apps are included in [filteredApps].
 * @property showWorkApps Whether work profile apps are included in [filteredApps].
 * @property isLoading `true` during the initial app-list fetch; shows a full-screen spinner.
 * @property isRefreshing `true` during a user-triggered pull-to-refresh; drives the
 *   pull-to-refresh indicator in the UI.
 * @property isModuleActive `true` when the MyHuanXing Xposed service is connected.
 */
@Immutable
data class TargetAppsUiState(
    val apps: List<TargetAppItem> = emptyList(),
    val selectedPackages: Set<String> = emptySet(),
    val pendingPackages: Set<String> = emptySet(),
    val relaunchingPackages: Set<String> = emptySet(),
    val filteredApps: List<TargetAppItem> = emptyList(),
    val searchQuery: String = "",
    val showUserApps: Boolean = true,
    val showSystemApps: Boolean = true,
    val showWorkApps: Boolean = false,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isModuleActive: Boolean = true,
    /** False in Developer mode, where injection uses the system test-provider, not LSPosed hooks. */
    val isHookMode: Boolean = true,
    /**
     * Recommended packages that are installed but not yet in the LSPosed scope. Drives the
     * "add recommended" one-tap button; empty means everything recommended is already scoped
     * (or the recommended apps are not installed).
     */
    val missingRecommended: List<String> = emptyList(),
)

/** One-shot messages surfaced to the UI as snackbars. */
sealed interface TargetAppsEvent {
    /** Emitted when the user tries to toggle an app but the Xposed service is not connected. */
    data object ModuleNotActive : TargetAppsEvent

    /**
     * Emitted when a [XposedService.requestScope] or [XposedService.removeScope] call fails.
     * @property message Error detail from the service exception.
     */
    data class ScopeRequestFailed(val message: String) : TargetAppsEvent

    /**
     * Emitted after a successful root force-stop + cold-start of a target app.
     * @property appLabel Human-readable name of the relaunched app.
     */
    data class Relaunched(val appLabel: String) : TargetAppsEvent

    /**
     * Emitted when the root force-stop or cold-start fails.
     * @property appLabel Human-readable name of the app that could not be relaunched.
     */
    data class RelaunchFailed(val appLabel: String) : TargetAppsEvent

    /** Emitted when a relaunch is attempted but root access is not available. */
    data object RootRequired : TargetAppsEvent

    /** Emitted after a Developer-mode app is brought to the foreground without root. */
    data class Opened(val appLabel: String) : TargetAppsEvent

    /** Emitted when the app has no launchable activity in Developer mode. */
    data class OpenFailed(val appLabel: String) : TargetAppsEvent

    /**
     * Emitted after an app is first added to the scope and force-stopped once via root,
     * so the newly granted scope takes effect on its next launch without a manual restart.
     */
    data class AutoForceStopped(val appLabel: String) : TargetAppsEvent

    /**
     * Emitted when the one-shot force-stop after adding a target could not run.
     * Spoofing still works after the next natural app restart; this is informational.
     */
    data class AutoForceStopSkipped(val appLabel: String, val reason: String) : TargetAppsEvent

    /**
     * Emitted when the user taps a row while in Developer mode. It injects through
     * the system test-provider and have no LSPosed scope, so no scope request is sent.
     */
    data object ScopeNotNeededInTestMode : TargetAppsEvent

    /**
     * Emitted after a batch requestScope for all missing recommended apps is approved.
     * @property count How many packages were added to the scope.
     */
    data class RecommendedScopeAdded(val count: Int) : TargetAppsEvent

    /** Emitted when the user taps "add recommended" but nothing is missing from the scope. */
    data object NoRecommendedAppsMissing : TargetAppsEvent
}

/**
 * Framework packages that only matter in hook mode: hooking system_server / phone covers apps
 * that use fused / cell / Wi-Fi location. In Developer mode no scope is used at all, so
 * showing these as "recommended" is meaningless noise — they are excluded there.
 */
private val RECOMMENDED_SYSTEM_PACKAGES = listOf(
    "system",
    "com.android.phone",
    "android",
)

/**
 * Mainstream apps that benefit from location spoofing, shown with a "recommended" badge.
 * Only apps that actively read GPS for "where am I" features belong here (social near-me,
 * same-city feeds, local life, delivery). Banking / shopping / utility apps do not use GPS
 * for anything a spoofed location would change, so they are deliberately left out.
 */
private val RECOMMENDED_APP_PACKAGES = listOf(
    "com.autonavi.minimap",            // 高德地图
    "com.baidu.BaiduMap",              // 百度地图
    "com.tencent.map",                 // 腾讯地图
    "com.tencent.mm",                  // 微信
    "com.tencent.mobileqq",            // QQ（附近的人 / 发定位）
    "com.sina.weibo",                  // 微博（发定位）
    "com.xingin.xhs",                  // 小红书（同城）
    "com.sankuai.meituan",             // 美团（外卖 / 同城）
    "com.taobao.idlefish",             // 闲鱼（同城交易）
    "com.ss.android.ugc.aweme",        // 抖音（同城）
    "com.alibaba.android.rimet",       // 钉钉
    "com.mi.health",                   // 小米运动健康
)

/** Recommended packages for the active mode. Test-provider modes drop the framework entries. */
private fun recommendedPackages(isHookMode: Boolean): List<String> =
    if (isHookMode) RECOMMENDED_SYSTEM_PACKAGES + RECOMMENDED_APP_PACKAGES
    else RECOMMENDED_APP_PACKAGES

/** Fallback for LSPosed scope requests whose callback never arrives. */
private const val SCOPE_REQUEST_TIMEOUT_MS = 20_000L

/** Rank of a recommended package; lower means shown earlier. Non-recommended = large value. */
private fun recommendedRank(packageName: String, isHookMode: Boolean): Int {
    val list = recommendedPackages(isHookMode)
    return list.indexOf(packageName).let { if (it < 0) list.size else it }
}

/**
 * Returns a copy of this list sorted so that recommended packages come first, then selected
 * packages, both grouped alphabetically. The [isRecommended] flag is stamped for the UI badge.
 */
private fun List<TargetAppItem>.sortedBySelection(
    selected: Set<String>,
    isHookMode: Boolean
): List<TargetAppItem> {
    val recommended = recommendedPackages(isHookMode)
    return map { it.copy(isRecommended = recommended.contains(it.packageName)) }
        .sortedWith(
            compareBy<TargetAppItem> { recommendedRank(it.packageName, isHookMode) }
                .thenByDescending { selected.contains(it.packageName) }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label }
        )
}

/**
 * Derives [TargetAppsUiState.filteredApps] from the current [TargetAppsUiState.apps],
 * the three package sets, [TargetAppsUiState.searchQuery], [TargetAppsUiState.showUserApps],
 * [TargetAppsUiState.showSystemApps], and [TargetAppsUiState.showWorkApps]. Call at the end of
 * every state update that changes any of those fields.
 *
 * Work-profile apps are governed solely by [TargetAppsUiState.showWorkApps]; personal apps by
 * the system/user flags.
 */
internal fun TargetAppsUiState.recompute(): TargetAppsUiState {
    val query = searchQuery.trim()
    val recommended = recommendedPackages(isHookMode)
    val typeFiltered = apps.filter {
        when {
            it.isWorkProfile -> showWorkApps
            it.isSystemApp   -> showSystemApps
            else             -> showUserApps
        }
    }
    val source = if (query.isEmpty()) typeFiltered else typeFiltered.filter {
        it.label.contains(query, ignoreCase = true) ||
            it.packageName.contains(query, ignoreCase = true)
    }
    return copy(
        filteredApps = source.map { app ->
            app.copy(
                isSelected = selectedPackages.contains(app.packageName),
                isPending = pendingPackages.contains(app.packageName),
                isRelaunching = relaunchingPackages.contains(app.packageName),
                isRecommended = recommended.contains(app.packageName)
            )
        },
        // Recommended-but-unscoped packages that are actually installed on this device.
        // Selected + pending entries are excluded so the button only offers what is actionable.
        missingRecommended = apps
            .map { it.packageName }
            .filter { recommended.contains(it) && !selectedPackages.contains(it) && !pendingPackages.contains(it) },
    )
}

/**
 * The LSPosed scope is the source of truth for which apps the module is injected into.
 * Tagging an app issues a [XposedService.requestScope] (asynchronous, may need approval);
 * the checkbox only turns on once the request is approved. Untagging calls
 * [XposedService.removeScope] immediately. The scope is mirrored into the [target_apps]
 * remote pref so the selection is also available to features that hook system framework
 * processes (where a target may be selected without itself being in scope).
 */
class TargetAppsViewModel(application: Application) : AndroidViewModel(application) {
    private val preferencesRepository = PreferencesRepository(application)
    private val packageManager = application.packageManager

    private val _uiState = MutableStateFlow(TargetAppsUiState())
    val uiState: StateFlow<TargetAppsUiState> = _uiState.asStateFlow()

    private val _events = Channel<TargetAppsEvent>(Channel.BUFFERED)
    val events: Flow<TargetAppsEvent> = _events.receiveAsFlow()

    init {
        loadInstalledApps()
        observeService()
        observeRuntimeMode()
    }

    /**
     * Keeps [TargetAppsUiState.isHookMode] in sync with the selected runtime mode so the UI can
     * hide LSPosed-scope controls while Developer mode is active. It injects through
     * [SpoofEngine]'s test-provider and never need a scope, yet `requestScope` would still pop the
     * LSPosed authorization dialog — which looked like a bug to the user.
     */
    private fun observeRuntimeMode() {
        viewModelScope.launch {
            preferencesRepository.getRuntimeModeFlow().collect { mode ->
                val hookMode = !SpoofEngine.usesTestProvider(mode)
                _uiState.update { state ->
                    val next = state.copy(isHookMode = hookMode)
                    // Re-rank so the recommended set (and its badge) matches the new mode:
                    // Developer mode drops the framework entries, hook mode keeps them.
                    next.copy(
                        apps = if (next.apps.isNotEmpty())
                            next.apps.sortedBySelection(next.selectedPackages, hookMode)
                        else next.apps
                    ).recompute()
                }
            }
        }
    }

    /** Updates [TargetAppsUiState.searchQuery] and recomputes [TargetAppsUiState.filteredApps]. */
    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query).recompute() }
    }

    /** Sets whether user-installed apps appear in [TargetAppsUiState.filteredApps]. */
    fun setShowUserApps(show: Boolean) {
        _uiState.update { it.copy(showUserApps = show).recompute() }
    }

    /** Sets whether system apps appear in [TargetAppsUiState.filteredApps]. */
    fun setShowSystemApps(show: Boolean) {
        _uiState.update { it.copy(showSystemApps = show).recompute() }
    }

    /** Sets whether work profile apps appear in [TargetAppsUiState.filteredApps]. */
    fun setShowWorkApps(show: Boolean) {
        _uiState.update { it.copy(showWorkApps = show).recompute() }
    }

    /**
     * Adds or removes [packageName] from the LSPosed scope, depending on its current selection
     * state. No-ops if a scope request for [packageName] is already pending. Emits
     * [TargetAppsEvent.ModuleNotActive] if the Xposed service is not connected.
     */
    fun toggleApp(packageName: String) {
        if (_uiState.value.pendingPackages.contains(packageName)) return

        // Developer mode injects via the system test-provider and has no LSPosed scope.
        // Never call requestScope here — it would trigger an authorization dialog for a scope
        // that is not even used. Tell the user why instead.
        if (!_uiState.value.isHookMode) {
            _events.trySend(TargetAppsEvent.ScopeNotNeededInTestMode)
            return
        }

        val service = App.service
        if (service == null) {
            _events.trySend(TargetAppsEvent.ModuleNotActive)
            return
        }

        if (_uiState.value.selectedPackages.contains(packageName)) {
            removeFromScope(service, packageName)
        } else {
            addToScope(service, packageName)
        }
    }

    /**
     * One-tap scope request for every installed recommended app that is not scoped yet.
     *
     * Emits [TargetAppsEvent.NoRecommendedAppsMissing] when there is nothing to add,
     * [TargetAppsEvent.ModuleNotActive] when the Xposed service is disconnected, and
     * [TargetAppsEvent.RecommendedScopeAdded] once LSPosed approves the batch. Unlike a manual
     * single-app add, no per-app auto force-stop runs here — the user relaunches targets from
     * the row buttons once the batch is approved.
     */
    fun addRecommendedApps() {
        if (!_uiState.value.isHookMode) return
        val missing = _uiState.value.missingRecommended
        if (missing.isEmpty()) {
            _events.trySend(TargetAppsEvent.NoRecommendedAppsMissing)
            return
        }
        val service = App.service
        if (service == null) {
            _events.trySend(TargetAppsEvent.ModuleNotActive)
            return
        }

        missing.forEach { setPending(it, true) }

        val callback = object : XposedService.OnScopeEventListener {
            override fun onScopeRequestApproved(approved: List<String>) {
                viewModelScope.launch {
                    missing.forEach { setPending(it, false) }
                    refreshScope()
                    _events.trySend(TargetAppsEvent.RecommendedScopeAdded(approved.size))
                }
            }

            override fun onScopeRequestFailed(message: String) {
                viewModelScope.launch {
                    missing.forEach { setPending(it, false) }
                    _events.trySend(TargetAppsEvent.ScopeRequestFailed(message))
                }
            }
        }

        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { service.requestScope(missing, callback) }
            } catch (e: XposedService.ServiceException) {
                missing.forEach { setPending(it, false) }
                _events.trySend(TargetAppsEvent.ScopeRequestFailed(e.message ?: e.toString()))
            }
        }

        // Same guarantee as the single-app flow: never leave rows spinning if the
        // framework drops the request; re-read the authoritative scope after the timeout.
        viewModelScope.launch {
            delay(SCOPE_REQUEST_TIMEOUT_MS)
            val stillPending = missing.filter { _uiState.value.pendingPackages.contains(it) }
            if (stillPending.isNotEmpty()) {
                stillPending.forEach { setPending(it, false) }
                refreshScope()
            }
        }
    }

    /**
     * Opens [packageName] without root for Developer mode. It starts the app's launcher
     * activity (cold start when not running, foreground when already running) and never asks
     * for `su`; a running app that cached its first location still has to be force-stopped
     * from system settings for a full re-read.
     */
    fun openApp(packageName: String) {
        val label = _uiState.value.apps.firstOrNull { it.packageName == packageName }?.label ?: packageName
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (launchIntent == null) {
            _events.trySend(TargetAppsEvent.OpenFailed(label))
            return
        }
        runCatching { getApplication<Application>().startActivity(launchIntent) }
            .onSuccess { _events.trySend(TargetAppsEvent.Opened(label)) }
            .onFailure { _events.trySend(TargetAppsEvent.OpenFailed(label)) }
    }

    /**
     * Force-stops the target app via root so the module reloads on next launch, then cold-starts
     * it again. Requires the user to grant root (su); failures (e.g. denied prompt) are reported.
     * Developer mode must stay root-free, so it routes to the non-root [openApp] instead.
     */
    fun relaunchApp(packageName: String) {
        if (!_uiState.value.isHookMode) {
            openApp(packageName)
            return
        }
        if (_uiState.value.relaunchingPackages.contains(packageName)) return
        val label = _uiState.value.apps.firstOrNull { it.packageName == packageName }?.label ?: packageName

        setRelaunching(packageName, true)
        viewModelScope.launch {
            // Probing su both verifies root and triggers the manager's grant prompt if it was
            // never requested before. A denied prompt / missing su binary returns false.
            if (!RootModeHelper.hasRoot()) {
                setRelaunching(packageName, false)
                _events.trySend(TargetAppsEvent.RootRequired)
                return@launch
            }

            if (RootModeHelper.forceStop(packageName) != null) {
                setRelaunching(packageName, false)
                _events.trySend(TargetAppsEvent.RelaunchFailed(label))
                return@launch
            }

            val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            setRelaunching(packageName, false)
            if (launchIntent != null) {
                getApplication<Application>().startActivity(launchIntent)
                _events.trySend(TargetAppsEvent.Relaunched(label))
            } else {
                _events.trySend(TargetAppsEvent.RelaunchFailed(label))
            }
        }
    }

    /**
     * Issues a [XposedService.requestScope] for [packageName] and marks it as pending.
     *
     * On approval, the pending flag is cleared and [refreshScope] re-syncs the selection.
     * On failure, the pending flag is cleared and a [TargetAppsEvent.ScopeRequestFailed] is emitted.
     */
    private fun addToScope(service: XposedService, packageName: String) {
        setPending(packageName, true)

        val callback = object : XposedService.OnScopeEventListener {
            override fun onScopeRequestApproved(approved: List<String>) {
                viewModelScope.launch {
                    setPending(packageName, false)
                    refreshScope()
                    forceStopOnFirstAdd(packageName)
                }
            }

            override fun onScopeRequestFailed(message: String) {
                viewModelScope.launch {
                    setPending(packageName, false)
                    _events.trySend(TargetAppsEvent.ScopeRequestFailed(message))
                }
            }
        }

        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { service.requestScope(listOf(packageName), callback) }
            } catch (e: XposedService.ServiceException) {
                setPending(packageName, false)
                _events.trySend(TargetAppsEvent.ScopeRequestFailed(e.message ?: e.toString()))
            }
        }

        // LSPosed may drop the request (notification dismissed, manager killed). A callback is
        // not guaranteed in that case, so never leave the row spinning forever: after the
        // timeout, re-read the authoritative scope and show what actually happened.
        viewModelScope.launch {
            delay(SCOPE_REQUEST_TIMEOUT_MS)
            if (_uiState.value.pendingPackages.contains(packageName)) {
                setPending(packageName, false)
                refreshScope()
            }
        }
    }

    /**
     * Passive update: force-stop the target once right after it is added to the scope so the
     * next launch picks up the module without the user having to restart it manually.
     *
     * This is best-effort. Without root the app will still be spoofed after its next natural
     * restart; the UI is told why the one-shot stop was skipped.
     */
    private suspend fun forceStopOnFirstAdd(packageName: String) {
        val label = _uiState.value.apps.firstOrNull { it.packageName == packageName }?.label ?: packageName
        if (!RootModeHelper.hasRoot()) {
            _events.trySend(TargetAppsEvent.AutoForceStopSkipped(label, "root"))
            return
        }
        val error = RootModeHelper.forceStop(packageName)
        if (error == null) {
            _events.trySend(TargetAppsEvent.AutoForceStopped(label))
        } else {
            _events.trySend(TargetAppsEvent.AutoForceStopSkipped(label, error))
        }
    }

    /**
     * Calls [XposedService.removeScope] for [packageName] and re-syncs the scope on success.
     * Emits [TargetAppsEvent.ScopeRequestFailed] if the service call throws.
     */
    private fun removeFromScope(service: XposedService, packageName: String) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { service.removeScope(listOf(packageName)) }
            } catch (e: XposedService.ServiceException) {
                _events.trySend(TargetAppsEvent.ScopeRequestFailed(e.message ?: e.toString()))
            }
            refreshScope()
        }
    }

    /**
     * Collects [App.serviceState] for the lifetime of the ViewModel and reacts to connect /
     * disconnect events.
     *
     * On disconnect: clears all selection, pending, and relaunching state and marks the module as
     * inactive. On (re)connect: marks the module active and re-reads the LSPosed scope, sorting
     * the app list so selected apps appear first.
     */
    private fun observeService() {
        viewModelScope.launch {
            App.serviceState.collectLatest { service ->
                if (service == null) {
                    _uiState.update { state ->
                        state.copy(
                            isModuleActive = false,
                            selectedPackages = emptySet(),
                            pendingPackages = emptySet(),
                            relaunchingPackages = emptySet()
                        ).recompute()
                    }
                } else {
                    _uiState.update { it.copy(isModuleActive = true) }
                    refreshScope(sortApps = true)
                }
            }
        }
    }

    /**
     * Re-reads the live LSPosed scope and reflects it in the UI and the mirror pref.
     *
     * @param sortApps When `true`, the [TargetAppsUiState.apps] list is re-sorted so selected
     * apps appear first. Pass `true` only on initial load and manual refresh; leave `false`
     * for scope updates triggered by the user toggling an individual app so the list order
     * remains stable during interaction.
     */
    private suspend fun refreshScope(sortApps: Boolean = false) {
        val service = App.service ?: return
        val scope = withContext(Dispatchers.IO) {
            try {
                service.scope.toSet()
            } catch (e: XposedService.ServiceException) {
                _events.trySend(TargetAppsEvent.ScopeRequestFailed(e.message ?: e.toString()))
                _uiState.value.selectedPackages
            }
        }

        _uiState.update { state ->
            val nextApps = if (sortApps && state.apps.isNotEmpty())
                state.apps.sortedBySelection(scope, state.isHookMode)
            else state.apps
            state.copy(selectedPackages = scope, apps = nextApps).recompute()
        }

        preferencesRepository.saveTargetApps(scope)
    }

    /**
     * Adds or removes [packageName] from [TargetAppsUiState.pendingPackages] and recomputes
     * [TargetAppsUiState.filteredApps].
     */
    private fun setPending(packageName: String, pending: Boolean) {
        _uiState.update { state ->
            val nextPending = state.pendingPackages.toMutableSet().apply {
                if (pending) add(packageName) else remove(packageName)
            }
            state.copy(pendingPackages = nextPending).recompute()
        }
    }

    /**
     * Adds or removes [packageName] from [TargetAppsUiState.relaunchingPackages] and recomputes
     * [TargetAppsUiState.filteredApps].
     */
    private fun setRelaunching(packageName: String, relaunching: Boolean) {
        _uiState.update { state ->
            val nextRelaunching = state.relaunchingPackages.toMutableSet().apply {
                if (relaunching) add(packageName) else remove(packageName)
            }
            state.copy(relaunchingPackages = nextRelaunching).recompute()
        }
    }

    /**
     * Returns every installed launcher app: personal-profile apps plus apps from any managed
     * (work) profiles, as an alphabetically sorted (case-insensitive) list of [TargetAppItem]s.
     * Excludes this manager app. Runs on [Dispatchers.IO].
     */
    private suspend fun fetchInstalledApps(): List<TargetAppItem> = withContext(Dispatchers.IO) {
        val personalApps = fetchPersonalApps()
        val workApps = fetchWorkProfileApps()
        (personalApps + workApps)
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    /** Queries the [PackageManager] for personal-profile apps that declare a launcher [Intent]. */
    private fun fetchPersonalApps(): List<TargetAppItem> {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
            .asSequence()
            .map { it.activityInfo.applicationInfo }
            .filter { it.packageName != MANAGER_APP_PACKAGE_NAME }
            .distinctBy { it.packageName }
            .map {
                TargetAppItem(
                    label = it.loadLabel(packageManager).toString(),
                    packageName = it.packageName,
                    isSystemApp = (it.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                    isWorkProfile = false,
                    userId = Process.myUserHandle().hashCode()
                )
            }
            .toList()
    }

    /**
     * Queries [LauncherApps] for launcher apps in every non-primary user profile (e.g. work
     * profile). Labels are suffixed with " (Work)". Profiles that cannot be queried are skipped.
     */
    private fun fetchWorkProfileApps(): List<TargetAppItem> {
        val app = getApplication<Application>()
        val userManager = app.getSystemService(UserManager::class.java) ?: return emptyList()
        val launcherApps = app.getSystemService(LauncherApps::class.java) ?: return emptyList()
        val primaryHandle = Process.myUserHandle()

        return userManager.userProfiles
            .filter { it != primaryHandle }
            .flatMap { workHandle ->
                runCatching {
                    launcherApps.getActivityList(null, workHandle)
                        .filter { it.applicationInfo.packageName != MANAGER_APP_PACKAGE_NAME }
                        .distinctBy { it.applicationInfo.packageName }
                        .map {
                            TargetAppItem(
                                label = "${it.label} (Work)",
                                packageName = it.applicationInfo.packageName,
                                isSystemApp = false,
                                isWorkProfile = true,
                                // UserHandle.getIdentifier() is hidden; hashCode() returns the same user id.
                                userId = workHandle.hashCode()
                            )
                        }
                }.getOrDefault(emptyList())
            }
    }

    /**
     * Fetches the installed app list via [fetchInstalledApps] and stores it in
     * [TargetAppsUiState.apps]. Sorts by whatever [TargetAppsUiState.selectedPackages] are already
     * known so selected apps appear first; if the scope has not yet been read the order is purely
     * alphabetical and [observeService] will re-sort once the scope arrives.
     */
    private fun loadInstalledApps() {
        viewModelScope.launch {
            val fetched = fetchInstalledApps()
            _uiState.update { state ->
                // Sort by whatever selected packages are already known (may be empty if scope
                // hasn't arrived yet; refreshScope with sortApps=true will re-sort once it does).
                state.copy(
                    apps = fetched.sortedBySelection(state.selectedPackages, state.isHookMode),
                    isLoading = false
                ).recompute()
            }
        }
    }

    /** Re-fetches the installed app list and re-reads the LSPosed scope. */
    fun refresh() {
        if (_uiState.value.isRefreshing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            try {
                _uiState.update { state -> state.copy(apps = fetchInstalledApps()).recompute() }
                refreshScope(sortApps = true)
            } finally {
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }
}
