package com.bobvane.hongguotv.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.bobvane.hongguotv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** 检查更新 / 下载 APK / 拉起安装（走 GitHub Releases 最新版本）。 */
object Updater {
    private const val API = "https://api.github.com/repos/bobvane/hongguo-tv/releases/latest"

    data class Info(
        val version: String,   // 例如 v0.6.5
        val notes: String,
        val apkUrl: String,
        val size: Long,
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
                var url = ""; var size = 0L
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.optJSONObject(i) ?: continue
                        val name = a.optString("name")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            url = a.optString("browser_download_url")
                            size = a.optLong("size")
                            break
                        }
                    }
                }
                if (tag.isBlank() || url.isBlank()) return@runCatching null
                if (!isNewerVersion(tag, BuildConfig.VERSION_NAME)) null
                else Info(version = tag.removePrefix("v"), notes = notes.take(1500), apkUrl = url, size = size)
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

    /** 下载 APK 到 cacheDir/update/（支持 .part 续传）。 */
    suspend fun download(ctx: Context, info: Info, onProgress: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(ctx.applicationContext.cacheDir, "update").apply { mkdirs() }
        val dst = File(dir, "hongguo-tv-v${info.version}.apk")
        val tmp = File(dir, backName(dst) + ".part")
        var existing = if (tmp.exists()) tmp.length() else 0L
        val conn = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "hongguo-tv/${BuildConfig.VERSION_NAME}")
            if (existing > 0) setRequestProperty("Range", "bytes=$existing-")
        }
        try {
            conn.connect()
            val code = conn.responseCode
            if (code != 200 && code != 206) error("下载失败：HTTP $code")
            if (code == 200) existing = 0L
            val total = if (code == 206) existing + conn.contentLengthLong else conn.contentLengthLong
            conn.inputStream.use { input ->
                java.io.FileOutputStream(tmp, existing > 0).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = existing
                    var lastPct = -1
                    while (true) {
                        val r = input.read(buf)
                        if (r < 0) break
                        out.write(buf, 0, r)
                        done += r
                        if (total > 0) {
                            val pct = (done * 100 / total).toInt()
                            if (pct != lastPct && pct % 2 == 0) { lastPct = pct; onProgress(pct) }
                        }
                    }
                }
            }
            if (dst.exists()) dst.delete()
            if (!tmp.renameTo(dst)) { tmp.copyTo(dst, overwrite = true); tmp.delete() }
            onProgress(100)
            dst
        } finally {
            conn.disconnect()
        }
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
