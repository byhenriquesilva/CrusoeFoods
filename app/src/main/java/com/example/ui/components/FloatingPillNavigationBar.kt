package com.example.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import com.crusoefoods.R
import com.example.ui.theme.LocalSemanticColors

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

enum class AppNavTab(
    val routeKey: String,
    @param:StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val devOnly: Boolean = false,
) {
    REGISTROS(
        routeKey = "registros",
        labelRes = R.string.nav_tab_registros,
        selectedIcon = Icons.Filled.Description,
        unselectedIcon = Icons.Outlined.Description,
    ),
    CAIXAS(
        routeKey = "caixas",
        labelRes = R.string.nav_tab_caixas,
        selectedIcon = Icons.Filled.Inventory2,
        unselectedIcon = Icons.Outlined.Inventory2,
    ),
    ROTULOS(
        routeKey = "rotulos",
        labelRes = R.string.nav_tab_rotulos,
        selectedIcon = Icons.AutoMirrored.Filled.Label,
        unselectedIcon = Icons.AutoMirrored.Outlined.Label,
    ),
    INSUMOS(
        routeKey = "insumos",
        labelRes = R.string.nav_tab_insumos,
        selectedIcon = Icons.Filled.Category,
        unselectedIcon = Icons.Outlined.Category,
    ),
    DEV(
        routeKey = "dev",
        labelRes = R.string.nav_tab_dev,
        selectedIcon = Icons.Filled.AdminPanelSettings,
        unselectedIcon = Icons.Outlined.AdminPanelSettings,
        devOnly = true,
    ),
}

val FLOATING_PILL_LIST_BOTTOM_PADDING = 115.dp

@Composable
fun AdaptiveMainNavigationShell(
    selectedTab: AppNavTab,
    onSelectTab: (AppNavTab) -> Unit,
    showDevTab: Boolean = false,
    hideNavigationChrome: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable (useNavigationRail: Boolean, bottomOverlayPadding: Dp) -> Unit,
) {
    val visibleTabs = remember(showDevTab) {
        AppNavTab.entries.filter { showDevTab || !it.devOnly }
    }
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp
        val showRail = useNavigationRail && !hideNavigationChrome
        val showBottomPill = !useNavigationRail && !hideNavigationChrome
        val bottomPadding = if (showBottomPill) FLOATING_PILL_LIST_BOTTOM_PADDING else 0.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (showRail) {
                AppNavigationRail(
                    selectedTab = selectedTab,
                    onSelectTab = onSelectTab,
                    visibleTabs = visibleTabs,
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                content(useNavigationRail, bottomPadding)
                if (showBottomPill) {
                    FloatingPillNavigationBar(
                        selectedTab = selectedTab,
                        onSelectTab = onSelectTab,
                        visibleTabs = visibleTabs,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
    }
}

@Composable
fun FloatingPillNavigationBar(
    selectedTab: AppNavTab,
    onSelectTab: (AppNavTab) -> Unit,
    visibleTabs: List<AppNavTab> = AppNavTab.entries.filter { !it.devOnly },
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalSemanticColors.current
    val outerHorizontalPadding = if (visibleTabs.size >= 5) 14.dp else 24.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 6.dp)
            .padding(horizontal = outerHorizontalPadding, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = semanticColors.floatingPillBackground,
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
            ),
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .shadow(
                    elevation = 16.dp,
                    shape = CircleShape,
                    spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                    ambientColor = Color.Black.copy(alpha = 0.35f),
                )
                .testTag("floating_pill_navigation_bar"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                visibleTabs.forEach { tab ->
                    FloatingPillNavItem(
                        tab = tab,
                        isSelected = selectedTab == tab,
                        onClick = { onSelectTab(tab) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingPillNavItem(
    tab: AppNavTab,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val label = stringResource(tab.labelRes)
    val iconScaleState = animateFloatAsState(
        targetValue = if (isSelected) 1.15f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "floating_pill_icon_scale_${tab.routeKey}",
    )
    val iconColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
        },
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "floating_pill_icon_color_${tab.routeKey}",
    )
    val activeBackgroundColorState = animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "floating_pill_item_bg_${tab.routeKey}",
    )
    val dotProgressState = animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "floating_pill_dot_progress_${tab.routeKey}",
    )
    val primaryDotColor = MaterialTheme.colorScheme.primary
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(CircleShape)
            .drawBehind {
                val bg = activeBackgroundColorState.value
                if (bg.alpha > 0f) {
                    drawCircle(color = bg)
                }
            }
            .semantics {
                contentDescription = label
                selected = isSelected
            }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = 26.dp),
                role = Role.Tab,
                onClick = onClick,
            )
            .testTag("nav_pill_item_${tab.routeKey}"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier
                    .size(if (tab.devOnly) 20.dp else 24.dp)
                    .graphicsLayer {
                        val scale = iconScaleState.value
                        scaleX = scale
                        scaleY = scale
                    },
            )
            if (tab.devOnly) {
                Text(
                    text = label,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = iconColor,
                    maxLines = 1,
                    lineHeight = 9.sp,
                )
            } else {
                Spacer(modifier = Modifier.height(3.dp))
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .graphicsLayer {
                            val progress = dotProgressState.value.coerceIn(0f, 1.35f)
                            scaleX = progress
                            scaleY = progress
                            alpha = progress.coerceIn(0f, 1f)
                        }
                        .background(
                            color = primaryDotColor,
                            shape = CircleShape,
                        )
                        .testTag("nav_pill_dot_${tab.routeKey}"),
                )
            }
        }
    }
}

@Composable
fun SmoothTabTransitionHost(
    selectedTab: AppNavTab,
    modifier: Modifier = Modifier,
    registrosContent: @Composable () -> Unit,
    caixasContent: (@Composable () -> Unit)? = null,
    rotulosContent: (@Composable () -> Unit)? = null,
    insumosContent: (@Composable () -> Unit)? = null,
    devContent: (@Composable () -> Unit)? = null,
    placeholderContent: @Composable (AppNavTab) -> Unit,
) {
    var currentTab by remember { mutableStateOf(selectedTab) }
    var exitingTab by remember { mutableStateOf<AppNavTab?>(null) }
    var direction by remember { mutableFloatStateOf(1f) }
    var exitingStartAlpha by remember { mutableFloatStateOf(1f) }
    val transitionProgress = remember { Animatable(1f) }
    val slideDistancePx = with(LocalDensity.current) { 24.dp.toPx() }

    LaunchedEffect(selectedTab) {
        if (selectedTab != currentTab) {
            val oldTab = currentTab
            direction = if (selectedTab.ordinal >= oldTab.ordinal) 1f else -1f
            exitingStartAlpha = transitionProgress.value.coerceIn(0.15f, 1f)
            exitingTab = oldTab
            currentTab = selectedTab
            transitionProgress.snapTo(0f)
            transitionProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 220,
                    easing = FastOutSlowInEasing,
                ),
            )
            exitingTab = null
        }
    }

    val isRegistrosVisible = currentTab == AppNavTab.REGISTROS || exitingTab == AppNavTab.REGISTROS
    val hasDedicatedCaixas = caixasContent != null
    val isCaixasVisible = hasDedicatedCaixas &&
        (currentTab == AppNavTab.CAIXAS || exitingTab == AppNavTab.CAIXAS)
    val hasDedicatedRotulos = rotulosContent != null
    val isRotulosVisible = hasDedicatedRotulos &&
        (currentTab == AppNavTab.ROTULOS || exitingTab == AppNavTab.ROTULOS)
    val hasDedicatedInsumos = insumosContent != null
    val isInsumosVisible = hasDedicatedInsumos &&
        (currentTab == AppNavTab.INSUMOS || exitingTab == AppNavTab.INSUMOS)
    val hasDedicatedDev = devContent != null
    val isDevVisible = hasDedicatedDev &&
        (currentTab == AppNavTab.DEV || exitingTab == AppNavTab.DEV)

    fun Modifier.tabTransitionGraphics(tab: AppNavTab): Modifier = this.graphicsLayer {
        when {
            currentTab == tab -> {
                val p = transitionProgress.value
                alpha = p
                translationX = slideDistancePx * (1f - p) * direction
            }

            exitingTab == tab -> {
                val p = transitionProgress.value
                alpha = (exitingStartAlpha * (1f - p * 1.15f)).coerceIn(0f, 1f)
                translationX = -slideDistancePx * p * direction
            }

            else -> {
                alpha = 0f
                translationX = 0f
            }
        }
    }

    fun isPlaceholderTab(tab: AppNavTab): Boolean =
        tab != AppNavTab.REGISTROS &&
            (!hasDedicatedCaixas || tab != AppNavTab.CAIXAS) &&
            (!hasDedicatedRotulos || tab != AppNavTab.ROTULOS) &&
            (!hasDedicatedInsumos || tab != AppNavTab.INSUMOS) &&
            (!hasDedicatedDev || tab != AppNavTab.DEV)

    Box(modifier = modifier.fillMaxSize()) {
        // Keep RegistrosListScreen mounted in memory so returning to it causes zero recomposition or scroll loss.
        KeepAliveTabSlot(
            visible = isRegistrosVisible,
            modifier = Modifier
                .fillMaxSize()
                .tabTransitionGraphics(AppNavTab.REGISTROS),
            content = registrosContent,
        )

        if (caixasContent != null) {
            KeepAliveTabSlot(
                visible = isCaixasVisible,
                modifier = Modifier
                    .fillMaxSize()
                    .tabTransitionGraphics(AppNavTab.CAIXAS),
                content = caixasContent,
            )
        }

        if (rotulosContent != null) {
            KeepAliveTabSlot(
                visible = isRotulosVisible,
                modifier = Modifier
                    .fillMaxSize()
                    .tabTransitionGraphics(AppNavTab.ROTULOS),
                content = rotulosContent,
            )
        }

        if (insumosContent != null) {
            KeepAliveTabSlot(
                visible = isInsumosVisible,
                modifier = Modifier
                    .fillMaxSize()
                    .tabTransitionGraphics(AppNavTab.INSUMOS),
                content = insumosContent,
            )
        }

        if (devContent != null) {
            KeepAliveTabSlot(
                visible = isDevVisible,
                modifier = Modifier
                    .fillMaxSize()
                    .tabTransitionGraphics(AppNavTab.DEV),
                content = devContent,
            )
        }

        val exitingPlaceholder = exitingTab?.takeIf(::isPlaceholderTab)
        if (exitingPlaceholder != null) {
            key(exitingPlaceholder) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = transitionProgress.value
                            alpha = (exitingStartAlpha * (1f - p * 1.15f)).coerceIn(0f, 1f)
                            translationX = -slideDistancePx * p * direction
                        },
                ) {
                    placeholderContent(exitingPlaceholder)
                }
            }
        }

        val currentPlaceholder = currentTab.takeIf(::isPlaceholderTab)
        if (currentPlaceholder != null) {
            key(currentPlaceholder) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = transitionProgress.value
                            alpha = p
                            translationX = slideDistancePx * (1f - p) * direction
                        },
                ) {
                    placeholderContent(currentPlaceholder)
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun KeepAliveTabSlot(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val visibilitySemanticsModifier = if (visible) {
        modifier
    } else {
        modifier.semantics { invisibleToUser() }
    }
    Layout(
        content = content,
        modifier = visibilitySemanticsModifier,
    ) { measurables, constraints ->
        val width = constraints.constrainWidth(constraints.maxWidth)
        val height = constraints.constrainHeight(constraints.maxHeight)
        if (!visible) {
            layout(width, height) {}
        } else {
            val placeables = measurables.map { it.measure(constraints) }
            layout(width, height) {
                placeables.forEach { it.placeRelative(0, 0) }
            }
        }
    }
}

@Composable
private fun AppNavigationRail(
    selectedTab: AppNavTab,
    onSelectTab: (AppNavTab) -> Unit,
    visibleTabs: List<AppNavTab> = AppNavTab.entries.filter { !it.devOnly },
) {
    val semanticColors = LocalSemanticColors.current

    NavigationRail(
        containerColor = semanticColors.floatingPillBackground,
        contentColor = MaterialTheme.colorScheme.onSurface,
        windowInsets = WindowInsets.safeDrawing.only(
            WindowInsetsSides.Vertical + WindowInsetsSides.Start
        ),
        modifier = Modifier.testTag("adaptive_navigation_rail"),
    ) {
        Spacer(modifier = Modifier.weight(1f))
        visibleTabs.forEach { tab ->
            val isSelected = selectedTab == tab
            val label = stringResource(tab.labelRes)
            NavigationRailItem(
                selected = isSelected,
                onClick = { onSelectTab(tab) },
                icon = {
                    Icon(
                        imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = label,
                        modifier = Modifier.size(24.dp),
                    )
                },
                label = {
                    Text(
                        text = label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                alwaysShowLabel = true,
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                modifier = Modifier.testTag("nav_rail_item_${tab.routeKey}"),
            )
        }
        Spacer(modifier = Modifier.weight(1f))
    }
}
