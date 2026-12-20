package com.myhuanxing.app.manager.ui.map

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
}

/**
 * Content of the [ModalNavigationDrawer] used throughout the app.
 *
 * Renders a single, tidy Navigation section plus an About entry and a sticky version footer at
 * the bottom. Navigation items highlight the currently active destination reactively via
 * [currentBackStackEntryAsState].
 *
 * **Navigation behaviour**: tapping a navigation item calls the internal `navigateTo` helper which:
 * - Skips [NavController.navigate] if the destination is already active (avoids duplicate back-
 *   stack entries) but still closes the drawer.
 * - Calls [onNavigate] before navigating to a *different* destination so [MapScreen] can record
 *   the drawer-reopen intent (see [MapViewModel.requestReopenDrawer]).
 * - Uses `launchSingleTop = true` to prevent multiple copies of the same screen on the back stack.
 *
 * The "How to use" item opens an [Intent.ACTION_VIEW] external link and then closes the drawer;
 * it does not trigger [onNavigate].
 *
 * @param navController Used to read the current destination and perform in-app navigation.
 * @param onCloseDrawer Callback that closes the [ModalNavigationDrawer]; called after every item
 *   tap (navigation or external link).
 * @param onNavigate Callback invoked before navigating to a *different* screen. Used by
 *   [MapScreen] to set the drawer-reopen flag so the drawer is restored when the user goes back.
 */
@Composable
fun DrawerContent(
    navController: NavController,
    onCloseDrawer: () -> Unit = {},
    onNavigate: () -> Unit = {}
) {
    val context = LocalContext.current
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
                Spacer(modifier = Modifier.height(DrawerDimensions.SECTION_SPACING))

                // Navigation is grouped into cards so 11 flat rows gain a clear hierarchy.
                // Every item keeps the exact same onClick / isSelected behaviour as before.
                DrawerGroupCard(title = stringResource(R.string.drawer_group_location)) {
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

                DrawerGroupCard(title = stringResource(R.string.drawer_group_config)) {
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

                DrawerGroupCard(title = stringResource(R.string.drawer_group_system)) {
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

                DrawerGroupCard(title = stringResource(R.string.drawer_group_more)) {
                    DrawerItem(
                        icon = LineAwesomeIcons.BookSolid,
                        label = stringResource(R.string.drawer_how_to_use),
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/noobexon1/XposedFakeLocation#readme"))
                            context.startActivity(intent)
                            onCloseDrawer()
                        }
                    )
                    DrawerItem(
                        icon = LineAwesomeIcons.InfoCircleSolid,
                        label = stringResource(R.string.screen_about),
                        onClick = { navigateTo(Screen.About.route) },
                        isSelected = currentRoute == Screen.About.route
                    )
                }
            }

            Text(
                text = stringResource(R.string.drawer_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier
                    .padding(DrawerDimensions.SECTION_PADDING)
                    .align(Alignment.CenterHorizontally)
            )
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
            color = androidx.compose.ui.graphics.Color.White
        )
        Text(
            text = stringResource(R.string.drawer_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.82f)
        )
    }
}

/**
 * A titled card that groups related [DrawerItem]s. The whole group sits on one subtle raised
 * surface with a small caption, replacing the previous flat list so the 11 destinations read as
 * four clear buckets instead of one long unbroken column. Items keep their own background when
 * selected, so active state stays visible inside the card.
 */
@Composable
private fun DrawerGroupCard(
    title: String,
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
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = DrawerDimensions.SECTION_PADDING, top = 2.dp, bottom = 4.dp),
        )
        Column(content = content)
    }
}

/**
 * A single tappable row in the navigation drawer.
 *
 * When [isSelected] is `true`, the row is rendered with a filled `primaryContainer` background and
 * `onPrimaryContainer` tint to provide active-destination feedback. Otherwise it renders on a
 * transparent background with the default `onSurface` tint.
 *
 * @param icon Leading icon for the item.
 * @param label Display label text.
 * @param onClick Action invoked when the row is tapped.
 * @param isSelected Whether this item represents the currently active destination.
 * @param trailingIcon Optional composable placed at the end of the row (e.g. a badge or arrow).
 */
@Composable
private fun DrawerItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    isSelected: Boolean = false,
    trailingIcon: @Composable (() -> Unit)? = null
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

            trailingIcon?.invoke()
        }
    }
}
