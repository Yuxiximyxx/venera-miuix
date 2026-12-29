package com.venera.compose.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.venera.compose.ui.tokens.LocalVeneraDarkTheme
import com.venera.compose.ui.tokens.VeneraTokens
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 标准 MIUIX 通栏底栏（规范第 3 节「底栏双态」之非悬浮态）：
 * - 通栏全宽实色表面 + 顶部分界发丝线 + 自动延伸并消费系统 `navigationBarsPadding()`；
 * - 五栏均分、条目区高 64dp（[com.venera.compose.ui.tokens.VeneraSpacingTokens.dockedBottomBarHeight]）；
 * - 每栏固定显示 22dp 图标 + 11sp 标签，选中态走主题主色 + 实心图标 + 粗体，未选中态中性前景色（对比度 ≥4.5:1），
 *   不再用贴底悬浮药丸充数。
 */
@Composable
fun VeneraDockedNavBar(
    currentTab: VeneraNavTab,
    onTabSelected: (VeneraNavTab) -> Unit,
    modifier: Modifier = Modifier,
    tabs: List<VeneraNavTab> = VeneraNavTab.entries,
) {
    val tokens = VeneraTokens
    val isDark = LocalVeneraDarkTheme.current
    val ux = LocalUxPlatformServices.current
    val surfaceColor = MiuixTheme.colorScheme.surface
    val dividerColor = MiuixTheme.colorScheme.dividerLine

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(surfaceColor),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 标准 MIUIX 顶部分界线
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(tokens.spacing.hairlineThin)
                .background(dividerColor),
        )
        // 均分条目区：高 64dp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(tokens.spacing.dockedBottomBarHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { tab ->
                val isSelected = tab == currentTab
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MiuixTheme.colorScheme.primary
                    } else {
                        MiuixTheme.colorScheme.onSurface.copy(alpha = if (isDark) 0.68f else 0.64f)
                    },
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "DockedNavColor",
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            if (tab != currentTab) {
                                ux.hapticTap()
                                onTabSelected(tab)
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(tokens.spacing.space1, Alignment.CenterVertically),
                ) {
                    AnimatedNavIcon(
                        tab = tab,
                        selected = isSelected,
                        tint = contentColor,
                        baseSize = tokens.spacing.floatingNavIconSize,
                    )
                    Text(
                        text = tab.title,
                        fontSize = tokens.type.overline,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        // 系统导航栏 inset 区域由同一表面色无缝延伸到底边
        Spacer(modifier = Modifier.navigationBarsPadding())
    }
}
