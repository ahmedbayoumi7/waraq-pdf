package app.waraq.pdf.ui.layout

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.TabletMac
import androidx.compose.material.icons.rounded.ViewQuilt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.waraq.pdf.R
import app.waraq.pdf.data.LayoutMode

/** Top-level destinations for Waraq PDF. */
enum class WaraqDestination(
    @StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    HOME(R.string.nav_home, Icons.Rounded.Home),
    READER(R.string.nav_reader, Icons.AutoMirrored.Rounded.MenuBook),
    TOOLS(R.string.nav_tools, Icons.Rounded.Build),
    ORGANIZE(R.string.nav_organize, Icons.Rounded.AutoAwesomeMosaic),
}

/** Cycles layout mode: AUTO -> MOBILE -> TABLET -> AUTO. */
fun nextLayoutMode(current: LayoutMode): LayoutMode {
    return when (current) {
        LayoutMode.AUTO -> LayoutMode.MOBILE
        LayoutMode.MOBILE -> LayoutMode.TABLET
        LayoutMode.TABLET -> LayoutMode.AUTO
    }
}

@StringRes
private fun layoutModeLabelRes(mode: LayoutMode): Int = when (mode) {
    LayoutMode.AUTO -> R.string.layout_auto
    LayoutMode.MOBILE -> R.string.layout_mobile
    LayoutMode.TABLET -> R.string.layout_tablet
}

private fun layoutModeIcon(mode: LayoutMode): ImageVector = when (mode) {
    LayoutMode.AUTO -> Icons.Rounded.ViewQuilt
    LayoutMode.MOBILE -> Icons.Rounded.PhoneAndroid
    LayoutMode.TABLET -> Icons.Rounded.TabletMac
}

/**
 * Adaptive navigation shell switching between a bottom [NavigationBar] on mobile
 * and a side [NavigationRail] on tablet layouts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdaptiveScaffold(
    currentDestination: WaraqDestination,
    onDestinationSelected: (WaraqDestination) -> Unit,
    layoutMode: LayoutMode,
    isTablet: Boolean,
    onToggleLayoutMode: () -> Unit,
    content: @Composable () -> Unit,
) {
    val modeLabel = stringResource(layoutModeLabelRes(layoutMode))

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(R.drawable.ic_waraq_logo),
                            contentDescription = null,
                            modifier = Modifier.size(30.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                },
                actions = {
                    FilterChip(
                        selected = layoutMode != LayoutMode.AUTO,
                        onClick = onToggleLayoutMode,
                        label = {
                            Text(text = stringResource(R.string.action_toggle_layout, modeLabel))
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = layoutModeIcon(layoutMode),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        modifier = Modifier.padding(end = 12.dp),
                    )
                },
            )
        },
        bottomBar = {
            if (!isTablet) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                ) {
                    WaraqDestination.entries.forEach { destination ->
                        val label = stringResource(destination.labelRes)
                        NavigationBarItem(
                            selected = destination == currentDestination,
                            onClick = { onDestinationSelected(destination) },
                            icon = {
                                Icon(
                                    imageVector = destination.icon,
                                    contentDescription = label,
                                )
                            },
                            label = { Text(text = label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (isTablet) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                ) {
                    WaraqDestination.entries.forEach { destination ->
                        val label = stringResource(destination.labelRes)
                        NavigationRailItem(
                            selected = destination == currentDestination,
                            onClick = { onDestinationSelected(destination) },
                            icon = {
                                Icon(
                                    imageVector = destination.icon,
                                    contentDescription = label,
                                )
                            },
                            label = { Text(text = label) },
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                content()
            }
        }
    }
}
