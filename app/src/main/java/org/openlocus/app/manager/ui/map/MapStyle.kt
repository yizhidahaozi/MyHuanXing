package org.openlocus.app.manager.ui.map

import org.openlocus.app.data.OPENFREEMAP_DARK_STYLE_URL
import org.openlocus.app.data.OPENFREEMAP_LIGHT_STYLE_URL

/** The MapLibre style to load: [customUrl] if set, else OpenFreeMap matching the theme. */
fun resolveStyleUrl(customUrl: String, dark: Boolean): String =
    customUrl.ifBlank { if (dark) OPENFREEMAP_DARK_STYLE_URL else OPENFREEMAP_LIGHT_STYLE_URL }
