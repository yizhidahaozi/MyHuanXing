package com.myhuanxing.app.manager.ui.map

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
 * Compact card floating above the map showing the currently selected spoof point.
 *
 * Resolves a human-readable address via reverse geocoding ([resolveAddress]) and shows the raw
 * coordinates underneath. Failure to resolve is non-fatal: the card still shows the coordinates.
 * Tapping it copies "lat, lon" to the clipboard.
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
    ) {
    Surface(
        modifier = modifier.glassSurface(radius = 18.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable {
                    copyCoordinates(context, coordinates)
                    Toast.makeText(context, R.string.toast_coordinates_copied, Toast.LENGTH_SHORT).show()
                }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.Place,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = address?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.selected_location_resolving),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (address == null) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = coordinates,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = stringResource(R.string.cd_copy_coordinates),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
    }
}

private fun copyCoordinates(context: Context, coordinates: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("coordinates", coordinates))
}
