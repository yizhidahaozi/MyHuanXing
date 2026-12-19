package com.myhuanxing.app.manager.ui.map

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myhuanxing.app.R
import com.myhuanxing.app.manager.geo.LatLon
import com.myhuanxing.app.manager.geo.Place
import com.myhuanxing.app.manager.ui.map.maplibre.offlineAreaName
import com.myhuanxing.app.manager.ui.theme.glassSurface
import org.osmdroid.util.GeoPoint
import java.util.Locale

/**
 * Compact chip floating over the map showing the currently selected spoof point: the resolved
 * community name on the first line and the raw coordinates on the second. Tapping it copies
 * "lat, lon" to the clipboard. Width hugs the content (capped) so it never blocks the map.
 *
 * [modifier] must be applied to the box child ([AnimatedVisibility]), not the inner [Surface]:
 * otherwise a BoxScope `align` in the caller is ignored and the chip drifts to a corner.
 */
@Composable
fun SelectedLocationCard(
    location: GeoPoint,
    resolveAddress: suspend (LatLon) -> Place?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var address by remember(location) { mutableStateOf<String?>(null) }
    val coordinates = String.format(Locale.US, "%.5f, %.5f", location.latitude, location.longitude)

    LaunchedEffect(location) {
        address = resolveAddress(LatLon(location.latitude, location.longitude))?.let(::offlineAreaName)
    }

    AnimatedVisibility(
        visible = true,
        enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
        modifier = modifier,
    ) {
        Surface(
            modifier = Modifier.glassSurface(radius = 16.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable {
                        copyCoordinates(context, coordinates)
                        Toast.makeText(context, R.string.toast_coordinates_copied, Toast.LENGTH_SHORT).show()
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Icon(
                        imageVector = Icons.Default.Place,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(7.dp).size(20.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = address?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.selected_location_resolving),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        color = if (address == null) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = coordinates,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = stringResource(R.string.cd_copy_coordinates),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

private fun copyCoordinates(context: Context, coordinates: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("coordinates", coordinates))
}
