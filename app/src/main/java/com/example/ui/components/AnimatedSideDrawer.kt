package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.AppTab
import com.example.R
import com.example.data.DateHelpers

/**
 * Smooth lifting side navigation drawer:
 * - Drawer slides smoothly forward from the left with shadow and elevation
 * - Main screen gently shifts right, scales down, and rounds its corners
 * - Contains all app navigation destinations, Dark/Light theme switch, default alert timing, and sign out
 */
@Composable
fun AnimatedSideDrawer(
    isOpen: Boolean,
    onOpen: () -> Unit,
    onClose: () -> Unit,
    currentTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    badgeCounts: Map<AppTab, Int>,
    displayName: String,
    email: String,
    isDarkMode: Boolean,
    onToggleDarkMode: (Boolean) -> Unit,
    defaultNotifyMinutes: Int,
    onOpenSettings: () -> Unit,
    onSignOut: () -> Unit,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val drawerWidthDp = 296.dp
    val drawerWidthPx = with(density) { drawerWidthDp.toPx() }
    val shiftPx = with(density) { 210.dp.toPx() }
    val edgeThresholdPx = with(density) { 28.dp.toPx() }

    var dragAccum by remember { mutableFloatStateOf(0f) }

    val openProgress by animateFloatAsState(
        targetValue = if (isOpen) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.86f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "drawerLiftProgress"
    )

    BackHandler(enabled = isOpen) {
        onClose()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .pointerInput(isOpen) {
                detectHorizontalDragGestures(
                    onDragStart = { startOffset ->
                        dragAccum = 0f
                        // Only capture drag when already open or starting from the left edge.
                        if (!isOpen && startOffset.x > edgeThresholdPx) {
                            dragAccum = Float.NaN
                        }
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        if (dragAccum.isNaN()) return@detectHorizontalDragGestures
                        dragAccum += dragAmount
                    },
                    onDragEnd = {
                        if (!dragAccum.isNaN()) {
                            if (!isOpen && dragAccum > 70f) onOpen()
                            if (isOpen && dragAccum < -70f) onClose()
                        }
                        dragAccum = 0f
                    },
                    onDragCancel = { dragAccum = 0f }
                )
            }
    ) {
        // Main app content shifts aside, gently scales down, and rounds corners when drawer lifts forward.
        val cornerDp = (28f * openProgress).dp
        val contentScale = 1f - (0.075f * openProgress)
        val contentTranslationX = shiftPx * openProgress
        val contentElevation = (12f * openProgress).dp

        Surface(
            shape = RoundedCornerShape(cornerDp),
            shadowElevation = contentElevation,
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = contentScale
                    scaleY = contentScale
                    translationX = contentTranslationX
                    shadowElevation = contentElevation.toPx()
                    shape = RoundedCornerShape(cornerDp)
                    clip = openProgress > 0.01f
                }
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                content()

                // Tap scrim to close drawer smoothly.
                if (openProgress > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.28f * openProgress))
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() },
                                onClick = onClose
                            )
                            .testTag("drawer_scrim")
                    )
                }
            }
        }

        // Lifted side navigation panel coming right forward over the shifted canvas.
        if (openProgress > 0.005f) {
            val panelOffsetX = -drawerWidthPx * (1f - openProgress)
            val panelScale = 0.94f + (0.06f * openProgress)
            Surface(
                shape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                tonalElevation = 6.dp,
                shadowElevation = (18f * openProgress).dp,
                modifier = Modifier
                    .fillMaxHeight()
                    .width(drawerWidthDp)
                    .graphicsLayer {
                        translationX = panelOffsetX
                        scaleX = panelScale
                        scaleY = panelScale
                        alpha = openProgress.coerceIn(0f, 1f)
                    }
                    .testTag("side_navigation_drawer")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Brand Header
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                shadowElevation = 3.dp,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_app_icon_fg),
                                    contentDescription = "My Days logo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = displayName.ifBlank { email.ifBlank { "Personal space" } },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "NAVIGATE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )

                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            val badge = badgeCounts[tab] ?: 0
                            DrawerNavItem(
                                tab = tab,
                                selected = selected,
                                badgeCount = badge,
                                onClick = {
                                    onSelectTab(tab)
                                    onClose()
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = "PREFERENCES",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )

                        // Light / Dark Mode Toggle Switch
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleDarkMode(!isDarkMode) }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = if (isDarkMode) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                    contentDescription = null,
                                    tint = if (isDarkMode) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isDarkMode) "Dark mode" else "Light mode",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (isDarkMode) "Night comfort" else "Sunlit linen",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = isDarkMode,
                                    onCheckedChange = onToggleDarkMode,
                                    colors = SwitchDefaults.colors(
                                        checkedTrackColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier.testTag("drawer_dark_mode_switch")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        // Default Alert Timing shortcut
                        Surface(
                            onClick = {
                                onClose()
                                onOpenSettings()
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("drawer_default_alert_button")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Default alert timing",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = DateHelpers.formatLeadTime(defaultNotifyMinutes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Bottom Sign Out Footer
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = (displayName.ifBlank { email }).firstOrNull()?.uppercase() ?: "M",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            TextButton(
                                onClick = {
                                    onClose()
                                    onSignOut()
                                },
                                modifier = Modifier.testTag("drawer_sign_out_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_sign_out))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerNavItem(
    tab: AppTab,
    selected: Boolean,
    badgeCount: Int,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        label = "drawerItemBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "drawerItemFg"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = bg,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag("drawer_nav_${tab.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                contentDescription = stringResource(tab.labelRes),
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = stringResource(tab.labelRes),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = contentColor,
                modifier = Modifier.weight(1f)
            )
            if (badgeCount > 0) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}
