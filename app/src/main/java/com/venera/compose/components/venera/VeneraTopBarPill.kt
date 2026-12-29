package com.venera.compose.components.venera

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import com.venera.compose.ui.tokens.LocalVeneraDarkTheme
import com.venera.compose.ui.tokens.VeneraGlassColors
import com.venera.compose.ui.tokens.VeneraTokens
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurColors
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.textureBlur
import kotlin.math.abs
import kotlin.math.tanh

/**
 * 顶栏按钮能不能磨砂。
 *
 * 两个"不能"各挡一条，任一不满足都必须走**可见的**回落底，而不是什么都不画：
 * ① 没有采样层（这一屏没接 `rememberTopBarBackdrop()`，或它在 Dialog 窗口里）；
 * ② 平台不支持 RuntimeShader。
 * 少了任何一条判据，症状都是"顶栏按钮的底板整个没了"——那不是磨砂淡一点，是掉档。
 */
fun veneraPillFrosted(backdropPresent: Boolean, shaderSupported: Boolean): Boolean =
    backdropPresent && shaderSupported

/**
 * 顶栏玻璃圆钮（规范 6.2 / 6.3 / 6.5 / 7.3）：
 * - 尺寸：48dp 圆钮（[VeneraIconButtonTouchSize]），图标落在形变层之内随容器一起拉伸回弹；
 * - 可采样态（`frosted == true`）：实时采样内容 backdrop，支持原地拖拽方向性形变 + 4dp 橡皮筋微移 + 弹簧回弹；
 * - 采样不可达态（`frosted == false`）：非采样磨砂底 + 高光描边 + 柔和投影，按压走规范 6.2 的 0.88 均匀缩放与高光增强。
 */
@Composable
fun VeneraTopBarPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val tokens = VeneraTokens
    val isDark = LocalVeneraDarkTheme.current
    val backdrop = LocalTopBarBackdrop.current
    val frosted = veneraPillFrosted(backdrop != null, isRuntimeShaderSupported())
    val circle = RoundedCornerShape(percent = 50)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val maxShiftPx = with(density) { tokens.spacing.rubberBandMaxOffset.toPx() }

    // 采样区内的液态玻璃钮：原地拖拽方向性形变（不消费事件，不与 clickable / 列表滚动打架）
    val dragOffsetX = remember { Animatable(0f) }
    val dragOffsetY = remember { Animatable(0f) }
    val stretchX = remember { Animatable(1f) }
    val stretchY = remember { Animatable(1f) }

    // 采样区外非采样磨砂钮：规范 6.2/6.5 均匀按压缩放 0.88（spring ζ0.55 / k500）
    val fallbackPressScale by animateFloatAsState(
        targetValue = if (pressed && !frosted) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
        label = "TopBarPillFallbackScale",
    )
    val frostedPressBloom by animateFloatAsState(
        targetValue = if (pressed && frosted) 1.05f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 420f),
        label = "TopBarPillBloom",
    )

    val rimBrush = remember(isDark, pressed) {
        val boost = if (pressed) 1.25f else 1f
        Brush.linearGradient(
            colors = listOf(
                VeneraGlassColors.RimLightTopLeft.copy(
                    alpha = ((if (isDark) 0.42f else 0.65f) * boost).coerceAtMost(0.95f),
                ),
                if (isDark) VeneraGlassColors.ContourDark else VeneraGlassColors.ContourLight,
            ),
        )
    }

    val dragDeformModifier = if (frosted && enabled) {
        Modifier.pointerInput(maxShiftPx) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var accX = 0f
                var accY = 0f
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    val dx = change.position.x - change.previousPosition.x
                    val dy = change.position.y - change.previousPosition.y
                    accX += dx
                    accY += dy
                    val tx = maxShiftPx * tanh((accX / (maxShiftPx * 4f)).toDouble()).toFloat()
                    val ty = maxShiftPx * tanh((accY / (maxShiftPx * 4f)).toDouble()).toFloat()
                    val magX = (abs(accX) / (maxShiftPx * 6f)).coerceIn(0f, 0.14f)
                    val magY = (abs(accY) / (maxShiftPx * 6f)).coerceIn(0f, 0.14f)
                    val sx = (1f + magX - magY * 0.45f).coerceIn(0.88f, 1.16f)
                    val sy = (1f + magY - magX * 0.45f).coerceIn(0.88f, 1.16f)
                    scope.launch {
                        dragOffsetX.snapTo(tx)
                        dragOffsetY.snapTo(ty)
                        stretchX.snapTo(sx)
                        stretchY.snapTo(sy)
                    }
                }
                val rebound = spring<Float>(dampingRatio = 0.55f, stiffness = 400f)
                scope.launch { dragOffsetX.animateTo(0f, rebound) }
                scope.launch { dragOffsetY.animateTo(0f, rebound) }
                scope.launch { stretchX.animateTo(1f, rebound) }
                scope.launch { stretchY.animateTo(1f, rebound) }
            }
        }
    } else {
        Modifier
    }

    // 规范 6.5：玻璃按钮内的图标落在形变层之内，随容器一起拉伸、回弹。
    Box(
        modifier = modifier
            .size(VeneraIconButtonTouchSize)
            .then(dragDeformModifier)
            .graphicsLayer {
                if (frosted) {
                    translationX = dragOffsetX.value
                    translationY = dragOffsetY.value
                    scaleX = stretchX.value * frostedPressBloom
                    scaleY = stretchY.value * frostedPressBloom
                } else {
                    scaleX = fallbackPressScale
                    scaleY = fallbackPressScale
                }
            }
            .shadow(tokens.spacing.floatingShadowElevation / 2, circle)
            .clip(circle)
            .then(
                if (frosted) {
                    Modifier.textureBlur(
                        backdrop = backdrop!!,
                        shape = circle,
                        blurRadius = BlurDefaults.BlurRadius,
                        colors = BlurColors(
                            blendColors = listOf(
                                BlendColorEntry(color = tokens.color.surface.copy(alpha = GlassTintAlpha)),
                            ),
                        ),
                    )
                } else {
                    // 非采样磨砂底（规范 6.2：明确与采样态分工，配高光描边 + 外投影）
                    Modifier.background(
                        tokens.color.surfaceContainerHigh.copy(alpha = if (isDark) 0.86f else 0.90f),
                    )
                },
            )
            .border(tokens.spacing.hairline, rimBrush, circle)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
        content = content,
    )
}
