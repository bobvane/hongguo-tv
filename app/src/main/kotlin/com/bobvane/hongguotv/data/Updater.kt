package com.bobvane.hongguotv.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.bobvane.hongguotv.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * 检查更新（GitHub Releases API 拿 tag/资产/说明/SHA-256）/
 * 下载 APK（直连 GitHub 优先；失败或过慢自动切 CF-OUG 加速网关；Range 续传 + SHA-256 校验）/拉起安装。
 */
object Updater {
    private const val API = "https://api.github.com/repos/bobvane/hongguo-tv/releases/latest"
    private const val PROBE_TIMEOUT_MS = 4_000
    private const val PROBE_MIN_SPEED_BPS = 200_000.0 // 低于 200KB/s 判定直连过慢，切加速

    data class Info(
        val version: String,    // 例如 1.0.0
        val notes: String,      // GitHub Release body（Markdown 更新说明）
        val browserUrl: String, // 原始 GitHub 下载地址（直连探测用）
        val gatewayUrl: String, // CF-OUG 加速地址（b64u tag）
        val size: Long,
        val tag: String = "",   // 原始 tag，例如 v1.0.0（令牌 scope 用原始 tag）
        val asset: String = "", // 资产文件名
        val sha256: String = "" // Release asset.digest 去掉 sha256: 前缀
    )

    private data class Source(
        val name: String,     // github / oug
        val url: String,
        val token: String? = null,
        val scope: String? = null,
        val tag: String = "",
        val asset: String = ""
    )

    private fun parseVersion(v: String): List<Int>? {
        val t = v.trim().removePrefix("v").removePrefix("V").substringBefore('-')
        val parts = t.split('.').mapNotNull { it.toIntOrNull() }
        if (parts.isEmpty()) return null
        return listOf(parts.getOrElse(0) { 0 }, parts.getOrElse(1) { 0 }, parts.getOrElse(2) { 0 })
    }

    private fun compare(a: List<Int>, b: List<Int>): Int {
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }

    /** 把 Release Markdown 更新说明拆成适合 TV 弹窗逐条展示的列表。 */
    fun parseReleaseNotes(raw: String): List<String> {
        val link = Regex("\\[([^]]+)\\]\\(https?://[^)]+\\)")
        return raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                var s = line.replace(Regex("^#+\\s*"), "")
                // 先清 Markdown 粗体，再剥条目符号；否则 **Full Changelog** 会被当成 `-` 项目符号削掉一个星号
                s = s.replace(Regex("\\*\\*(.*?)\\*\\*"), "$1").replace("`", "")
                s = s.replace(Regex("^([-*•]|\\d+[.)、])\\s+"), "")
                s = link.replace(s, "$1").trim().trimEnd('：', ':')
                if (s.isBlank()) return@mapNotNull null
                if (s.startsWith("Full Changelog", ignoreCase = true)) return@mapNotNull null
                if (s.matches(Regex("https?://\\S+"))) return@mapNotNull null
                if (s.matches(Regex("v?\\d+\\.\\d+\\.\\d+\\s*更新内容"))) return@mapNotNull null
                s
            }.take(14).toList()
    }

    /** 查询最新 Release；有新版本返回 Info，否则 null。 */
    suspend fun check(): Result<Info?> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(API).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 15_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "hongguo-tv/${BuildConfig.VERSION_NAME}")
            }
            try {
                conn.connect()
                if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val o = JSONObject(body)
                val tag = o.optString("tag_name")
                val notes = o.optString("body", "")
                val assets = o.optJSONArray("assets")
                var url = ""; var size = 0L; var sha256 = ""
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.optJSONObject(i) ?: continue
                        val name = a.optString("name")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            url = a.optString("browser_download_url")
                            size = a.optLong("size")
                            sha256 = a.optString("digest").removePrefix("sha256:")
                            break
                        }
                    }
                }
                if (tag.isBlank() || url.isBlank()) return@runCatching null
                if (!isNewerVersion(tag, BuildConfig.VERSION_NAME)) null
                else Info(
                    version = tag.removePrefix("v"),
                    notes = notes.take(4000),
                    browserUrl = url,
                    gatewayUrl = GhOugGateway.assetUrl(tag, url.substringAfterLast('/')),
                    size = size, tag = tag, asset = url.substringAfterLast('/'), sha256 = sha256
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun isNewerVersion(remote: String, current: String): Boolean {
        val r = parseVersion(remote) ?: return false
        val c = parseVersion(current) ?: return true
        return compare(r, c) > 0
    }

    /** 轻量探测直连 GitHub：4 秒超时 / 最低 200KB/s，不拉整包。 */
    private fun probeDirect(url: String): Boolean {
        val t0 = System.currentTimeMillis()
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = PROBE_TIMEOUT_MS
            readTimeout = PROBE_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Range", "bytes=0-1023")
            setRequestProperty("User-Agent", "hongguo-tv/${BuildConfig.VERSION_NAME}")
        }
        return try {
            conn.connect()
            val code = conn.responseCode
            if (code != 200 && code != 206) {
                Log.d("ohg", "update probe direct HTTP $code -> fallback")
                return false
            }
            val buf = ByteArray(1024)
            val n = conn.inputStream.use { it.read(buf) }.coerceAtLeast(0)
            val dt = (System.currentTimeMillis() - t0).coerceAtLeast(1)
            val speed = n * 1000.0 / dt
            val ok = n > 0 && dt <= PROBE_TIMEOUT_MS && speed >= PROBE_MIN_SPEED_BPS
            Log.d("ohg", "update probe direct code=$code bytes=$n ms=$dt speed=${speed.toInt()}B/s ok=$ok")
            ok
        } catch (t: Throwable) {
            Log.d("ohg", "update probe direct failed ${t.javaClass.simpleName}: ${t.message} -> fallback")
            false
        } finally {
            conn.disconnect()
        }
    }

    /** 打开下载连接：直连允许 CDN 302；网关只允许跟随自身域重定向，绝不把 Bearer 带去原始 GitHub。 */
    private fun openDownload(src: Source, rangeStart: Long): Pair<HttpURLConnection, Int> {
        var cur = src.url
        for (i in 0 until 5) {
            val conn = (URL(cur).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 25_000
                instanceFollowRedirects = src.name == "github"
                setRequestProperty("User-Agent", "hongguo-tv/${BuildConfig.VERSION_NAME}")
                if (src.token != null) setRequestProperty("Authorization", "Bearer ${src.token}")
                if (rangeStart > 0) setRequestProperty("Range", "bytes=$rangeStart-")
            }
            try {
                conn.connect()
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location") ?: error("网关重定向缺少 Location")
                    if (!loc.startsWith(GhOugGateway.BASE)) error("拒绝跟随非加速网关跳转")
                    conn.disconnect()
                    cur = loc
                    continue
                }
                return conn to code
            } catch (t: Throwable) {
                conn.disconnect()
                if (t is CancellationException) throw t
                throw t
            }
        }
        error("网关重定向次数过多")
    }

    /** 单一下载源执行（支持 .part 续传、401 刷新、416 全量、429/502/503 退避）。 */
    private suspend fun downloadFrom(src: Source, tmp: File, info: Info, onProgress: (Int) -> Unit) {
        var token = src.token
        var authRetried = false
        var rangeRetried = false
        var backoffAttempt = 0
        while (true) {
            var existing = if (tmp.exists()) tmp.length() else 0L
            if (info.size > 0 && existing >= info.size) { tmp.delete(); existing = 0L }
            val (conn, code) = openDownload(src.copy(token = token), existing)
            try {
                when (code) {
                    401 -> {
                        if (src.scope == null || authRetried) error("网关鉴权失败：刷新令牌后仍 401")
                        authRetried = true
                        GhOugGateway.TokenManager.invalidate(src.scope)
                        token = GhOugGateway.TokenManager.assetToken(src.tag, src.asset, force = true)
                        continue
                    }
                    416 -> {
                        if (rangeRetried) error("下载失败：HTTP 416 Range 越界")
                        rangeRetried = true
                        tmp.delete()
                        continue
                    }
                    429, 502, 503 -> {
                        val body = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
                        backoffAttempt++
                        if (backoffAttempt > 3) error("下载失败：HTTP $code ${GhOugGateway.errorMessage(body)}")
                        val waitMs = (conn.getHeaderField("Retry-After")?.toLongOrNull()?.times(1000L)
                            ?: (1000L shl (backoffAttempt - 1))).coerceAtMost(8000L)
                        Log.d("ohg", "update download ${src.name} HTTP $code backoff=${waitMs}ms attempt=$backoffAttempt")
                        delay(waitMs)
                        continue
                    }
                    200, 206 -> {
                        // 网关 HTTP/2 206 常不带 Content-Length，必须从 Content-Range 推算长度并核对起点
                        val rangeHdr = conn.getHeaderField("Content-Range")
                        val m = Regex("bytes\\s+(\\d+)-(\\d+)/(\\d+)").find(rangeHdr.orEmpty())
                        val cl = conn.contentLengthLong
                        val rangeStart = m?.groupValues?.getOrNull(1)?.toLongOrNull()
                        val rangeBytes = m?.let { it.groupValues[2].toLong() - it.groupValues[3].toLong() + 1 } ?: -1L
                        val serverTotal = m?.groupValues?.getOrNull(3)?.toLongOrNull()
                        if (serverTotal != null && info.size > 0 && serverTotal != info.size) {
                            error("下载失败：源声明大小不符（源 $serverTotal / Release ${info.size}）")
                        }
                        val append = code == 206 && rangeStart == existing && rangeStart != null
                        if (!append) existing = 0L
                        val chunkExpected = when {
                            rangeBytes > 0 -> rangeBytes
                            cl > 0 -> cl
                            else -> (info.size - existing).takeIf { it > 0 } ?: -1L
                        }
                        val expected = existing + chunkExpected
                        Log.d("ohg", "update download start src=${src.name} code=$code range=$existing chunk=$chunkExpected expected=$expected cr=$rangeHdr")
                        conn.inputStream.use { input ->
                            FileOutputStream(tmp, append).use { out ->
                                val buf = ByteArray(64 * 1024)
                                var done = existing
                                var lastPct = -1
                                while (true) {
                                    val r = input.read(buf)
                                    if (r < 0) break
                                    out.write(buf, 0, r)
                                    done += r
                                    if (expected > 0) {
                                        val pct = (done * 100 / expected).toInt()
                                        if (pct != lastPct && pct % 2 == 0) { lastPct = pct; onProgress(pct) }
                                    }
                                }
                                // 静默提前 EOF / 未授权续传导致超长，都不能当成下载完成，必须触发换源
                                if (expected > 0 && done != expected) {
                                    error("下载失败：HTTP 流长度不符（已收 $done / 应有 $expected）")
                                }
                            }
                        }
                        return
                    }
                    else -> {
                        val body = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
                        error("下载失败：HTTP $code ${GhOugGateway.errorMessage(body)}")
                    }
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    /** 下载 APK 到 cacheDir/update/：CF-OUG 优先、直连兜底；跨源重试 + Content-Length/大小/SHA-256 强校验。 */
    suspend fun download(ctx: Context, info: Info, onProgress: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(ctx.applicationContext.cacheDir, "update").apply { mkdirs() }
        val tag = info.tag.ifBlank { "v${info.version}" }
        val asset = info.asset.ifBlank { info.gatewayUrl.substringAfterLast('/') }
        val dst = File(dir, "hongguo-tv-v${info.version}.apk")
        val tmp = File(dir, backName(dst) + ".part")
        val scope = GhOugGateway.TokenManager.assetScope(tag, asset)
        val gatewayUrl = info.gatewayUrl.ifBlank { GhOugGateway.assetUrl(tag, asset) }

        val directOk = info.browserUrl.isNotBlank() && probeDirect(info.browserUrl)
        val sources = mutableListOf<Source>()
        // 国内电视网络用网关优先（更稳更快），直连作为兜底；网关失败后再刷新令牌重试一轮
        sources += Source("oug", gatewayUrl,
            token = GhOugGateway.TokenManager.assetToken(tag, asset),
            scope = scope, tag = tag, asset = asset)
        if (directOk) sources += Source("github", info.browserUrl)
        GhOugGateway.TokenManager.invalidate(scope)
        sources += Source("oug", gatewayUrl,
            token = GhOugGateway.TokenManager.assetToken(tag, asset, force = true),
            scope = scope, tag = tag, asset = asset)

        var lastErr: Throwable? = null
        for (src in sources) {
            try {
                downloadFrom(src, tmp, info, onProgress)
                val actual = tmp.length()
                if (info.size > 0 && actual != info.size) {
                    // 短包保留 .part 供下一源 Range 续传；超长包说明内容错位，删掉重来
                    if (actual > info.size) tmp.delete()
                    error("下载失败：文件大小不符（期望 ${info.size}，实际 $actual）")
                }
                if (info.sha256.isNotBlank()) {
                    val md = MessageDigest.getInstance("SHA-256")
                    tmp.inputStream().use { inp ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = inp.read(buf)
                            if (n < 0) break
                            md.update(buf, 0, n)
                        }
                    }
                    val hex = md.digest().joinToString("") { "%02x".format(it) }
                    if (!hex.equals(info.sha256, ignoreCase = true)) {
                        tmp.delete()
                        error("下载失败：SHA-256 校验不通过")
                    }
                }
                if (dst.exists()) dst.delete()
                if (!tmp.renameTo(dst)) { tmp.copyTo(dst, overwrite = true); tmp.delete() }
                onProgress(100)
                Log.d("ohg", "update download ok src=${src.name} tag=$tag size=$actual sha256=${info.sha256.take(12)}")
                return@withContext dst
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                lastErr = t
                Log.d("ohg", "update source ${src.name} failed: ${t.message}")
            }
        }
        throw lastErr ?: error("没有可用的下载源")
    }

    private fun backName(f: File): String = f.name.removeSuffix(".apk")

    /** 拉起系统安装器（需 REQUEST_INSTALL_PACKAGES 权限 + FileProvider）。 */
    fun install(ctx: Context, apk: File) {
        val uri: Uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", apk)
        val i = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(i)
    }
}
