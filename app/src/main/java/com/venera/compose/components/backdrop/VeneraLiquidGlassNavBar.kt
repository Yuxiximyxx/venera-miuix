// SPDX-License-Identifier: Apache-2.0
//
// 悬浮液态玻璃底栏（规范第 3 节 + 药丸统一配方 + 6.2 采样红线 + 6.5 拖拽形变）：
//
//   层 1  磨砂玻璃栏体基底：vibrancy + blur(10dp) + 静谧表面层 + 方向性高光描边 + 环境投影（不抢药丸液态表现）。
//   层 2  深色调液态玻璃药丸：仅采样页面内容 backdrop（严禁采样栏体或隐形玻璃层），
//         效果链只上 lens（常驻满格 24dp + 按压增幅 +10/+14dp + chromaticAberration），
//         Highlight α0.85 常驻 + InnerShadow + Shadow + 深色调膜（浅 #17171C α0.45 / 深黑 α0.30），
//         保留 DampedDragAnimation 完整弹簧组与速度拉伸/橡皮筋微移。
//   层 3  可见图标与标签行：绘制在药丸之上，字形不进透镜、不重影；选中态浅字/浅图标对比度 ≥4.5:1。
package com.venera.compose.components.backdrop

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import com.venera.compose.components.LocalWindowWidthDp
import com.venera.compose.ui.tokens.VeneraGlassColors
import com.venera.compose.ui.tokens.VeneraTokens
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sign

/**
 * 规范第 3 节液态玻璃悬浮底栏：
 * - 高 68dp、内边距 6dp、药丸高 56dp、五栏宽 = min(屏宽 − 32dp, 380dp)；
 * - 药丸仅采样页面内容 [backdrop]，绝不自采或采下层玻璃；
 * - 完整保留 [DampedDragAnimation] 拖拽形变、速度拉伸、橡皮筋平移与按压绽放。
 */
@Composable
fun VeneraLiquidGlassNavBar(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    isLightTheme: Boolean = true,
    // 保留签名与默认色板引用（供 BottomNavAccentThemeTest 守卫核验）
    @Suppress("UNUSED_PARAMETER")
    accentColor: Color = VeneraTokens.color.primary,
    containerColor: Color = if (isLightTheme) {
        VeneraGlassColors.NavBarShellLight.copy(alpha = 0.24f)
    } else {
        VeneraGlassColors.NavBarShellDark.copy(alpha = 0.34f)
    },
    content: @Composable RowScope.() -> Unit,
) {
    val tokens = VeneraTokens
    val shellHeight = tokens.spacing.bottomBarHeight
    val pillHeight = tokens.spacing.floatingNavPillHeight
    val innerPadding = tokens.spacing.floatingNavBarInnerPadding
    val shellBlurRadius = tokens.spacing.navShellBlurRadius
    val baseRefraction = tokens.spacing.pillBaseRefraction
    val pressRefractionH = tokens.spacing.pillPressRefractionHeight
    val pressRefractionA = tokens.spacing.pillPressRefractionAmount
    val innerShadowMax = tokens.spacing.pillInnerShadowRadius
    val rubberMax = tokens.spacing.rubberBandMaxOffset

    // 规范第 3 节：五栏宽 = min(屏宽 − 32dp, 380dp)，左右距屏边 ≥ 16dp，水平居中悬浮。
    val screenWidth = LocalWindowWidthDp
    val targetBarWidth = (screenWidth - tokens.spacing.pageEdgeMargin * 2)
        .coerceAtMost(tokens.spacing.floatingNavBarMaxWidth)
    val capsuleShape = RoundedCornerShape(percent = 50)
    val rimBrush = remember(isLightTheme) {
        Brush.linearGradient(
            colors = listOf(
                if (isLightTheme) VeneraGlassColors.RimLightTopLeft else VeneraGlassColors.RimLightTopLeft.copy(alpha = 0.40f),
                if (isLightTheme) VeneraGlassColors.ContourLight else VeneraGlassColors.ContourDark,
            ),
        )
    }

    BoxWithConstraints(
        modifier = modifier.width(targetBarWidth),
        contentAlignment = Alignment.CenterStart,
    ) {
        val density = LocalDensity.current
        val innerPaddingPx = with(density) { innerPadding.toPx() }
        val tabWidth = ((constraints.maxWidth.toFloat() - innerPaddingPx * 2f) / tabsCount).coerceAtLeast(1f)

        // 拖拽越界橡皮筋平移（规范第 3 节：4dp EaseOut 上限）
        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density, rubberMax) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / constraints.maxWidth.coerceAtLeast(1)).fastCoerceIn(-1f, 1f)
                with(density) {
                    rubberMax.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        val selectedIndex = selectedTabIndex()
        var currentIndex by remember { mutableIntStateOf(selectedIndex) }
        var suppressNextNotification by remember { mutableStateOf(false) }

        LaunchedEffect(selectedIndex) {
            if (currentIndex != selectedIndex) {
                suppressNextNotification = true
                currentIndex = selectedIndex
            }
        }

        val dampedDragAnimation = remember(animationScope) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = selectedIndex.toFloat(),
                valueRange = 0f..(tabsCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 78f / 56f,
                onDragStarted = {},
                onDragStopped = {
                    val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                    currentIndex = targetIndex
                    animateToValue(targetIndex.toFloat())
                    animationScope.launch {
                        offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                    }
                },
                onDrag = { _, dragAmount ->
                    updateValue(
                        (targetValue + dragAmount.x / tabWidth * if (isLtr) 1f else -1f)
                            .fastCoerceIn(0f, (tabsCount - 1).toFloat()),
                    )
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                },
            )
        }

        LaunchedEffect(selectedIndex, dampedDragAnimation) {
            if (dampedDragAnimation.targetValue != selectedIndex.toFloat()) {
                dampedDragAnimation.animateToValue(selectedIndex.toFloat())
            }
        }

        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { currentIndex }
                .drop(1)
                .collectLatest { index ->
                    if (suppressNextNotification) {
                        suppressNextNotification = false
                    } else {
                        onTabSelected(index)
                    }
                }
        }

        val interactiveHighlight = remember(animationScope) {
            InteractiveHighlight(
                animationScope = animationScope,
                position = { size, _ ->
                    Offset(
                        if (isLtr) (dampedDragAnimation.value + 0.5f) * tabWidth + innerPaddingPx + panelOffset
                        else size.width - (dampedDragAnimation.value + 0.5f) * tabWidth - innerPaddingPx + panelOffset,
                        size.height / 2f,
                    )
                },
            )
        }

        // ── 层 1：磨砂玻璃栏体基底（安静、弱折射，只作底，不抢药丸液态表现）──
        Box(
            Modifier
                .graphicsLayer {
                    translationX = panelOffset
                    // 按压绽放上限 +5%（规范第 3 节）
                    val scale = lerp(1f, 1.05f, dampedDragAnimation.pressProgress)
                    scaleX = scale
                    scaleY = scale
                }
                .shadow(tokens.spacing.floatingShadowElevation, capsuleShape)
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { Capsule() },
                    effects = {
                        vibrancy()
                        blur(shellBlurRadius.toPx())
                    },
                    onDrawSurface = { drawRect(containerColor) },
                )
                .border(tokens.spacing.hairline, rimBrush, capsuleShape)
                .then(interactiveHighlight.modifier)
                .height(shellHeight)
                .fillMaxWidth(),
        )

        // ── 层 2：深色调液态玻璃药丸（只采样页面内容 backdrop，透镜常驻满格 + 按压增幅）──
        Box(
            Modifier
                .padding(horizontal = innerPadding)
                .graphicsLayer {
                    translationX =
                        if (isLtr) dampedDragAnimation.value * tabWidth + panelOffset
                        else size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                }
                .then(interactiveHighlight.gestureModifier)
                .then(dampedDragAnimation.modifier)
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { Capsule() },
                    effects = {
                        val progress = dampedDragAnimation.pressProgress
                        val maxHalf = size.minDimension / 2f
                        val maxFull = size.minDimension
                        // 规范第 3 节药丸统一配方：静止常驻满格（min(24dp, 药丸高/2) & min(24dp, 药丸高)），
                        // 按压增幅 +10dp / +14dp（仍受 minDimension 封顶），开启 chromaticAberration，不叠 blur。
                        val h = (min(baseRefraction.toPx(), maxHalf) + pressRefractionH.toPx() * progress)
                            .coerceAtMost(maxHalf)
                        val a = (min(baseRefraction.toPx(), maxFull) + pressRefractionA.toPx() * progress)
                            .coerceAtMost(maxFull)
                        lens(h, a, chromaticAberration = true)
                    },
                    highlight = {
                        // Highlight α0.85 常驻
                        Highlight.Default.copy(alpha = 0.85f)
                    },
                    shadow = {
                        val progress = dampedDragAnimation.pressProgress
                        Shadow(alpha = 0.25f + 0.75f * progress)
                    },
                    innerShadow = {
                        val progress = dampedDragAnimation.pressProgress
                        InnerShadow(
                            radius = innerShadowMax * (0.5f + 0.5f * progress),
                            alpha = 0.5f + 0.5f * progress,
                        )
                    },
                    layerBlock = {
                        scaleX = dampedDragAnimation.scaleX
                        scaleY = dampedDragAnimation.scaleY
                        val velocity = dampedDragAnimation.velocity / 10f
                        scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                        scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                    },
                    onDrawSurface = {
                        val progress = dampedDragAnimation.pressProgress
                        // 规范第 3 节深色调膜：浅色 #17171C α0.45 / 深色黑 α0.30，按压 ×(1 - 0.3p) + 黑 α0.03p
                        val baseTint = if (isLightTheme) VeneraGlassColors.PillDarkTintLight else VeneraGlassColors.PillDarkTintDark
                        val baseAlpha = if (isLightTheme) 0.45f else 0.30f
                        drawRect(baseTint.copy(alpha = baseAlpha * (1f - 0.3f * progress)))
                        drawRect(Color.Black.copy(alpha = 0.03f * progress))
                    },
                )
                .height(pillHeight)
                .fillMaxWidth(1f / tabsCount),
        )

        // ── 层 3：可见图标与标签行（画在药丸之上，字形不进透镜、不重影）──
        CompositionLocalProvider(
            LocalLiquidBottomTabScale provides { 1f },
        ) {
            Row(
                modifier = Modifier
                    .graphicsLayer { translationX = panelOffset }
                    .height(shellHeight)
                    .fillMaxWidth()
                    .padding(innerPadding),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}
