package com.myhuanxing.app.manager.ui.targetapps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TargetAppsViewModelTest {

    private val personalChrome = TargetAppItem(
        label = "Chrome",
        packageName = "com.android.chrome",
        isSystemApp = true,
        isWorkProfile = false,
        userId = 0
    )

    private val workChrome = TargetAppItem(
        label = "Chrome (Work)",
        packageName = "com.android.chrome",
        isSystemApp = false,
        isWorkProfile = true,
        userId = 10
    )

    private val personalApp = TargetAppItem(
        label = "Maps",
        packageName = "com.google.android.maps",
        isSystemApp = false,
        isWorkProfile = false,
        userId = 0
    )

    private val allApps = listOf(personalChrome, workChrome, personalApp)

    @Test
    fun `work apps hidden when showWorkApps is false`() {
        val state = TargetAppsUiState(
            apps = allApps,
            showWorkApps = false,
            showUserApps = true,
            showSystemApps = true
        ).recompute()

        assertTrue(state.filteredApps.none { it.isWorkProfile })
        assertEquals(2, state.filteredApps.size)
    }

    @Test
    fun `work apps shown when showWorkApps is true`() {
        val state = TargetAppsUiState(
            apps = allApps,
            showWorkApps = true,
            showUserApps = true,
            showSystemApps = true
        ).recompute()

        assertTrue(state.filteredApps.any { it.isWorkProfile })
        assertEquals(3, state.filteredApps.size)
    }

    @Test
    fun `personal system app hidden when showSystemApps is false, work app unaffected by that flag`() {
        val state = TargetAppsUiState(
            apps = allApps,
            showWorkApps = true,
            showUserApps = true,
            showSystemApps = false
        ).recompute()

        assertTrue(state.filteredApps.none { it.packageName == "com.android.chrome" && !it.isWorkProfile })
        assertTrue(state.filteredApps.any { it.isWorkProfile })
    }

    @Test
    fun `search query filters work apps by label`() {
        val state = TargetAppsUiState(
            apps = allApps,
            showWorkApps = true,
            showUserApps = true,
            showSystemApps = true,
            searchQuery = "Work"
        ).recompute()

        assertEquals(1, state.filteredApps.size)
        assertTrue(state.filteredApps.first().isWorkProfile)
    }

    @Test
    fun `both personal and work rows checked when package in selectedPackages`() {
        val state = TargetAppsUiState(
            apps = allApps,
            showWorkApps = true,
            showUserApps = true,
            showSystemApps = true,
            selectedPackages = setOf("com.android.chrome")
        ).recompute()

        val chromeRows = state.filteredApps.filter { it.packageName == "com.android.chrome" }
        assertEquals(2, chromeRows.size)
        assertTrue(chromeRows.all { it.isSelected })
    }

    @Test
    fun `missingRecommended lists installed recommended apps not in scope`() {
        val state = TargetAppsUiState(
            apps = allApps + TargetAppItem(
                label = "WeChat",
                packageName = "com.tencent.mm",
            ) + TargetAppItem(
                label = "Amap",
                packageName = "com.autonavi.minimap",
            ),
            showWorkApps = true,
            showUserApps = true,
            showSystemApps = true,
            isHookMode = true,
        ).recompute()

        // 微信 and 高德 are in the recommended list, installed, and not selected → missing.
        assertEquals(
            listOf("com.autonavi.minimap", "com.tencent.mm"),
            state.missingRecommended.sorted(),
        )
        // Chrome / Maps are not recommended at all.
        assertTrue(state.missingRecommended.none { it.contains("chrome") })
        assertTrue(state.missingRecommended.none { it.contains("google.android.maps") })
    }

    @Test
    fun `missingRecommended excludes selected and pending packages`() {
        val apps = listOf(
            TargetAppItem(label = "WeChat", packageName = "com.tencent.mm"),
            TargetAppItem(label = "QQ", packageName = "com.tencent.mobileqq"),
        )
        val state = TargetAppsUiState(
            apps = apps,
            showWorkApps = true,
            showUserApps = true,
            showSystemApps = true,
            selectedPackages = setOf("com.tencent.mm"),
            pendingPackages = setOf("com.tencent.mobileqq"),
            isHookMode = true,
        ).recompute()

        assertTrue(state.missingRecommended.isEmpty())
    }

    @Test
    fun `missingRecommended empty when no recommended apps installed`() {
        val state = TargetAppsUiState(
            apps = allApps,
            showWorkApps = true,
            showUserApps = true,
            showSystemApps = true,
            isHookMode = true,
        ).recompute()

        assertTrue(state.missingRecommended.isEmpty())
    }
}
