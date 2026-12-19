package com.myhuanxing.app.data.model

import androidx.annotation.StringRes
import com.myhuanxing.app.R
import com.myhuanxing.app.data.MAP_SOURCE_AMAP
import com.myhuanxing.app.data.MAP_SOURCE_AUTO
import com.myhuanxing.app.data.MAP_SOURCE_OPENFREEMAP
import com.myhuanxing.app.data.DEFAULT_MAP_SOURCE

/** Map source choices shown in Settings: AUTO resolves by device locale and is the default. */
enum class MapSource(val tag: String, @StringRes val labelRes: Int) {
    AUTO(MAP_SOURCE_AUTO, R.string.map_source_auto),
    OPENFREEMAP(MAP_SOURCE_OPENFREEMAP, R.string.map_source_openfreemap),
    AMAP(MAP_SOURCE_AMAP, R.string.map_source_amap);

    companion object {
        fun fromTag(tag: String?): MapSource =
            entries.firstOrNull { it.tag.equals(tag, ignoreCase = true) }
                ?: entries.firstOrNull { it.tag == DEFAULT_MAP_SOURCE }
                ?: AUTO
    }
}
