package com.myhuanxing.app.manager.ui.map.route

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.myhuanxing.app.R
import com.myhuanxing.app.data.ROUTE_MIN_POINTS
import com.myhuanxing.app.data.model.Route
import com.myhuanxing.app.data.repository.PreferencesRepository
import com.myhuanxing.app.manager.route.RoutePlaybackStatus
import com.myhuanxing.app.manager.route.RouteSummary
import com.myhuanxing.app.manager.ui.theme.BrandTopBarColors
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlin.math.roundToInt

/**
 * Bottom card for Route mode — compact, draggable and collapsible.
 *
 * Design notes:
 * - The stat strip (points / distance / time) was removed: it duplicated the bottom-sheet data
 *   and made the card too tall over the map. A short point count stays in the header subtitle.
 * - The whole card can be dragged anywhere on screen via the grip in the header, so it never has
 *   to cover the map controls. The offset is remembered while this composable is alive.
 * - The card can shrink to a slim bar (the chevron in the header) when you want more map space.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoutePanel(
    route: Route,
    summary: RouteSummary,
    editable: Boolean,
    playback: RoutePlaybackStatus?,
    playButton: @Composable () -> Unit,
    onDefaultSpeedClick: () -> Unit,
    onLoopChange: (Boolean) -> Unit,
    onReversedChange: (Boolean) -> Unit,
    onFollowRoadsChange: (Boolean) -> Unit,
    onOrderChange: (List<String>) -> Unit,
    onDeletePoint: (String) -> Unit,
    onSave: () -> Unit,
    onLoad: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var compact by rememberSaveable { mutableStateOf(false) }
    var pointsExpanded by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val preferencesRepository = remember { PreferencesRepository(context) }
    var drift by remember { mutableStateOf(Offset.Zero) }

    // Un-dragged top-left of the card in root coordinates, plus the card size and root size.
    // All are measured on wrappers that are NOT offset, so the anchor stays constant while drift
    // changes. Deriving the clamp from real geometry (instead of assuming a bottom-center dock
    // with hard-coded maxY = 0) makes all four edges reachable symmetrically AND guarantees the
    // drag grip can never be pushed off-screen — fixing both "can't move back from an edge" and
    // "downward movement blocked".
    var anchor by remember { mutableStateOf(Offset.Zero) }
    var cardWidthPx by remember { mutableStateOf(0f) }
    var cardHeightPx by remember { mutableStateOf(0f) }
    var rootWidthPx by remember { mutableStateOf(0f) }
    var rootHeightPx by remember { mutableStateOf(0f) }
    var measured by remember { mutableStateOf(false) }

    // Keep the whole card inside the screen, with a small margin so the grip stays tappable.
    // Before the first measurement use a generous range so the card is never stuck waiting.
    val edgeMarginPx = with(LocalDensity.current) { 12.dp.toPx() }
    val minX = if (measured) -anchor.x + edgeMarginPx else -rootWidthPx
    val maxX = if (measured) rootWidthPx - cardWidthPx - anchor.x - edgeMarginPx else rootWidthPx
    val minY = if (measured) -anchor.y + edgeMarginPx else -rootHeightPx
    val maxY = if (measured) rootHeightPx - cardHeightPx - anchor.y - edgeMarginPx else rootHeightPx

    val dragModifier = Modifier.pointerInput(Unit) {
        detectDragGestures(
            onDragEnd = {
                // Persist only on release, as 0..1 fractions so it survives rotation / displays.
                val lx = drift.x.coerceIn(minX, maxX)
                val ly = drift.y.coerceIn(minY, maxY)
                val finalLeft = anchor.x + lx
                val finalTop = anchor.y + ly
                val denomX = rootWidthPx - cardWidthPx
                val denomY = rootHeightPx - cardHeightPx
                if (denomX > 0f && denomY > 0f) {
                    preferencesRepository.saveRoutePanelPosition(
                        (finalLeft / denomX).coerceIn(0f, 1f),
                        (finalTop / denomY).coerceIn(0f, 1f),
                    )
                }
            },
        ) { change, amount ->
            change.consume()
            drift = Offset(
                (drift.x + amount.x).coerceIn(minX, maxX),
                (drift.y + amount.y).coerceIn(minY, maxY),
            )
        }
    }

    // Outer box carries the caller's modifier (dock alignment / nav inset / padding) and measures
    // the un-dragged anchor in root coordinates. It is NOT offset, so the anchor stays constant
    // while the inner Surface moves — that is what makes the four-edge clamp correct.
    Box(modifier = modifier.onGloballyPositioned { coords ->
        val p = coords.positionInRoot()
        val root = coords.findRootCoordinates()
        val newAnchor = Offset(p.x, p.y)
        val newRootW = root.size.width.toFloat()
        val newRootH = root.size.height.toFloat()
        val newCardW = coords.size.width.toFloat()
        val newCardH = coords.size.height.toFloat()
        val firstMeasure = !measured && newRootW > 0f && newRootH > 0f && newCardW > 0f && newCardH > 0f
        anchor = newAnchor
        rootWidthPx = newRootW
        rootHeightPx = newRootH
        cardWidthPx = newCardW
        cardHeightPx = newCardH
        if (firstMeasure) {
            // Restore remembered position once, after real geometry is known. Stored as 0..1
            // fractions so it survives rotation / display-size changes.
            val nx = preferencesRepository.getRoutePanelPositionX()
            val ny = preferencesRepository.getRoutePanelPositionY()
            if (nx != null && ny != null) {
                val denomX = newRootW - newCardW
                val denomY = newRootH - newCardH
                if (denomX > 0f && denomY > 0f) {
                    drift = Offset(nx * denomX - newAnchor.x, ny * denomY - newAnchor.y)
                }
            }
            measured = true
        }
    }) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        shadowElevation = 8.dp,
        modifier = Modifier
            .offset {
                IntOffset(
                    drift.x.coerceIn(minX, maxX).roundToInt(),
                    drift.y.coerceIn(minY, maxY).roundToInt(),
                )
            },
    ) {
        Column {
            // Branded header strip — also the drag handle and the compact/full switch.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(BrandTopBarColors)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Large (48dp) drag target: the old 22dp grip was hard to grab once the card
                    // sat near an edge. The whole strip is the handle; the icon is just visual.
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .then(dragModifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.DragHandle,
                            contentDescription = stringResource(R.string.cd_route_drag),
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(2.dp))
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.Route,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.route_card_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                        if (!compact) {
                            Text(
                                text = briefSummary(summary),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    playButton()
                    IconButton(onClick = { compact = !compact }) {
                        Icon(
                            imageVector = if (compact) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = stringResource(if (compact) R.string.cd_route_show_points else R.string.cd_route_hide_points),
                            tint = Color.White,
                        )
                    }
                }
            }

            // Compact mode: show only the play controls row (speed/loop/reverse/follow) without
            // the point list — the slim bar gives the map maximum room.
            AnimatedVisibility(visible = !compact) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                    if (summary.pointCount < 2) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Default.AddLocationAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    stringResource(R.string.route_empty_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    stringResource(R.string.route_empty_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        AssistChip(
                            onClick = onDefaultSpeedClick,
                            enabled = editable,
                            leadingIcon = {
                                Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(14.dp))
                            },
                            label = {
                                Text(
                                    if (route.defaultVariationPercent > 0) {
                                        stringResource(
                                            R.string.route_default_speed_with_variation,
                                            speedChoiceText(route.defaultSpeed),
                                            route.defaultVariationPercent,
                                        )
                                    } else {
                                        stringResource(R.string.route_default_speed, speedChoiceText(route.defaultSpeed))
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                        )
                        FilterChip(
                            selected = route.loop,
                            onClick = { onLoopChange(!route.loop) },
                            enabled = editable,
                            leadingIcon = {
                                if (route.loop) Icon(Icons.Default.Loop, contentDescription = null, modifier = Modifier.size(14.dp))
                            },
                            label = { Text(stringResource(R.string.route_loop)) },
                        )
                        FilterChip(
                            selected = route.reversed,
                            onClick = { onReversedChange(!route.reversed) },
                            enabled = editable,
                            leadingIcon = {
                                if (route.reversed) Icon(Icons.Default.SwapVert, contentDescription = null, modifier = Modifier.size(14.dp))
                            },
                            label = { Text(stringResource(R.string.route_reverse)) },
                        )
                        FilterChip(
                            selected = route.followRoads,
                            onClick = { onFollowRoadsChange(!route.followRoads) },
                            enabled = editable,
                            leadingIcon = {
                                if (route.followRoads) Icon(Icons.Default.Route, contentDescription = null, modifier = Modifier.size(14.dp))
                            },
                            label = { Text(stringResource(R.string.route_follow_roads)) },
                        )
                        // Points used to be a lone chevron below the card, which read as a stray
                        // control. Keep every route action on the same chip row instead.
                        FilterChip(
                            selected = pointsExpanded,
                            onClick = { pointsExpanded = !pointsExpanded },
                            enabled = route.points.isNotEmpty(),
                            leadingIcon = {
                                Icon(
                                    imageVector = if (pointsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                            },
                            label = {
                                Text(
                                    if (route.points.isEmpty()) {
                                        stringResource(R.string.route_points_chip)
                                    } else {
                                        stringResource(R.string.route_points_count, route.points.size)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                        )
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.cd_route_options))
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.route_save_to_favorites)) },
                                    enabled = route.points.size >= ROUTE_MIN_POINTS,
                                    onClick = { menuOpen = false; onSave() },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.route_load_from_favorites)) },
                                    enabled = editable,
                                    onClick = { menuOpen = false; onLoad() },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.route_clear)) },
                                    enabled = editable && route.points.isNotEmpty(),
                                    onClick = { menuOpen = false; onClear() },
                                )
                            }
                        }
                    }

                    playback?.let { status ->
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { status.status.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                        )
                    }

                    AnimatedVisibility(visible = pointsExpanded && route.points.isNotEmpty()) {
                        Column {
                            Spacer(Modifier.height(4.dp))
                            PointList(
                                route = route,
                                editable = editable,
                                onOrderChange = onOrderChange,
                                onDeletePoint = onDeletePoint,
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun briefSummary(summary: RouteSummary): String = when {
    summary.pointCount == 0 -> stringResource(R.string.route_empty_hint)
    summary.pointCount < ROUTE_MIN_POINTS -> stringResource(R.string.route_needs_two_points)
    else -> stringResource(R.string.favorites_route_points, summary.pointCount)
}

/** Reorders locally while dragging and commits the new order once, when the drag stops. */
@Composable
private fun PointList(route: Route, editable: Boolean, onOrderChange: (List<String>) -> Unit, onDeletePoint: (String) -> Unit) {
    var order by remember(route.points) { mutableStateOf(route.points) }
    val commitOrder by rememberUpdatedState(newValue = { onOrderChange(order.map { p -> p.id }) })
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        order = order.toMutableList().apply { add(to.index, removeAt(from.index)) }
    }
    LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp)) {
        items(order, key = { it.id }) { point ->
            ReorderableItem(reorderState, key = point.id) {
                val number = order.indexOf(point) + 1
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    IconButton(
                        enabled = editable,
                        onClick = {},
                        modifier = Modifier.draggableHandle(
                            enabled = editable,
                            onDragStopped = { commitOrder() },
                        ),
                    ) {
                        Icon(Icons.Default.DragHandle, contentDescription = stringResource(R.string.cd_route_drag_handle, number))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.route_point_label, number), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = point.label
                                ?: stringResource(R.string.coordinates_lat_lon, "%.5f".format(point.latitude), "%.5f".format(point.longitude)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(enabled = editable, onClick = { onDeletePoint(point.id) }) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.cd_route_delete_point, number),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}
