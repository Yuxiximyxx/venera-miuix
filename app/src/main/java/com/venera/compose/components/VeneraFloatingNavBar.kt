package com.venera.compose.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.venera.compose.ui.tokens.LocalVeneraDarkTheme
import com.venera.compose.ui.tokens.VeneraGlassColors
import com.venera.compose.ui.tokens.VeneraTokens
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 全项目五栏定义（标题均为两字，契合规范第 3 节五栏等分要求）。 */
enum class VeneraNavTab(
    val title: String,
    val outlinedIcon: ImageVector,
    val filledIcon: ImageVector,
) {
    HOME("首页", Icons.Outlined.Home, Icons.Filled.Home),
    SEARCH("搜索", Icons.Outlined.Search, Icons.Filled.Search),
    GALLERY("图廊", Icons.Outlined.Image, Icons.Filled.Image),
    FAVORITES("收藏", Icons.Outlined.BookmarkBorder, Icons.Filled.Bookmark),
    DOWNLOADS("下载", Icons.Outlined.CloudDownload, Icons.Filled.CloudDownload),
}

/**
 * 悬浮底栏（非液态玻璃档 / 降级实色面，规范第 3 节 + 6.9）：
 * - 几何与液态玻璃底栏 100% 同步：高 68dp、距底 16dp、内边距 6dp、药丸高 56dp、图标 22dp、标签 11sp；
 * - 宽 = min(屏宽 − 32dp, 380dp)，居中悬浮；
 * - 药丸按规范 6.9 降级为高对比深色胶囊（浅 #17171C / 深 #3A3A3C）+ 浅色选中图标与标签，保留弹簧平移。
 */
@Composable
fun VeneraFloatingNavBar(
    currentTab: VeneraNavTab,
    onTabSelected: (VeneraNavTab) -> Unit,
    modifier: Modifier = Modifier,
    tabs: List<VeneraNavTab> = VeneraNavTab.entries,
) {
    val tokens = VeneraTokens
    val isDark = LocalVeneraDarkTheme.current
    val screenWidth = LocalWindowWidthDp
    val ux = LocalUxPlatformServices.current

    val barWidth = (screenWidth - tokens.spacing.pageEdgeMargin * 2)
        .coerceAtMost(tokens.spacing.floatingNavBarMaxWidth)
    val tabCount = tabs.size
    val selectedIndex = tabs.indexOf(currentTab).coerceAtLeast(0)

    val shellColor = MiuixTheme.colorScheme.surface.copy(alpha = if (isDark) 0.92f else 0.96f)
    val borderColor = if (isDark) VeneraGlassColors.ContourDark else VeneraGlassColors.ContourLight
    val pillColor = if (isDark) VeneraGlassColors.PillSolidFallbackDark else VeneraGlassColors.PillDarkTintLight
    val capsuleShape = RoundedCornerShape(percent = 50)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = tokens.spacing.bottomBarBottomGap),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            modifier = Modifier
                .width(barWidth)
                .height(tokens.spacing.bottomBarHeight)
                .shadow(
                    elevation = tokens.spacing.floatingShadowElevation,
                    shape = capsuleShape,
                    spotColor = Color.Black.copy(alpha = if (isDark) 0.45f else 0.14f),
                    ambientColor = Color.Black.copy(alpha = 0.08f),
                )
                .clip(capsuleShape)
                .background(shellColor)
                .border(width = tokens.spacing.hairline, color = borderColor, shape = capsuleShape)
                .padding(tokens.spacing.floatingNavBarInnerPadding),
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val cellWidth = maxWidth / tabCount
                val pillLeftOffset by animateDpAsState(
                    targetValue = cellWidth * selectedIndex,
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    label = "PillOffset",
                )

                // 深色实底滑动药丸（规范 6.9 降级态口径）
                Box(
                    modifier = Modifier
                        .offset(x = pillLeftOffset)
                        .width(cellWidth)
                        .height(tokens.spacing.floatingNavPillHeight)
                        .clip(capsuleShape)
                        .background(pillColor),
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEach { tab ->
                        val isSelected = tab == currentTab
                        val contentColor by animateColorAsState(
                            targetValue = if (isSelected) Color.White
                            else MiuixTheme.colorScheme.onSurface.copy(alpha = if (isDark) 0.76f else 0.72f),
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "NavColor",
                        )

                        Box(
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
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                AnimatedNavIcon(
                                    tab = tab,
                                    selected = isSelected,
                                    tint = contentColor,
                                    baseSize = tokens.spacing.floatingNavIconSize,
                                )
                                Spacer(modifier = Modifier.height(tokens.spacing.space1))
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
                }
            }
        }
    }
}
