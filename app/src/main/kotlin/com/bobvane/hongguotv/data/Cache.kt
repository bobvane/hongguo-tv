package com.bobvane.hongguotv.data

import android.content.Context
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * 页面级缓存（接口 JSON）：内存 + 磁盘（filesDir/hgcache/<key>.json）。
 *
 * 清理规则（参考主流 TV 客户端）：
 *  - TTL：每条业务自己定（5 分钟 ~ 6 小时），过期后下次请求重新拉取；
 *  - 断网/失败兜底：TTL 过期仍可回退旧数据（getStale）；
 *  - 容量上限：最多 400 条 / 8 MB，超出按最旧写入/修改时间删到上限内；
 *  - 过期清理：启动时删掉 7 天没动过的缓存文件；
 *  - 设置页可手动「清除页面缓存」。
 */
object Cache {
    private val mem = ConcurrentHashMap<String, Pair<String, Long>>()
    @Volatile private var dir: File? = null

    const val MAX_ENTRIES = 400
    const val MAX_BYTES = 8L * 1024 * 1024
    const val EXPIRE_MS = 7L * 24 * 3600 * 1000

    fun init(ctx: Context) {
        val d = File(ctx.applicationContext.filesDir, "hgcache")
        runCatching { d.mkdirs() }
        dir = d
    }

    private fun fileOf(key: String): File? {
        val d = dir ?: return null
        val safe = key.replace(Regex("[^A-Za-z0-9_.-]"), "_").take(120)
        return File(d, "$safe.json")
    }

    fun put(key: String, json: String) {
        val now = System.currentTimeMillis()
        mem[key] = json to now
        runCatching { fileOf(key)?.writeText(json) }
        runCatching { enforceLimit() }
    }

    /** ttlMs 内有效；过期返回 null。 */
    fun get(key: String, ttlMs: Long): String? {
        val m = mem[key]
        if (m != null && System.currentTimeMillis() - m.second <= ttlMs) return m.first
        val f = fileOf(key) ?: return null
        if (!f.exists()) return null
        val age = System.currentTimeMillis() - f.lastModified()
        if (age > ttlMs) return null
        return runCatching { f.readText() }.getOrNull()?.also { mem[key] = it to f.lastModified() }
    }

    /** 不管过期与否的旧数据（网络失败时兜底）。 */
    fun getStale(key: String): String? {
        mem[key]?.let { return it.first }
        val f = fileOf(key) ?: return null
        if (!f.exists()) return null
        return runCatching { f.readText() }.getOrNull()?.also { mem[key] = it to f.lastModified() }
    }

    /** 启动清理：删掉超过 EXPIRE_MS 没更新的缓存文件。 */
    fun pruneOld(expireMs: Long = EXPIRE_MS) {
        val d = dir ?: return
        val now = System.currentTimeMillis()
        runCatching {
            d.listFiles()?.forEach { f ->
                if (now - f.lastModified() > expireMs) {
                    f.delete()
                    mem.remove(f.name.removeSuffix(".json"))
                }
            }
        }
    }

    /** 容量上限：文件数 > MAX_ENTRIES 或总大小 > MAX_BYTES 时，删最久没更新的。 */
    fun enforceLimit() {
        val d = dir ?: return
        val files = d.listFiles()?.filter { it.isFile } ?: return
        var total = files.sumOf { it.length() }
        var count = files.size
        if (count <= MAX_ENTRIES && total <= MAX_BYTES) return
        val sorted = files.sortedBy { it.lastModified() }
        for (f in sorted) {
            if (count <= MAX_ENTRIES && total <= MAX_BYTES) break
            val len = f.length()
            if (f.delete()) {
                count--; total -= len
                mem.remove(f.name.removeSuffix(".json"))
            }
        }
    }

    data class Stats(val entries: Int, val bytes: Long)

    fun stats(): Stats {
        val d = dir ?: return Stats(0, 0)
        val files = d.listFiles()?.filter { it.isFile } ?: emptyList()
        return Stats(files.size, files.sumOf { it.length() })
    }

    fun clear() {
        mem.clear()
        runCatching { dir?.listFiles()?.forEach { it.delete() } }
    }
}
