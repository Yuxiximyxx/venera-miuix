package com.venera.compose.data.update

/**
 * 一条 APK 直链的**候选下载顺序**。
 *
 * ## 为什么需要候选，而不是"就用官方"
 *
 * 官方直链在开发机上通（本机实测 `https://github.com/…` HEAD 200 / 0.87s），
 * 但**设备侧不是开发机** —— 14 MB 的 release 资产在国内设备上经常长时间无响应或直接断。
 * 拿不到字节的更新检测等于没有，所以留一条回退。
 *
 * ## 为什么这条回退是可以接受的
 *
 * 因为字节可校验。asset 上带 GitHub 自己算的 `digest`（sha256），落盘后逐字节比对，
 * 不一致就当失败删掉 —— 镜像能篡改"传什么"，篡改不了"我们认哪个哈希"，**前提是哈希不来自它**。
 * 于是有了下面那条收紧的判式。
 *
 * `gh-proxy.com` 200 / 1.19s，`ghfast.top` 200 / 1.09s，`ghproxy.net` 200 / 1.69s，
 * 三者返回的 `content_type` 都是 `application/vnd.android.package-archive`；
 * `mirror.ghproxy.com` **连不上（http=000）所以不进表**。
 * 这张表会过期 —— 过期了不改它，就让 [ApkDownloader] 的"每个候选都试过且都失败"那句读数
 * 把域名报出来，下一轮照着读数换。
 */
/**
 * 规范第 8 节：检查更新与安装包下载只直连自有仓库 GitHub Releases，不走公共镜像竞速。
 */
internal val UPDATE_MIRROR_PREFIXES: List<String> = emptyList()

/**
 * 候选下载列表：恒为官方 Releases 直链，不拼接公共镜像前缀。
 */
internal fun downloadCandidates(officialUrl: String, @Suppress("UNUSED_PARAMETER") sha256: String?): List<String> =
    listOf(officialUrl)
