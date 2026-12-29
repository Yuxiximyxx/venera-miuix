package com.venera.compose.feature.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import com.venera.compose.BuildConfig
import com.venera.compose.R
import com.venera.compose.components.venera.LocalGlassBackdrop
import com.venera.compose.components.venera.VeneraToastHostController
import com.venera.compose.components.venera.veneraGlass
import com.venera.compose.data.api.ComicPreferences
import com.venera.compose.data.update.AppUpdateChecker
import com.venera.compose.data.update.LatestRelease
import com.venera.compose.data.update.ProjectChannel
import com.venera.compose.data.update.UpdateCheck
import com.venera.compose.ui.tokens.LocalVeneraDarkTheme
import com.venera.compose.ui.tokens.VeneraGlassColors
import com.venera.compose.ui.tokens.VeneraGlassRole
import com.venera.compose.ui.tokens.VeneraTokens
import com.venera.compose.ui.tokens.veneraGlassEnabled
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text

/**
 * 二级关于页（严格按规范第 8 节落地）：
 * - 背景铺满全屏（依托 SettingsSubActivity 的 VeneraAmbientBackground + 顶栏渐进模糊无断层）；
 * - 头部：宽高相等的方形玻璃圆角面板（92dp）托应用图标（58dp）+ 应用名 + 版本行 + 宽 200dp 高 48dp 检查更新主按钮；
 * - 分组顺序：版本 → 简介 → 项目（只留自有仓库地址，删尽上游交流/主页链接）→ 页脚。
 */
@Composable
internal fun AboutScreen(prefs: ComicPreferences, onBack: () -> Unit) {
    val context = LocalContext.current
    val tokens = VeneraTokens
    val isDark = LocalVeneraDarkTheme.current
    val version = remember(context) { AppUpdateChecker.localVersion(context) ?: BuildConfig.VERSION_NAME }
    val versionCode = BuildConfig.VERSION_CODE
    val checkOnStart by prefs.checkUpdateOnStart.collectAsState()
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var availableRelease by remember { mutableStateOf<LatestRelease?>(null) }
    var statusFeedback by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var ignored by remember { mutableStateOf(prefs.ignoredUpdateVersion) }

    fun openUrl(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure {
                val msg = "没找到可用的浏览器"
                if (!VeneraToastHostController.show(msg)) {
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            }
    }

    fun checkUpdate() {
        if (checking) return
        checking = true
        statusFeedback = "正在检查 GitHub Releases…"
        scope.launch {
            when (val result = AppUpdateChecker.check(context)) {
                is UpdateCheck.Available -> {
                    statusFeedback = "发现新版本 ${result.remoteVersion}"
                    availableRelease = result.release
                }
                UpdateCheck.UpToDate -> {
                    statusFeedback = "当前已是最新版本"
                    notice = "当前已是最新版本"
                }
                UpdateCheck.Failed -> {
                    statusFeedback = "检查更新失败，请检查网络后重试"
                    notice = "检查更新失败，请稍后重试"
                }
            }
            checking = false
        }
    }

    SettingsPage(title = "关于", onBack = onBack, largeTitle = "关于", heroSubtitle = "版本 $version") {
        // ── 头部：方形玻璃面板托图标 + 应用名 + 版本行 + 检查更新主按钮（宽 200dp 胶囊）──
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = tokens.spacing.space6, bottom = tokens.spacing.space9),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val panelShape = RoundedCornerShape(tokens.shape.extraLarge)
            val iconShape = RoundedCornerShape(tokens.shape.card)
            val glassBackdrop = LocalGlassBackdrop.current
            val rimBrush = remember(isDark) {
                Brush.linearGradient(
                    colors = listOf(
                        if (isDark) VeneraGlassColors.RimLightTopLeft.copy(alpha = 0.45f) else VeneraGlassColors.RimLightTopLeft,
                        if (isDark) VeneraGlassColors.RimLightBottomRight else VeneraGlassColors.ContourLight,
                    ),
                )
            }
            // 本页唯一玻璃大件：宽高相等的 92dp 方形圆角面板，采样只采本页背景层（6.2 红线）
            val panelModifier = if (veneraGlassEnabled() && glassBackdrop != null) {
                Modifier
                    .size(tokens.spacing.aboutHeroPanelSize)
                    .shadow(tokens.spacing.floatingShadowElevation, panelShape)
                    .clip(panelShape)
                    .veneraGlass(role = VeneraGlassRole.PANEL, shape = panelShape, backdrop = glassBackdrop)
                    .border(tokens.spacing.hairline, rimBrush, panelShape)
            } else {
                val contour = if (isDark) VeneraGlassColors.ContourDark else VeneraGlassColors.ContourLight
                Modifier
                    .size(tokens.spacing.aboutHeroPanelSize)
                    .shadow(tokens.spacing.floatingShadowElevation, panelShape)
                    .clip(panelShape)
                    .background(tokens.color.surfaceContainerHigh)
                    .border(tokens.spacing.hairline, contour, panelShape)
            }
            Box(
                modifier = panelModifier,
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.app_icon),
                    contentDescription = "venera-miuix",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(tokens.spacing.aboutHeroIconSize)
                        .clip(iconShape),
                )
            }
            Spacer(Modifier.height(tokens.spacing.pageEdgeMargin))
            Text(
                text = "venera-miuix",
                fontSize = tokens.type.display,
                fontWeight = tokens.type.weightBold,
                color = tokens.color.textPrimary,
            )
            Spacer(Modifier.height(tokens.spacing.space2))
            Text(
                text = "版本 $version ($versionCode)",
                fontSize = tokens.type.body,
                color = tokens.color.textSecondary,
            )
            Spacer(Modifier.height(tokens.spacing.space8))
            // 规范 7.3 & 8：页面主按钮宽 200dp、高 48dp 全圆角主色胶囊
            val btnShape = RoundedCornerShape(percent = 50)
            Box(
                modifier = Modifier
                    .width(tokens.spacing.pagePrimaryButtonWidth)
                    .height(tokens.spacing.buttonHeightMedium)
                    .clip(btnShape)
                    .background(if (checking) tokens.color.primary.copy(alpha = 0.72f) else tokens.color.primary)
                    .clickable(enabled = !checking) { checkUpdate() },
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(tokens.spacing.chipIconSize),
                            strokeWidth = tokens.spacing.space1,
                            color = tokens.color.onPrimary,
                        )
                        Spacer(Modifier.width(tokens.spacing.space4))
                    }
                    Text(
                        text = if (checking) "检查中…" else "检查更新",
                        fontSize = tokens.type.itemTitle,
                        fontWeight = tokens.type.weightMedium,
                        color = tokens.color.onPrimary,
                    )
                }
            }
            statusFeedback?.let { feedback ->
                Spacer(Modifier.height(tokens.spacing.space4))
                Text(
                    text = feedback,
                    fontSize = tokens.type.caption,
                    color = tokens.color.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }

        // ── 分组 1：版本 ──
        SettingsGroup("版本") {
            SettingsAction(
                title = "当前版本",
                summary = "$version ($versionCode) · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            )
            SettingsToggle(
                title = "启动时检查更新",
                checked = checkOnStart,
                onCheckedChange = prefs::setCheckUpdateOnStart,
                summary = "每 24 小时直连 GitHub Releases 检查一次",
            )
            ignored?.let { skipped ->
                SettingsAction(
                    title = "已跳过版本 $skipped",
                    summary = "点按清除，下次启动将恢复提醒",
                ) {
                    prefs.ignoredUpdateVersion = null
                    ignored = null
                    VeneraToastHostController.show("已清除跳过的版本记录")
                }
            }
        }

        // ── 分组 2：简介 ──
        SettingsGroup("简介") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = tokens.spacing.pageEdgeMargin, vertical = tokens.spacing.rowVertical),
            ) {
                Text(
                    text = "venera-miuix 是一款面向 Android 的开源漫画、图廊与 Pixiv 阅读应用，界面遵循 MIUIX 标准与悬浮液态玻璃体系。阅读记录、收藏与账号凭据均仅保存在本机。",
                    fontSize = tokens.type.body,
                    lineHeight = tokens.type.lineHeightBody,
                    color = tokens.color.textSecondary,
                )
            }
        }

        // ── 分组 3：项目（只放自有仓库地址，不含上游交流/主页链接）──
        SettingsGroup("项目") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = tokens.spacing.settingRowMinHeight)
                    .clickable { openUrl(ProjectChannel.REPO_URL) }
                    .padding(horizontal = tokens.spacing.pageEdgeMargin, vertical = tokens.spacing.rowVertical),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "项目地址",
                        fontSize = tokens.type.itemTitle,
                        fontWeight = tokens.type.weightMedium,
                        color = tokens.color.textPrimary,
                    )
                    Text(
                        text = ProjectChannel.REPO_URL,
                        fontSize = tokens.type.caption,
                        color = tokens.color.primary,
                        modifier = Modifier.padding(top = tokens.spacing.space1),
                    )
                }
                Text(
                    text = "›",
                    fontSize = tokens.type.chevron,
                    color = tokens.color.textTertiary,
                )
            }
        }

        // ── 页脚（规范第 8 节）──
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = tokens.spacing.pageEdgeMargin),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "开源漫画与图廊阅读器",
                fontSize = tokens.type.caption,
                color = tokens.color.textTertiary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(tokens.spacing.space1))
            Text(
                text = "Copyright © 2026 Yuxiximyxx",
                fontSize = tokens.type.overline,
                color = tokens.color.textTertiary,
                textAlign = TextAlign.Center,
            )
        }
    }

    availableRelease?.let { release -> UpdateAvailableDialog(release) { availableRelease = null } }
    notice?.let { msg ->
        LaunchedEffect(msg) {
            if (!VeneraToastHostController.show(msg)) {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
            notice = null
        }
    }
}
