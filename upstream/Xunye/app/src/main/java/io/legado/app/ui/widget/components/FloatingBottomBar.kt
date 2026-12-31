// Portions of this file are derived from weishu/KernelSU
// (https://github.com/tiann/KernelSU)
// Copyright (C) KernelSU contributors
// Licensed under GPL-3.0
package io.legado.app.ui.widget.components

import io.legado.app.ui.widget.components.icon.SymbolIcon
import io.legado.app.ui.widget.components.icon.Symbols
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import io.legado.app.R
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.capsule.ContinuousCapsule
import io.legado.app.domain.model.settings.customColors
import io.legado.app.ui.animation.DampedDragAnimation
import io.legado.app.ui.animation.InteractiveHighlight
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.theme.LocalAppUiConfiguration
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

private val LocalFloatingBottomBarTabInteractive = staticCompositionLocalOf { true }

/** SPEC-038: the web toolbar only highlights the button under the finger. */
private val LocalFloatingBottomBarPressOnly = staticCompositionLocalOf { false }

private val LocalFloatingBottomBarSelectedTint = staticCompositionLocalOf { Color.Unspecified }

// The web toolbar has press-only buttons and keeps its configured blur.
internal fun floatingBarBlurRadius(persistentSelection: Boolean, configuredRadius: Int): Dp =
    if (persistentSelection) 0.dp else configuredRadius.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RowScope.FloatingBottomBarItem(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val selectedTint = LocalFloatingBottomBarSelectedTint.current
    val selectionFilter = remember(selected, selectedTint) {
        if (selected && selectedTint != Color.Unspecified) ColorFilter.tint(selectedTint) else null
    }
    val interactive = enabled && LocalFloatingBottomBarTabInteractive.current
    val pressOnly = LocalFloatingBottomBarPressOnly.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val isInLightTheme = !LegadoTheme.isDark
    val pressTint = if (isInLightTheme) {
        Color.Black.copy(alpha = 0.1f)
    } else {
        Color.White.copy(alpha = 0.1f)
    }
    Column(
        modifier
            .clip(ContinuousCapsule)
            .then(
                if (pressOnly && pressed) {
                    Modifier.background(pressTint, ContinuousCapsule)
                } else {
                    Modifier
                }
            )
            // 背景采样副本与隐藏的导航项不能保留触摸节点，alpha=0 不会取消命中。
            .then(
                if (interactive) {
                    if (onLongClick != null) {
                        Modifier.combinedClickable(
                            interactionSource = if (pressOnly) interactionSource else null,
                            indication = null,
                            role = Role.Tab,
                            onClick = onClick,
                            onLongClick = onLongClick,
                        )
                    } else {
                        Modifier.clickable(
                            interactionSource = if (pressOnly) interactionSource else null,
                            indication = null,
                            role = Role.Tab,
                            onClick = onClick,
                        )
                    }
                } else Modifier
            )
            .fillMaxHeight()
            .weight(1f)
            .graphicsLayer {
                val pressScale = if (pressOnly && pressed) 0.92f else 1f
                scaleX = pressScale
                scaleY = pressScale
                colorFilter = selectionFilter
            },
        verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content
    )
}

@Composable
fun FloatingBottomBar(
    modifier: Modifier = Modifier,
    selectedIndex: () -> Int,
    onSelected: (index: Int) -> Unit,
    onReselected: (index: Int) -> Unit = {},
    backdrop: Backdrop,
    tabsCount: Int,
    isBlurEnabled: Boolean = true,
    hasCustomIcons: Boolean = false,
    compactProgress: Float = 0f,
    expandedWidth: Dp? = null,
    onRestoreNavigation: () -> Unit = {},
    enableDragSwitch: Boolean = true,
    /** When false (browser chrome): no sticky selected tab; press feedback only. */
    persistentSelection: Boolean = true,
    /** Outer capsule / row height. Main shell 64dp; web chrome 48dp (SPEC-103). */
    barHeight: Dp = 64.dp,
    /** Sticky selection height. Main shell 56dp (SPEC-103). */
    indicatorHeight: Dp = 56.dp,
    content: @Composable RowScope.() -> Unit
) {
    val navigationAlpha = (1f - compactProgress * 3f).coerceIn(0f, 1f)
    val menuAlpha = ((compactProgress - 0.35f) / 0.65f).coerceIn(0f, 1f)
    val isInLightTheme = !LegadoTheme.isDark
    val themeSettings = LocalAppUiConfiguration.current.theme
    val customColors = themeSettings.customColors(LegadoTheme.isDark)
    val hasCustomColors = themeSettings.appTheme == "12" &&
        themeSettings.enableDeepPersonalization
    val accentColor = if (hasCustomColors && customColors.primary != 0) {
        Color(customColors.primary)
    } else {
        LegadoTheme.colorScheme.primary
    }
    // SPEC-056: global chrome surface style overrides legacy isBlurEnabled when set.
    val chromeStyle = io.legado.app.ui.theme.ChromeSurfaceStylePolicy.resolve(
        themeSettings.chromeSurfaceStyle,
    )
    val liquidRequested = isBlurEnabled &&
        chromeStyle == io.legado.app.ui.theme.ChromeSurfaceStyle.LiquidGlass &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    // SPEC-148: defer the shaders, keeping the same single foreground from the first frame.
    val liquidActive = liquidRequested && io.legado.app.ui.theme.GlassReadiness.ready
    val surfaceAlpha = when (chromeStyle) {
        io.legado.app.ui.theme.ChromeSurfaceStyle.LiquidGlass ->
            if (liquidActive) themeSettings.bottomBarBlurAlpha / 100f else 0.42f
        io.legado.app.ui.theme.ChromeSurfaceStyle.Translucent -> 0.42f
        io.legado.app.ui.theme.ChromeSurfaceStyle.Filled -> 1f
    }
    val containerColor = if (hasCustomColors && customColors.secondary != 0) {
        Color(customColors.secondary).copy(alpha = surfaceAlpha)
    } else {
        // SPEC-215 A: browser chrome — match top bar surface (was surfaceContainer, too dark).
        LegadoTheme.colorScheme.surface.copy(alpha = surfaceAlpha)
    }

    val glassNavigation = liquidRequested && persistentSelection
    val blurRadius = floatingBarBlurRadius(persistentSelection, themeSettings.bottomBarBlurRadius)
    // The filled style keeps its existing tinted selection layer.
    val tabsBackdrop = if (persistentSelection && !glassNavigation) rememberLayerBackdrop() else null
    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val animationScope = rememberCoroutineScope()

    var tabWidthPx by remember { mutableFloatStateOf(0f) }
    var totalWidthPx by remember { mutableFloatStateOf(0f) }

    val offsetAnimation = remember { Animatable(0f) }
    val panelOffset by remember(density) {
        derivedStateOf {
            if (totalWidthPx == 0f) {
                0f
            } else {
                val fraction = (offsetAnimation.value / totalWidthPx).fastCoerceIn(-1f, 1f)
                with(density) {
                    4f.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }
    }

    var currentIndex by remember { mutableIntStateOf(selectedIndex()) }

    class DampedDragAnimationHolder {
        var instance: DampedDragAnimation? = null
    }

    val holder = remember { DampedDragAnimationHolder() }

    val dampedDragAnimation = remember(animationScope, tabsCount, density, isLtr) {
        DampedDragAnimation(
            animationScope = animationScope,
            initialValue = selectedIndex().toFloat(),
            valueRange = 0f..(tabsCount - 1).toFloat(),
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = 78f / 56f,
            canDrag = { offset ->
                val anim = holder.instance ?: return@DampedDragAnimation true
                if (tabWidthPx == 0f) return@DampedDragAnimation false

                val currentValue = anim.value
                val indicatorX = currentValue * tabWidthPx
                val padding = with(density) { 4.dp.toPx() }
                val globalTouchX = if (isLtr) {
                    val touchX = indicatorX + offset.x
                    padding + touchX
                } else {
                    totalWidthPx - padding - tabWidthPx - indicatorX + offset.x
                }
                globalTouchX in 0f..totalWidthPx
            },
            onDragStarted = {},
            onDragStopped = {
                val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                currentIndex = targetIndex
                animateToValue(targetIndex.toFloat())
                if (targetIndex != selectedIndex()) {
                    onSelected(targetIndex)
                } else {
                    onReselected(targetIndex)
                }
                animationScope.launch {
                    offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                }
            },
            onDrag = { _, dragAmount ->
                if (tabWidthPx > 0f) {
                    updateValue(
                        (targetValue + dragAmount.x / tabWidthPx * if (isLtr) 1f else -1f)
                            .fastCoerceIn(0f, (tabsCount - 1).toFloat())
                    )
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                }
            }
        ).also { holder.instance = it }
    }

    LaunchedEffect(selectedIndex, dampedDragAnimation) {
        snapshotFlow { selectedIndex() }.collectLatest { index ->
            currentIndex = index
            dampedDragAnimation.animateToValue(index.toFloat())
        }
    }

    val interactiveHighlight =
        if (liquidActive) {
            remember(animationScope, tabWidthPx) {
                InteractiveHighlight(
                    animationScope = animationScope,
                    position = { size, _ ->
                        Offset(
                            if (isLtr) {
                                (dampedDragAnimation.value + 0.5f) * tabWidthPx + panelOffset
                            } else {
                                size.width - (dampedDragAnimation.value + 0.5f) * tabWidthPx + panelOffset
                            },
                            size.height / 2f
                        )
                    }
                )
            }
        } else {
            null
        }

    CompositionLocalProvider(
        LocalFloatingBottomBarPressOnly provides !persistentSelection,
        LocalFloatingBottomBarSelectedTint provides
            if (glassNavigation && !hasCustomIcons) accentColor else Color.Unspecified,
    ) {
        Box(
            modifier = modifier.width(IntrinsicSize.Min),
            contentAlignment = Alignment.CenterStart
        ) {
            val compactClip = if (compactProgress > 0f) Modifier.clip(ContinuousCapsule) else Modifier
            val barPosition = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = panelOffset }
            val barSurface = Modifier
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { ContinuousCapsule },
                    effects = {
                        if (liquidActive) {
                            vibrancy()
                            if (blurRadius > 0.dp) blur(blurRadius.toPx())
                            lens(
                                themeSettings.bottomBarLensRadius.dp.toPx(),
                                themeSettings.bottomBarLensRadius.dp.toPx()
                            )
                        }
                    },
                    highlight = {
                        Highlight.Default.copy(alpha = if (liquidActive) 1f else 0f)
                    },
                    shadow = {
                        Shadow.Default.copy(
                            color = Color.Black.copy(if (isInLightTheme) 0.1f else 0.2f)
                        )
                    },
                    layerBlock = {
                        if (liquidActive) {
                            val progress = dampedDragAnimation.pressProgress
                            val scale = lerp(1f, 1f + 16f.dp.toPx() / size.width, progress)
                            scaleX = scale
                            scaleY = scale
                        }
                    },
                    onDrawSurface = { drawRect(containerColor) }
                )
                .then(
                    if (liquidActive && interactiveHighlight != null) {
                        interactiveHighlight.modifier
                    } else {
                        Modifier
                    }
                )

            val showIndicator = persistentSelection && tabWidthPx > 0f
            // Share the exact position between the glass below the icons and its touch target above.
            val indicatorPosition = Modifier
                .align(Alignment.CenterStart)
                .padding(horizontal = 4.dp)
                .graphicsLayer {
                    alpha = navigationAlpha
                    val offset = dampedDragAnimation.value * tabWidthPx
                    translationX = panelOffset + (if (isLtr) offset else -offset)
                }
            val indicatorSize = Modifier
                .height(indicatorHeight)
                .width(with(density) { tabWidthPx.toDp() })
            val indicatorSurface = if (showIndicator) {
                Modifier
                    .drawBackdrop(
                        backdrop = if (tabsBackdrop != null) {
                            rememberCombinedBackdrop(backdrop, tabsBackdrop)
                        } else {
                            backdrop
                        },
                        shape = { ContinuousCapsule },
                        effects = {
                            if (liquidActive) {
                                val progress = dampedDragAnimation.pressProgress
                                lens(10f.dp.toPx() * progress, 14f.dp.toPx() * progress, true)
                            }
                        },
                        highlight = {
                            Highlight.Default.copy(
                                alpha = if (liquidActive) {
                                    dampedDragAnimation.pressProgress
                                } else {
                                    0f
                                }
                            )
                        },
                        shadow = {
                            Shadow(alpha = if (liquidActive) dampedDragAnimation.pressProgress else 0f)
                        },
                        innerShadow = {
                            InnerShadow(
                                radius = 8f.dp * dampedDragAnimation.pressProgress,
                                alpha = if (liquidActive) dampedDragAnimation.pressProgress else 0f
                            )
                        },
                        layerBlock = {
                            if (liquidActive) {
                                scaleX = dampedDragAnimation.scaleX
                                scaleY = dampedDragAnimation.scaleY
                                val velocity = dampedDragAnimation.velocity / 10f
                                scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                                scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                            }
                        },
                        onDrawSurface = {
                            if (glassNavigation) drawRect(containerColor)
                            val progress =
                                if (liquidActive) dampedDragAnimation.pressProgress else 0f
                            drawRect(
                                color = if (isInLightTheme) {
                                    Color.Black.copy(0.1f)
                                } else {
                                    Color.White.copy(0.1f)
                                },
                                alpha = 1f - progress
                            )
                            drawRect(Color.Black.copy(alpha = 0.03f * progress))
                        }
                    )
            } else Modifier

            // Only the glass moves and refracts. Neither layer can sample the navigation content.
            if (glassNavigation) {
                Box(
                    barPosition.softwareGlassSurface(containerColor)
                        .then(barSurface).height(barHeight).then(compactClip)
                )
                if (showIndicator) {
                    Box(Modifier.matchParentSize().then(compactClip)) {
                        val selection = if (isInLightTheme) Color.Black else Color.White
                        Box(
                            indicatorPosition.softwareGlassSurface(selection.copy(alpha = 0.1f))
                                .then(indicatorSurface).then(indicatorSize)
                        )
                    }
                }
            }

            Box(
                barPosition
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .then(if (glassNavigation) Modifier else barSurface)
                    .height(barHeight)
                    .then(compactClip),
            ) {
                Row(
                    Modifier
                        .then(
                            if (expandedWidth != null) Modifier
                                .wrapContentWidth(
                                    Alignment.Start,
                                    unbounded = true
                                )
                                .requiredWidth(expandedWidth) else Modifier
                        )
                        .height(barHeight)
                        .onGloballyPositioned { coords ->
                            totalWidthPx = coords.size.width.toFloat()
                            tabWidthPx = (totalWidthPx - with(density) { 8.dp.toPx() }) / tabsCount
                        }
                        .graphicsLayer { alpha = navigationAlpha }
                        .then(if (compactProgress > 0f) Modifier.clearAndSetSemantics {} else Modifier)
                        .padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }

            if (tabsBackdrop != null) {
                CompositionLocalProvider(LocalFloatingBottomBarTabInteractive provides false) {
                    Row(
                        Modifier
                            .then(
                                if (expandedWidth != null) Modifier
                                    .wrapContentWidth(Alignment.Start, unbounded = true)
                                    .requiredWidth(expandedWidth) else Modifier
                            )
                            .clearAndSetSemantics {}
                            .alpha(0f)
                            .layerBackdrop(tabsBackdrop)
                            .graphicsLayer { translationX = panelOffset }
                            .drawBackdrop(
                                backdrop = backdrop,
                                shape = { ContinuousCapsule },
                                effects = {},
                                highlight = { Highlight.Default.copy(alpha = 0f) },
                                onDrawSurface = { drawRect(containerColor) }
                            )
                            .height(indicatorHeight)
                            .padding(horizontal = 4.dp)
                            .then(
                                if (hasCustomIcons) Modifier
                                else Modifier.graphicsLayer(colorFilter = ColorFilter.tint(accentColor))
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        content = content
                    )
                }
            }

            // Web chrome is press-only. The glass touch target draws no pixels of its own.
            if (showIndicator) {
                Box(Modifier.matchParentSize().then(compactClip)) {
                    Box(
                        indicatorPosition
                            .then(
                                if (compactProgress <= 0f && interactiveHighlight != null) {
                                    interactiveHighlight.gestureModifier
                                } else Modifier
                            )
                            .then(
                                if (compactProgress <= 0f && enableDragSwitch) {
                                    dampedDragAnimation.modifier
                                } else Modifier
                            )
                            .then(if (glassNavigation) Modifier else indicatorSurface)
                            .then(indicatorSize)
                    )
                }
            }
            // 菜单位于根容器最上层，背景采样与指示器不参与它的触摸命中。
            if (compactProgress > 0f) {
                IconButton(
                    onClick = onRestoreNavigation,
                    enabled = compactProgress > 0.35f,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(barHeight)
                        .graphicsLayer { alpha = menuAlpha },
                ) {
                    SymbolIcon(Symbols.Menu, stringResource(R.string.home_capsule_restore_navigation),
                        tint = LegadoTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

// Only for the two decorative layers behind navigation. Bitmap canvases cannot draw
// the AGSL highlights. The icons, labels and gesture targets are separate siblings.
private fun Modifier.softwareGlassSurface(tint: Color): Modifier = drawWithContent {
    if (drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
        drawContent()
    } else {
        drawOutline(ContinuousCapsule.createOutline(size, layoutDirection, this), tint)
    }
}
