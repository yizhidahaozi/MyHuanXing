package com.myqinglu.app.data.model

import androidx.annotation.StringRes
import com.myqinglu.app.R
import com.myqinglu.app.data.DEFAULT_MAP_SOURCE
import com.myqinglu.app.data.MAP_SOURCE_AMAP
import com.myqinglu.app.data.MAP_SOURCE_AUTO
import com.myqinglu.app.data.MAP_SOURCE_OPENFREEMAP

/** Map source choices shown in Settings: AUTO resolves by device locale. */
enum class MapSource(val tag: String, @StringRes val labelRes: Int) {
    AUTO(MAP_SOURCE_AUTO, R.string.map_source_auto),
    OPENFREEMAP(MAP_SOURCE_OPENFREEMAP, R.string.map_source_openfreemap),
    AMAP(MAP_SOURCE_AMAP, R.string.map_source_amap);

    companion object {
        fun fromTag(tag: String?): MapSource =
            entries.firstOrNull { it.tag == tag } ?: OPENFREEMAP
    }
}
