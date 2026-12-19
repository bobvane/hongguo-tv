package com.bobvane.hongguotv.data

import android.content.Context
import java.io.File

/**
 * 播放缓存（预缓存的剧集 mp4，位于 cacheDir/play/<集id>_<清晰度>.mp4）。
 *
 * 清理规则（参考腾讯视频/爱奇艺等 TV 端离线+播放缓存策略）：
 *  - 只保留「正在看的这一集 + 预缓存的下一集」，切换剧集后其余文件立即删除；
 *  - 总大小上限 1.5 GB：超出时按最后修改时间从最旧删起；
 *  - 启动时清理 72 小时前的残留文件（含中途退出留下的 .enc 半成品）；
 *  - 设置页「清除播放缓存」可一键清空并显示当前占用。
 */
object PlayCache {
    const val MAX_BYTES = 1536L * 1024 * 1024
    const val STALE_MS = 72L * 3600 * 1000

    fun dir(ctx: Context): File = File(ctx.applicationContext.cacheDir, "play").apply { mkdirs() }

    /** 参考爱奇艺：剩余空间 < 100MB 时不预缓存下一集。 */
    fun hasFreeSpace(ctx: Context): Boolean =
        runCatching { ctx.applicationContext.filesDir.usableSpace >= Cache.FREE_SPACE_MIN }.getOrDefault(true)

    /** 保留 keepIds 对应的剧集文件（当前集 + 下一集），其余删除；再按大小上限清理。 */
    fun cleanup(dir: File, keepIds: Set<String>, maxBytes: Long = MAX_BYTES) {
        runCatching {
            val files = dir.listFiles()?.filter { it.isFile } ?: return
            for (f in files) {
                val id = f.name.substringBefore('_')
                if (id !in keepIds) f.delete()
            }
            enforceSize(dir, maxBytes)
        }
    }

    fun enforceSize(dir: File, maxBytes: Long = MAX_BYTES) {
        val files = dir.listFiles()?.filter { it.isFile }?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (f in files) {
            if (total <= maxBytes) break
            val len = f.length()
            if (f.delete()) total -= len
        }
    }

    /** 启动清理：删掉 72 小时前的残留 + 超限清理。 */
    fun housekeeping(ctx: Context) {
        runCatching {
            val d = dir(ctx)
            val now = System.currentTimeMillis()
            d.listFiles()?.filter { it.isFile }?.forEach { f ->
                if (now - f.lastModified() > STALE_MS) f.delete()
            }
            enforceSize(d)
        }
    }

    fun stats(ctx: Context): Pair<Int, Long> {
        val files = dir(ctx).listFiles()?.filter { it.isFile } ?: emptyList()
        return files.size to files.sumOf { it.length() }
    }

    fun clear(ctx: Context) {
        runCatching { dir(ctx).listFiles()?.forEach { it.delete() } }
    }
}
