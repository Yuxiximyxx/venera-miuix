package com.venera.compose.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 候选下载顺序（批 1）。这条表钉的是方案文档 §1.2 那条硬规则，不是"拼字符串对不对"。
 *
 * 顺序与"什么时候不许有第二条"两件事都必须钉住：
 * - **官方永远在第一位**（可达就别换源）；
 * - **没有可信 sha256 就只许有官方这一条**。这条判式如果反过来写（无哈希时"照样试镜像，
 *   只是不校验"），就等于把 14 MB 可执行包的来源交给别人的域名 ——
 *   表现是"更新成功了"，而那可能不是我们的包。这种形状在本仓的叫法是假开关。
 */
class DownloadCandidatesTest {

    private val official =
        "https://github.com/Yuxiximyxx/venera-miuix/releases/download/v2.1.6-miuix/venera-miuix-2.1.6.apk"
    private val sha = "b".repeat(64)

    @Test
    fun `规范第8节只直连自有仓库GitHubReleases不走公共镜像`() {
        assertEquals(emptyList<String>(), UPDATE_MIRROR_PREFIXES)
        assertEquals(listOf(official), downloadCandidates(official, sha))
    }

    @Test
    fun `没有哈希也保持官方直链唯一`() {
        assertEquals(listOf(official), downloadCandidates(official, null))
        assertEquals(listOf(official), downloadCandidates(official, ""))
        assertEquals(listOf(official), downloadCandidates(official, "   "))
    }

    @Test
    fun `非 github 的直链不许被拼成任意代理`() {
        assertEquals(
            listOf("https://example.com/a.apk"),
            downloadCandidates("https://example.com/a.apk", sha),
        )
        assertEquals(
            listOf("http://github.com/a.apk"),
            downloadCandidates("http://github.com/a.apk", sha),
        )
    }
}
