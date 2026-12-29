package com.venera.compose

import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.venera.compose.components.VeneraAmbientBackground
import com.venera.compose.components.venera.LocalVeneraModalHost
import com.venera.compose.components.venera.VeneraGlassToastHost
import com.venera.compose.components.venera.VeneraModalHostOverlay
import com.venera.compose.components.venera.VeneraModalHostState
import com.venera.compose.components.venera.blurBackdropSource
import com.venera.compose.feature.VeneraTheme
import com.venera.compose.ui.tokens.LocalBottomBarClearance
import com.venera.compose.ui.tokens.LocalBottomOverlayOffset
import com.venera.compose.ui.tokens.VeneraSpacing
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import java.util.function.Consumer

/**
 * 全应用统一的边到边沉浸入口（规范第 1 节）：
 * 状态栏与导航条全透明，关闭系统强制对比度 scrim，内容延伸铺满其下且按 insets 让位。
 */
internal fun ComponentActivity.enableImmersiveEdgeToEdge() {
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.auto(
            AndroidColor.TRANSPARENT,
            AndroidColor.TRANSPARENT,
        ),
        navigationBarStyle = SystemBarStyle.auto(
            AndroidColor.TRANSPARENT,
            AndroidColor.TRANSPARENT,
        ),
    )
    @Suppress("DEPRECATION")
    window.statusBarColor = AndroidColor.TRANSPARENT
    @Suppress("DEPRECATION")
    window.navigationBarColor = AndroidColor.TRANSPARENT
    // minSdk = 30 (API 29+)：强制关掉系统自动补的对比度蒙层，避免透明导航条/状态栏出现实色带。
    window.isStatusBarContrastEnforced = false
    window.isNavigationBarContrastEnforced = false
}

/**
 * 「跨 Activity 子页」的共用外壳。
 *
 * 抽出来是因为设置二级页也要走真跨 Activity：只有跨过 Activity 边界，
 * targetSdk ≥ 36 的应用才会被系统施加 AOSP 跨 activity 预测式返回动画
 * （缩放 / 圆角 / 遮罩全是系统原值）。单 Activity 内的 NavHost 目的地系统不认为是换页。
 *
 * 每加一个子页就多一份边到边契约 + 防窥订阅 + blur-behind 生命周期，
 * 这些复制成几份必然漂，所以放在基类里。
 */
abstract class VeneraSubActivityBase : ComponentActivity() {

    /**
     * 要不要给内容铺那层**不透明**的氛围光底色。
     *
     * 设置那几页需要它（否则页面没画满的地方会露出平台深色窗口底）。
     * 但"要透出后面那一屏"的页（画廊大图页靠窗口 blur-behind 实时糊后面的列表）必须关掉，
     * 否则系统糊好的东西被我们自己用一层不透明 Canvas 盖死了 —— blur-behind 白挂。
     */
    protected open val opaqueAmbientBackground: Boolean = true

    /**
     * 本窗口 blur-behind 的半径（dp）。
     *
     * 默认那档 18dp 是"内容重度模糊"（打码封面）的口径；整屏都是照片的页面要更糊一档，
     * 否则背景还能认出构图，主体那张图就浮不起来。
     */
    protected open val blurBehindDp: Float get() = BlurBehindDp

    /**
     * 这个窗口要不要挂背后模糊。
     *
     * 默认 true 保现状。稿上要**不透明底**的页（pixiv 账号页）必须显式关掉：
     * 哪怕不透明 Canvas 盖住了糊层，blur-behind 仍会白烧 GPU，并在窗口入场那一两帧
     * 先露出一层糊 —— 用户原话「整个页面背景怎么是模糊背景」。
     */
    protected open val blurBehindEnabled: Boolean = true

    /**
     * 要不要**推迟**挂 blur-behind：不跟着 `onStart` 一起挂，等页面自己调 [armBlurBehind]。
     *
     * 主界面**，`onStart` 就挂等于"新窗口一出现就把后面糊掉 + 压暗"。而大图页的入场是
     * "图从卡片原位飞过来"，起飞前那一两帧屏上本该**与点击前逐像素相同**——先糊一下再飞，
     * 读起来就是用户连着报了三轮的"打开图片会闪一下"。
     * 读数：点击后主界面静止 250ms（帧间差 0.00），然后**一帧之内**整屏亮度从 174 掉到 106，
     * 再花 350ms 爬回来 —— 那一下就是它。
     *
     * 默认 false = 老行为（设置页那些一进来就该是玻璃底的页照旧）。
     */
    protected open val deferredBlurBehind: Boolean = false

    /** 系统侧此刻允不允许跨窗口模糊（省电模式、开发者选项都可能关掉它）。 */
    private var crossWindowBlurEnabled = false

    /**
     * 本页此刻允不允许挂模糊。推迟型页面在 [armBlurBehind] 之前恒为 false。
     *
     * ⚠️ 初值只能在 `onCreate` 里按 [deferredBlurBehind] 定，**不能**写成属性初始化式：
     * 那是在基类构造期求值的，子类那个 `override val` 还没初始化，读到的必然是 false ——
     * 于是推迟型页面静默退回"立刻挂"，症状与原样一模一样。
     */
    private var blurBehindArmed = true

    /** 跨窗口模糊开关可在运行期被系统改（省电模式、开发者选项），所以监听而不是只读一次。 */
    private val blurEnabledListener = Consumer<Boolean> { enabled ->
        crossWindowBlurEnabled = enabled
        applyBlurBehind(enabled)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 子类属性此刻已初始化（属性初始化在构造函数里，早于 onCreate），读得准。
        blurBehindArmed = !deferredBlurBehind
        // 与 MainActivity 同一份契约：顶部不加 padding，让页面顶栏覆盖状态栏。
        //
        // ⚠️ 状态栏 scrim 必须全透明：enableEdgeToEdge 默认会把 statusBarColor 设成一层
        // 半透明罩（浅色主题下是浅色），正好就是用户报告的"状态栏透出软件背景色"——它盖在
        // hero 图之上，图露不出来。这里在 enableEdgeToEdge 之后把 statusBarColor 覆成全透明，
        // 内容（hero 图 / 氛围底）就透得出来；图标深浅由 `SettingsHeroSystemBarIcons`
        // / `VeneraTheme` 各自负责，不靠这层罩兜底。（Android 35+ 边到边强制后本就没有这层罩，
        // 这行在旧版本上是真正去掉它的手段。）
        enableImmersiveEdgeToEdge()
        // 这些子页会露出封面 / 图片，防窥必须一起覆盖，否则「屏蔽与过滤」里那个开关静默失效。
        applySecureScreenPreference()
        setContent {
            val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val plainClearance = navBarBottom + VeneraSpacing.bottomPlainClearance
            val plainOverlayOffset = navBarBottom + VeneraSpacing.space8
            val modalHost = remember { VeneraModalHostState() }
            VeneraTheme {
                // 采样层只包页面内容（不含弹窗与 Toast 覆盖层，严守 6.2 采样红线）。
                val overlayBackdrop = if (isRuntimeShaderSupported()) {
                    rememberLayerBackdrop { drawContent() }
                } else {
                    null
                }
                BackHandler(enabled = modalHost.hasEntries) {
                    modalHost.dismissTop()
                }
                CompositionLocalProvider(
                    LocalBottomBarClearance provides plainClearance,
                    LocalBottomOverlayOffset provides plainOverlayOffset,
                    LocalVeneraModalHost provides modalHost,
                ) {
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().blurBackdropSource(overlayBackdrop)) {
                            if (opaqueAmbientBackground) {
                                VeneraAmbientBackground { SubScreen() }
                            } else {
                                SubScreen()
                            }
                        }
                        VeneraModalHostOverlay(
                            hostState = modalHost,
                            backdrop = overlayBackdrop,
                        )
                        VeneraGlassToastHost(backdrop = overlayBackdrop)
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        windowManager.addCrossWindowBlurEnabledListener(mainExecutor, blurEnabledListener)
    }

    override fun onStop() {
        windowManager.removeCrossWindowBlurEnabledListener(blurEnabledListener)
        super.onStop()
    }

    /** 本 Activity 要渲染的那一屏。主题与边到边已由基类负责。 */
    @Composable
    protected abstract fun SubScreen()

    /**
     * [deferredBlurBehind] 那一档：页面**入场动作开始的那一刻**调这个，把玻璃底挂上。
     * 幂等 —— 之后再调无副作用（飞行那条路与退路各调一次，谁先到都行）。
     */
    protected fun armBlurBehind() {
        if (blurBehindArmed) return
        blurBehindArmed = true
        applyBlurBehind(crossWindowBlurEnabled)
    }

    /**
     * 挂 / 摘本窗口的背后模糊。设备不支持跨窗口模糊
     * （[WindowManager.isCrossWindowBlurEnabled] 为 false，ColorOS 这类定制 ROM 有可能关）
     * 时直接不挂，退回普通系统转场 —— 不自己画一份假的。
     *
     * 还有一道门：[blurBehindArmed] 为假时一律摘掉（推迟型页面在起飞之前就该露出清晰的主界面）。
     */
    private fun applyBlurBehind(enabled: Boolean) {
        if (!enabled || !blurBehindArmed || !blurBehindEnabled) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            // 走的是 `Window.setBackgroundBlurRadius` 这条**独立字段**，只摘 `FLAG_BLUR_BEHIND`
            // 在部分 ROM 上会留着一层糊 —— 作品页返回时读到的正是这个：探针里
            // `剩余flag=0 radius=0`，而屏上后面那面墙整段还是糊的，直到 finish 才变清。
            window.setBackgroundBlurRadius(0)
            return
        }
        val radiusPx = (blurBehindDp * resources.displayMetrics.density)
            .toInt()
            // AOSP《Window blurs》建议上限 150px，超了只是白烧 GPU。
            .coerceAtMost(MaxBlurBehindPx)
        // 两条一起下：新字段管"背景模糊半径"，老 flag 管"要不要挂"。
        window.setBackgroundBlurRadius(radiusPx)
        // addFlags / clearFlags 在 Window 上，LayoutParams 只有 setBlurBehindRadius。
        val params = window.attributes
        params.blurBehindRadius = radiusPx
        window.attributes = params
        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
    }

    protected companion object {
        /** 半径沿用应用内既有的「内容重度模糊」口径 18dp（打码封面模糊就是这个值）。 */
        const val BlurBehindDp = 18f

        /** AOSP 文档给出的性能建议上限。 */
        const val MaxBlurBehindPx = 150
    }
}
