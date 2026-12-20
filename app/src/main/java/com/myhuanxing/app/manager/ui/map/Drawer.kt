package com.myhuanxing.app.manager.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import coil.compose.AsyncImage
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.myhuanxing.app.BuildConfig
import com.myhuanxing.app.R
import com.myhuanxing.app.manager.ui.navigation.Screen
import com.myhuanxing.app.manager.ui.theme.brandGradient
import compose.icons.LineAwesomeIcons
import compose.icons.lineawesomeicons.HeartSolid
import compose.icons.lineawesomeicons.BookSolid
import compose.icons.lineawesomeicons.InfoCircleSolid
import compose.icons.lineawesomeicons.MapSolid
import java.util.Locale

/** Centralised spacing and size constants for the navigation drawer layout. */
private object DrawerDimensions {
    val SECTION_SPACING = 24.dp
    val ITEM_SPACING = 4.dp
    val ICON_SIZE = 24.dp
    val SECTION_PADDING = 8.dp
    val HEADER_PADDING = 16.dp
    val DRAWER_PADDING = 16.dp
    val ITEM_PADDING = 12.dp
    val ITEM_CORNER_RADIUS = 12.dp
    val ACTIVE_BAR_WIDTH = 3.dp
    val ACTIVE_BAR_HEIGHT = 22.dp
}

/**
 * Content of the [ModalNavigationDrawer] used throughout the app.
 *
 * Navigation items highlight the currently active destination reactively via
 * [currentBackStackEntryAsState]. A compact status card under the header shows whether spoofing
 * is running, the active mode and the current coordinate, with a one-tap Stop action so the user
 * does not have to return to the map just to switch it off.
 *
 * **Navigation behaviour**: tapping a navigation item calls the internal `navigateTo` helper which:
 * - Skips [NavController.navigate] if the destination is already active (avoids duplicate back-
 *   stack entries) but still closes the drawer.
 * - Calls [onNavigate] before navigating to a *different* destination so [MapScreen] can record
 *   the drawer-reopen intent (see [MapViewModel.requestReopenDrawer]).
 * - Uses `launchSingleTop = true` to prevent multiple copies of the same screen on the back stack.
 *
 * @param navController Used to read the current destination and perform in-app navigation.
 * @param onCloseDrawer Callback that closes the [ModalNavigationDrawer]; called after every item
 *   tap or status action.
 * @param onNavigate Callback invoked before navigating to a *different* screen. Used by
 *   [MapScreen] to set the drawer-reopen flag so the drawer is restored when the user goes back.
 * @param isPlaying Whether spoofing is currently active (drives the status card).
 * @param modeLabel Human-readable active runtime mode shown in the status card.
 * @param coordinateText Current target coordinate formatted for display, or null when no point
 *   has been selected.
 * @param onStop Callback for the status card's Stop button; only invoked while [isPlaying].
 * @param updateTag Non-blank when an update is available; shown as a badge by the version footer.
 */
@Composable
fun DrawerContent(
    navController: NavController,
    onCloseDrawer: () -> Unit = {},
    onNavigate: () -> Unit = {},
    isPlaying: Boolean = false,
    modeLabel: String = "",
    coordinateText: String? = null,
    onStop: () -> Unit = {},
    updateTag: String = "",
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val navigateTo: (String) -> Unit = { route ->
        if (route != currentRoute) {
            onNavigate()
            navController.navigate(route) { launchSingleTop = true }
        }
        onCloseDrawer()
    }

    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        drawerContentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(DrawerDimensions.DRAWER_PADDING)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                DrawerHeader()
                Spacer(modifier = Modifier.height(DrawerDimensions.ITEM_SPACING + 4.dp))
                DrawerStatusCard(isPlaying, modeLabel, coordinateText, onStop, onCloseDrawer)
                Spacer(modifier = Modifier.height(DrawerDimensions.SECTION_SPACING))

                // Navigation is grouped into cards so 11 destinations gain a clear hierarchy.
                // Every item keeps the exact same onClick / isSelected behaviour as before.
                DrawerGroupCard(
                    title = stringResource(R.string.drawer_group_location),
                    icon = LineAwesomeIcons.MapSolid
                ) {
                    DrawerItem(
                        icon = LineAwesomeIcons.MapSolid,
                        label = stringResource(R.string.drawer_map),
                        onClick = { navigateTo(Screen.Map.route) },
                        isSelected = currentRoute == Screen.Map.route
                    )
                    DrawerItem(
                        icon = Icons.Default.AutoAwesome,
                        label = stringResource(R.string.screen_scenes),
                        onClick = { navigateTo(Screen.Scenes.route) },
                        isSelected = currentRoute == Screen.Scenes.route
                    )
                    DrawerItem(
                        icon = LineAwesomeIcons.HeartSolid,
                        label = stringResource(R.string.screen_favorites),
                        onClick = { navigateTo(Screen.Favorites.route) },
                        isSelected = currentRoute == Screen.Favorites.route
                    )
                }

                DrawerGroupCard(
                    title = stringResource(R.string.drawer_group_config),
                    icon = Icons.Default.Tune
                ) {
                    DrawerItem(
                        icon = Icons.Default.Apps,
                        label = stringResource(R.string.screen_target_apps),
                        onClick = { navigateTo(Screen.TargetApps.route) },
                        isSelected = currentRoute == Screen.TargetApps.route
                    )
                    DrawerItem(
                        icon = Icons.Default.AccountTree,
                        label = stringResource(R.string.screen_scope_config),
                        onClick = { navigateTo(Screen.ScopeConfig.route) },
                        isSelected = currentRoute == Screen.ScopeConfig.route
                    )
                    DrawerItem(
                        icon = Icons.Default.Tune,
                        label = stringResource(R.string.screen_modes),
                        onClick = { navigateTo(Screen.Modes.route) },
                        isSelected = currentRoute == Screen.Modes.route
                    )
                    DrawerItem(
                        icon = Icons.Default.Settings,
                        label = stringResource(R.string.screen_settings),
                        onClick = { navigateTo(Screen.Settings.route) },
                        isSelected = currentRoute == Screen.Settings.route
                    )
                }

                DrawerGroupCard(
                    title = stringResource(R.string.drawer_group_system),
                    icon = Icons.Default.Security
                ) {
                    DrawerItem(
                        icon = Icons.Default.Security,
                        label = stringResource(R.string.screen_permissions),
                        onClick = { navigateTo(Screen.PermissionsCenter.route) },
                        isSelected = currentRoute == Screen.PermissionsCenter.route
                    )
                    DrawerItem(
                        icon = Icons.Default.MonitorHeart,
                        label = stringResource(R.string.screen_diagnostics),
                        onClick = { navigateTo(Screen.Diagnostics.route) },
                        isSelected = currentRoute == Screen.Diagnostics.route
                    )
                }

                DrawerGroupCard(
                    title = stringResource(R.string.drawer_group_more),
                    icon = LineAwesomeIcons.BookSolid
                ) {
                    DrawerItem(
                        icon = LineAwesomeIcons.BookSolid,
                        label = stringResource(R.string.drawer_how_to_use),
                        onClick = { navigateTo(Screen.Guide.route) },
                        isSelected = currentRoute == Screen.Guide.route
                    )
                    DrawerItem(
                        icon = LineAwesomeIcons.InfoCircleSolid,
                        label = stringResource(R.string.screen_about),
                        onClick = { navigateTo(Screen.About.route) },
                        isSelected = currentRoute == Screen.About.route
                    )
                }
            }

            DrawerFooter(updateTag = updateTag, onOpenSettings = { navigateTo(Screen.Settings.route) })
        }
    }
}

/**
 * Compact live-status card: whether spoofing is active, the mode, the current coordinate and a
 * one-tap Stop button (only while running). Tapping the card body returns to the map.
 */
@Composable
private fun DrawerStatusCard(
    isPlaying: Boolean,
    modeLabel: String,
    coordinateText: String?,
    onStop: () -> Unit,
    onOpenMap: () -> Unit,
) {
    val statusText = if (isPlaying) stringResource(R.string.drawer_status_running)
                     else stringResource(R.string.drawer_status_idle)
    val detailText = when {
        !coordinateText.isNullOrBlank() -> coordinateText
        else -> stringResource(R.string.drawer_status_no_point)
    }
    val dotColor = if (isPlaying) MaterialTheme.colorScheme.primary
                   else MaterialTheme.colorScheme.outline
    val cardColor = if (isPlaying) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpenMap),
        color = cardColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(RoundedCornerShape(50))
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (modeLabel.isNotBlank()) "$statusText · $modeLabel" else statusText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = detailText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isPlaying) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { onStop() },
                ) {
                    Text(
                        text = stringResource(R.string.drawer_status_stop),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

/**
 * Sticky header at the top of the drawer sheet showing the app name and a short subtitle.
 */
@Composable
private fun DrawerHeader() {
    val context = LocalContext.current
    val appIcon = remember { context.packageManager.getApplicationIcon(context.packageName) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .brandGradient()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AsyncImage(
            model = appIcon,
            contentDescription = null,
            modifier = Modifier.size(64.dp).clip(RoundedCornerShape(16.dp))
        )
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Text(
            text = stringResource(R.string.drawer_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.82f)
        )
    }
}

/**
 * Version footer with an optional "update available" badge. Tapping the badge opens Settings at
 * the update entry so the user can check/install without hunting for it.
 */
@Composable
private fun DrawerFooter(updateTag: String, onOpenSettings: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.drawer_version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
        )
        if (updateTag.isNotBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.clickable(onClick = onOpenSettings),
            ) {
                Text(
                    text = stringResource(R.string.drawer_update_badge),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
}

/**
 * A titled card that groups related [DrawerItem]s. The whole group sits on one subtle raised
 * surface with a small caption and a leading group icon, replacing the previous flat list so the
 * 11 destinations read as four clear buckets instead of one long unbroken column. Items keep their
 * own background when selected, so active state stays visible inside the card.
 */
@Composable
private fun DrawerGroupCard(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = DrawerDimensions.ITEM_SPACING)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(horizontal = 6.dp, vertical = 8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = DrawerDimensions.SECTION_PADDING, top = 2.dp, bottom = 4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Column(content = content)
    }
}

/**
 * A single tappable row in the navigation drawer.
 *
 * When [isSelected] is `true`, the row is rendered with a filled `primaryContainer` background,
 * `onPrimaryContainer` tint and a short leading accent bar, providing clear active-destination
 * feedback. Otherwise it renders on a transparent background with the default `onSurface` tint.
 *
 * @param icon Leading icon for the item.
 * @param label Display label text.
 * @param onClick Action invoked when the row is tapped.
 * @param isSelected Whether this item represents the currently active destination.
 */
@Composable
private fun DrawerItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    isSelected: Boolean = false,
) {
    val backgroundColor = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        Color.Transparent
    }

    val contentColor = if (isSelected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = DrawerDimensions.ITEM_SPACING)
            .clip(RoundedCornerShape(DrawerDimensions.ITEM_CORNER_RADIUS))
            .clickable(onClick = onClick),
        color = backgroundColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(DrawerDimensions.ITEM_PADDING),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .size(width = DrawerDimensions.ACTIVE_BAR_WIDTH, height = DrawerDimensions.ACTIVE_BAR_HEIGHT)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.primary)
                )
            } else {
                Spacer(modifier = Modifier.width(DrawerDimensions.ACTIVE_BAR_WIDTH))
            }
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(DrawerDimensions.ICON_SIZE),
                tint = contentColor
            )

            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = contentColor,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
