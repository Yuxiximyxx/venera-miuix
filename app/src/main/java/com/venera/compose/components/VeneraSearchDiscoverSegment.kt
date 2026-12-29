package com.venera.compose.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.venera.compose.components.venera.veneraGlass
import com.venera.compose.ui.tokens.LocalVeneraDarkTheme
import com.venera.compose.ui.tokens.VeneraGlassColors
import com.venera.compose.ui.tokens.VeneraGlassRole
import com.venera.compose.ui.tokens.VeneraTokens
import com.venera.compose.ui.tokens.veneraGlassEnabled
import top.yukonga.miuix.kmp.basic.Text

enum class SearchDiscoverSegment(val label: String) {
    SEARCH("搜索"),
    EXPLORE("探索"),
}

/**
 * 「搜索 / 探索」玻璃分段胶囊（规范 6.1 第 13 项）：
 * 全胶囊轨道套液态玻璃 + 1dp 轮廓描边（关玻璃时回退实色表面），选中项以实色主色胶囊弹簧滑移。
 */
@Composable
fun SearchDiscoverSegmentBar(
    current: SearchDiscoverSegment,
    onSwitch: (SearchDiscoverSegment) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = VeneraTokens
    val isDark = LocalVeneraDarkTheme.current
    val pillShape = RoundedCornerShape(percent = 50)
    val glassOn = veneraGlassEnabled()
    val contourColor = if (isDark) VeneraGlassColors.ContourDark else VeneraGlassColors.ContourLight

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(tokens.spacing.glassSegmentHeight)
            .clip(pillShape)
            .then(
                if (glassOn) Modifier.veneraGlass(VeneraGlassRole.SEGMENTED, pillShape)
                else Modifier.background(tokens.color.surfaceContainerHigh),
            )
            .border(tokens.spacing.hairline, contourColor, pillShape)
            .padding(tokens.spacing.space2),
    ) {
        val half = maxWidth / 2
        val slide by animateDpAsState(
            targetValue = if (current == SearchDiscoverSegment.EXPLORE) half else 0.dp,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
            label = "discoverSegmentSlide",
        )
        Box(
            Modifier
                .width(half)
                .fillMaxHeight()
                .offset(x = slide)
                .clip(pillShape)
                .background(tokens.color.primary),
        )
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            SearchDiscoverSegment.entries.forEach { seg ->
                val selected = seg == current
                val labelColor by animateColorAsState(
                    targetValue = if (selected) tokens.color.onPrimary else tokens.color.textPrimary,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "discoverSegmentLabel",
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(pillShape)
                        .clickable { onSwitch(seg) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = seg.label,
                        fontSize = tokens.type.body,
                        fontWeight = if (selected) tokens.type.weightSemibold else tokens.type.weightMedium,
                        color = labelColor,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
