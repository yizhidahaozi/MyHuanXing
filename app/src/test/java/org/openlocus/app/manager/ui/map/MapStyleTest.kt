package com.myhuanxing.app.manager.ui.map

import org.junit.Assert.assertEquals
import org.junit.Test
import com.myhuanxing.app.data.MAP_SOURCE_AMAP
import com.myhuanxing.app.data.MAP_SOURCE_AUTO
import com.myhuanxing.app.data.MAP_SOURCE_OPENFREEMAP

class MapStyleTest {

    @Test
    fun autoDefaultsToOpenFreeMapRegardlessOfLocale() {
        assertEquals(MAP_SOURCE_OPENFREEMAP, effectiveSource(MAP_SOURCE_AUTO, localeIsChinese = true))
        assertEquals(MAP_SOURCE_OPENFREEMAP, effectiveSource(MAP_SOURCE_AUTO, localeIsChinese = false))
    }

    @Test
    fun explicitSourcesAreNotOverridden() {
        assertEquals(MAP_SOURCE_AMAP, effectiveSource(MAP_SOURCE_AMAP, localeIsChinese = false))
        assertEquals(MAP_SOURCE_OPENFREEMAP, effectiveSource(MAP_SOURCE_OPENFREEMAP, localeIsChinese = true))
    }
}
