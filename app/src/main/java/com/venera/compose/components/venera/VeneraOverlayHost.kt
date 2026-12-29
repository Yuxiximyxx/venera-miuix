package com.venera.compose.components.venera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import com.venera.compose.ui.tokens.LocalBottomOverlayOffset
import com.venera.compose.ui.tokens.LocalVeneraDarkTheme
import com.venera.compose.ui.tokens.VeneraGlassColors
import com.venera.compose.ui.tokens.VeneraTokens
import com.venera.compose.ui.tokens.veneraGlassEnabled
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.highlight.Highlight
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.textureEffect

/**
 * 全局浮层互斥状态（规范 6.1 / 6.10）：
 * 弹窗在场时通知底栏与其它采样玻璃浮层隐藏，保证同屏玻璃不超过两层且弹窗是最上层。
 */
object VeneraOverlayState {
    private val activeModals = mutableIntStateOf(0)

    val hasActiveModal: Boolean
        get() = activeModals.intValue > 0

    fun acquireModal() {
        activeModals.intValue = activeModals.intValue + 1
    }

    fun releaseModal() {
        activeModals.intValue = (activeModals.intValue - 1).coerceAtLeast(0)
    }
}

/** 宿主窗口内弹窗槽位的单条配置；通过可变状态就地更新，保持内容子树组合身份稳定。 */
class VeneraModalEntry(val id: Long) {
    var title by mutableStateOf("")
    var onDismissRequest by mutableStateOf<() -> Unit>({})
    var confirmText by mutableStateOf<String?>(null)
    var onConfirm by mutableStateOf<(() -> Unit)?>(null)
    var confirmDestructive by mutableStateOf(false)
    var dismissText by mutableStateOf<String?>(null)
    var onDismiss by mutableStateOf<(() -> Unit)?>(null)
    var buttonsEnabled by mutableStateOf(true)
    var content by mutableStateOf<(@Composable () -> Unit)?>(null)
}

/**
 * 宿主窗口内的真液态玻璃弹窗宿主状态（规范第 5 / 6.1 / 6.2 节）。
 *
 * 挂在内容 `LayerBackdrop` 之外作为兄弟覆盖层渲染：
 * - 采样源仅包含内容层（绝不包含底栏与弹窗自身）；
 * - 压暗幕无动画直接出现/消失；
 * - 弹窗高度封顶屏高 75%，标题固定、正文区内滚动、底部按钮固定；
 * - 弹窗在场时通过 [VeneraOverlayState] 自动隐藏底栏等其它玻璃层。
 */
class VeneraModalHostState {
    private var nextId = 1L
    internal val entries = mutableStateListOf<VeneraModalEntry>()

    val hasEntries: Boolean
        get() = entries.isNotEmpty()

    fun createEntry(): VeneraModalEntry = VeneraModalEntry(nextId++)

    fun show(entry: VeneraModalEntry) {
        if (entries.none { it.id == entry.id }) {
            entries.add(entry)
        }
    }

    fun remove(entry: VeneraModalEntry) {
        entries.removeAll { it.id == entry.id }
    }

    fun dismissTop() {
        entries.lastOrNull()?.onDismissRequest?.invoke()
    }
}

val LocalVeneraModalHost = compositionLocalOf<VeneraModalHostState?> { null }

/**
 * 宿主窗口内真液态玻璃弹窗覆盖层。
 *
 * @param backdrop 仅录制页面内容层的 [LayerBackdrop]，位于本覆盖层的兄弟子树上，确保采样红线不被破坏。
 */
@Composable
fun VeneraModalHostOverlay(
    hostState: VeneraModalHostState,
    backdrop: LayerBackdrop?,
    modifier: Modifier = Modifier,
) {
    val entries = hostState.entries
    if (entries.isEmpty()) return
    val isDark = LocalVeneraDarkTheme.current
    val tokens = VeneraTokens
    val scrimColor = if (isDark) VeneraGlassColors.DialogScrimDark else VeneraGlassColors.DialogScrimLight
    val glassReady = backdrop != null && isRuntimeShaderSupported() && veneraGlassEnabled()

    // 规范第 5 节：压暗幕不做动画，直接出现/消失。
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(scrimColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { hostState.dismissTop() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        val maxDialogHeight = maxHeight * 0.75f
        val topEntry = entries.last()
        VeneraGlassDialogCard(
            title = topEntry.title,
            onDismissRequest = topEntry.onDismissRequest,
            confirmText = topEntry.confirmText,
            onConfirm = topEntry.onConfirm,
            confirmDestructive = topEntry.confirmDestructive,
            dismissText = topEntry.dismissText,
            onDismiss = topEntry.onDismiss,
            buttonsEnabled = topEntry.buttonsEnabled,
            content = topEntry.content,
            maxHeight = maxDialogHeight,
            backdrop = if (glassReady) backdrop else null,
            isDark = isDark,
            modifier = Modifier
                .padding(tokens.spacing.dialogEdgeMargin)
                .widthIn(max = tokens.spacing.dialogMaxWidth)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        )
    }
}

/**
 * 弹窗卡片主体（供宿主内采样液态玻璃路径与独立 Dialog 非采样磨砂回退路径共用同一几何骨架）：
 * - 圆角 16dp 连续角；
 * - 高度封顶屏高 75%，标题固定、正文区内滚动、底部按钮固定；
 * - 悬浮三要素：方向性内高光描边（Rim Light）+ 柔和投影 + 16dp 屏边留距；
 * - 双按钮按规范 7.3：高 48dp、全圆角胶囊、等宽、间距 12dp。
 */
@Composable
internal fun VeneraGlassDialogCard(
    title: String,
    onDismissRequest: () -> Unit,
    confirmText: String?,
    onConfirm: (() -> Unit)?,
    confirmDestructive: Boolean,
    dismissText: String?,
    onDismiss: (() -> Unit)?,
    buttonsEnabled: Boolean,
    content: (@Composable () -> Unit)?,
    maxHeight: androidx.compose.ui.unit.Dp,
    backdrop: LayerBackdrop?,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    /** 非采样独立 Dialog 窗口模式（无法采样宿主内容层时显式走非采样磨砂 + 高光描边，绝不冒充液态玻璃）。 */
    nonSampledFrosted: Boolean = false,
) {
    val tokens = VeneraTokens
    val shape = RoundedCornerShape(tokens.shape.card)
    val rimBrush = remember(isDark) {
        Brush.linearGradient(
            colors = listOf(
                if (isDark) VeneraGlassColors.RimLightTopLeft.copy(alpha = 0.42f) else VeneraGlassColors.RimLightTopLeft,
                if (isDark) VeneraGlassColors.RimLightBottomRight else VeneraGlassColors.ContourLight,
            ),
        )
    }

    val surfaceModifier = when {
        backdrop != null -> {
            // 宿主内真液态玻璃：采内容层 backdrop + 高光描边 + 轻补底保可读性（regular 变体）
            val baseColor = tokens.color.surfaceContainerHigh
            val colors = BlurDefaults.blurColors(
                blendColors = listOf(BlendColorEntry(color = baseColor.copy(alpha = GlassTintAlpha))),
            )
            val highlight = if (isDark) Highlight.GlassStrokeMiddleDark else Highlight.GlassStrokeMiddleLight
            Modifier
                .shadow(tokens.spacing.floatingShadowElevation, shape)
                .clip(shape)
                .textureEffect(
                    backdrop = backdrop,
                    shape = shape,
                    blurRadius = BlurDefaults.BlurRadius,
                    colors = colors,
                    highlight = highlight,
                )
                .background(baseColor.copy(alpha = if (isDark) 0.42f else 0.72f))
                .border(tokens.spacing.hairline, rimBrush, shape)
        }
        nonSampledFrosted -> {
            // 独立 Dialog 窗口采样不可达（规范 6.2）：非采样磨砂填充 + 方向性高光描边 + 柔和外投影
            val frostedFill = if (isDark) VeneraGlassColors.FrostedDialogDark else VeneraGlassColors.FrostedDialogLight
            Modifier
                .shadow(tokens.spacing.floatingShadowElevation, shape)
                .clip(shape)
                .background(frostedFill)
                .border(tokens.spacing.hairline, rimBrush, shape)
        }
        else -> {
            // 规范 6.9：关闭玻璃质感 / 降级态回退高对比度实色面 + 1dp 轮廓描边 + 阴影
            val contour = if (isDark) VeneraGlassColors.ContourDark else VeneraGlassColors.ContourLight
            Modifier
                .shadow(tokens.spacing.floatingShadowElevation, shape)
                .clip(shape)
                .background(tokens.color.surfaceContainerHigh)
                .border(tokens.spacing.hairline, contour, shape)
        }
    }

    Column(
        modifier = modifier
            .heightIn(max = maxHeight)
            .then(surfaceModifier)
            .padding(tokens.spacing.pageEdgeMargin),
    ) {
        if (title.isNotBlank()) {
            Text(
                text = title,
                fontSize = tokens.type.itemTitle,
                fontWeight = tokens.type.weightBold,
                color = tokens.color.textPrimary,
                modifier = Modifier.padding(bottom = tokens.spacing.space6),
            )
        }

        // 正文区在 75% 限高内独立滚动，标题与底部按钮固定不随滚（规范第 5 节）
        content?.let { body ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
            ) {
                body()
            }
        }

        val hasConfirm = !confirmText.isNullOrBlank()
        val hasDismiss = !dismissText.isNullOrBlank()
        if (hasConfirm || hasDismiss) {
            Spacer(Modifier.height(tokens.spacing.pageEdgeMargin))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(tokens.spacing.space6),
            ) {
                if (hasDismiss) {
                    VeneraDialogPillButton(
                        text = dismissText!!,
                        primary = false,
                        destructive = false,
                        enabled = buttonsEnabled,
                        onClick = onDismiss ?: onDismissRequest,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (hasConfirm) {
                    VeneraDialogPillButton(
                        text = confirmText!!,
                        primary = true,
                        destructive = confirmDestructive,
                        enabled = buttonsEnabled,
                        onClick = onConfirm ?: onDismissRequest,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** 规范 7.3 标准对话框按钮：高 48dp、全圆角胶囊、等宽、清晰区分主/次/危险态。 */
@Composable
private fun VeneraDialogPillButton(
    text: String,
    primary: Boolean,
    destructive: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = VeneraTokens
    val shape = RoundedCornerShape(percent = 50)
    val bg = when {
        !enabled -> tokens.color.surfaceVariant.copy(alpha = 0.5f)
        destructive -> tokens.color.errorContainer
        primary -> tokens.color.primary
        else -> tokens.color.surfaceVariant
    }
    val fg = when {
        !enabled -> tokens.color.textDisabled
        destructive -> tokens.color.error
        primary -> tokens.color.onPrimary
        else -> tokens.color.textPrimary
    }
    Box(
        modifier = modifier
            .height(tokens.spacing.buttonHeightMedium)
            .clip(shape)
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = tokens.spacing.space6),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = tokens.type.body,
            fontWeight = tokens.type.weightMedium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 悬浮玻璃胶囊 Toast 控制器（规范 6.1 第 8 项 + 6.10 落地口径）。
 *
 * 进程级单槽：新消息直接顶掉旧消息，短提示 2.5 秒、长提示 4 秒自动消失；
 * 当有 Compose 宿主挂在屏上时直接展示悬浮玻璃胶囊，否则返回 false 交由调用方回落系统 Toast。
 */
data class VeneraToastMessage(
    val id: Long,
    val text: String,
    val longDuration: Boolean = false,
)

object VeneraToastHostController {
    private var seq = 1L
    private var attachedHostCount = 0
    internal var current by mutableStateOf<VeneraToastMessage?>(null)
        private set

    fun attachHost() {
        attachedHostCount++
    }

    fun detachHost() {
        attachedHostCount = (attachedHostCount - 1).coerceAtLeast(0)
        if (attachedHostCount == 0) current = null
    }

    val hasHost: Boolean
        get() = attachedHostCount > 0

    /** 发送一条悬浮玻璃 Toast；若当前无渲染宿主返回 false（调用方可回落系统 Toast）。 */
    fun show(text: String, longDuration: Boolean = false): Boolean {
        if (!hasHost || text.isBlank()) return false
        current = VeneraToastMessage(id = seq++, text = text, longDuration = longDuration)
        return true
    }

    internal fun dismiss(id: Long) {
        if (current?.id == id) current = null
    }
}

/**
 * 悬浮玻璃胶囊 Toast 宿主层（位于内容 backdrop 之外作为兄弟层渲染，严守 6.2 采样红线）。
 */
@Composable
fun VeneraGlassToastHost(
    backdrop: LayerBackdrop?,
    modifier: Modifier = Modifier,
) {
    DisposableEffect(Unit) {
        VeneraToastHostController.attachHost()
        onDispose { VeneraToastHostController.detachHost() }
    }
    val message = VeneraToastHostController.current
    LaunchedEffect(message?.id) {
        val item = message ?: return@LaunchedEffect
        delay(if (item.longDuration) 4000L else 2500L)
        VeneraToastHostController.dismiss(item.id)
    }

    val isDark = LocalVeneraDarkTheme.current
    val tokens = VeneraTokens
    val pillShape = RoundedCornerShape(percent = 50)
    val glassReady = backdrop != null && isRuntimeShaderSupported() && veneraGlassEnabled()
    val contour = if (isDark) VeneraGlassColors.ContourDark else VeneraGlassColors.ContourLight

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(
                start = tokens.spacing.pageEdgeMargin,
                end = tokens.spacing.pageEdgeMargin,
                bottom = LocalBottomOverlayOffset.current,
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = message != null,
            enter = fadeIn(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)) +
                slideInVertically(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)) { it / 2 } +
                scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)),
            exit = fadeOut(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)) +
                slideOutVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)) { it / 2 } +
                scaleOut(targetScale = 0.94f, animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)),
        ) {
            val active = message ?: return@AnimatedVisibility
            val surfaceModifier = if (glassReady) {
                val baseColor = tokens.color.surfaceContainerHigh
                val colors = BlurDefaults.blurColors(
                    blendColors = listOf(BlendColorEntry(color = baseColor.copy(alpha = GlassTintAlpha))),
                )
                val highlight = if (isDark) Highlight.GlassStrokeSmallDark else Highlight.GlassStrokeSmallLight
                Modifier
                    .shadow(tokens.spacing.floatingShadowElevation, pillShape)
                    .clip(pillShape)
                    .textureEffect(
                        backdrop = backdrop!!,
                        shape = pillShape,
                        blurRadius = BlurDefaults.BlurRadius,
                        colors = colors,
                        highlight = highlight,
                    )
                    .background(baseColor.copy(alpha = if (isDark) 0.36f else 0.62f))
                    .border(tokens.spacing.hairline, contour, pillShape)
            } else {
                Modifier
                    .shadow(tokens.spacing.floatingShadowElevation, pillShape)
                    .clip(pillShape)
                    .background(tokens.color.surfaceContainerHigh)
                    .border(tokens.spacing.hairline, contour, pillShape)
            }
            Row(
                modifier = Modifier
                    .heightIn(min = tokens.spacing.glassToastHeight)
                    .then(surfaceModifier)
                    .padding(horizontal = tokens.spacing.pageEdgeMargin, vertical = tokens.spacing.space4),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(tokens.spacing.space4),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = tokens.color.primary,
                    modifier = Modifier.size(tokens.spacing.badgeIconSize),
                )
                Text(
                    text = active.text,
                    fontSize = tokens.type.body,
                    fontWeight = tokens.type.weightMedium,
                    color = tokens.color.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
