// SPDX-License-Identifier: Apache-2.0
//
// 悬浮液态玻璃底栏的单项内容（规范第 3 节）：
// 图标 22dp、标签 11sp（overline 令牌）；画在深色调液态药丸之上，
// 选中态高对比浅字/浅图标（纯白），未选中态主题前景色，对比度 ≥4.5:1。
package com.venera.compose.components.backdrop

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.venera.compose.components.AnimatedNavIcon
import com.venera.compose.components.VeneraNavTab
import com.venera.compose.ui.tokens.VeneraTokens
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun RowScope.VeneraLiquidNavTab(
    tab: VeneraNavTab,
    selected: Boolean,
    isDark: Boolean,
    onTabSelected: (VeneraNavTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = VeneraTokens
    val interaction = remember { MutableInteractionSource() }
    // 规范第 3 节：药丸为深色调液态玻璃，选中态配高对比浅字/浅图标（纯白）；未选中态用主题前景色保 ≥4.5:1 对比度。
    val contentColor by animateColorAsState(
        targetValue = if (selected) Color.White
        else MiuixTheme.colorScheme.onSurface.copy(alpha = if (isDark) 0.78f else 0.72f),
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "NavTabColor",
    )
    val tabScale = LocalLiquidBottomTabScale.current()

    Column(
        modifier = modifier
            .weight(1f)
            .fillMaxHeight()
            .selectable(
                selected = selected,
                role = Role.Tab,
                interactionSource = interaction,
                indication = null,
                onClick = { if (!selected) onTabSelected(tab) },
            )
            .graphicsLayer {
                scaleX = tabScale
                scaleY = tabScale
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.space1, Alignment.CenterVertically),
    ) {
        AnimatedNavIcon(
            tab = tab,
            selected = selected,
            tint = contentColor,
            baseSize = tokens.spacing.floatingNavIconSize,
        )
        Text(
            text = tab.title,
            fontSize = tokens.type.overline,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 一次性铺出所有底栏标签。 */
@Composable
fun RowScope.VeneraLiquidNavTabs(
    tabs: List<VeneraNavTab>,
    currentTab: VeneraNavTab,
    isDark: Boolean,
    onTabSelected: (VeneraNavTab) -> Unit,
) {
    tabs.forEach { tab ->
        VeneraLiquidNavTab(
            tab = tab,
            selected = tab == currentTab,
            isDark = isDark,
            onTabSelected = onTabSelected,
        )
    }
}
