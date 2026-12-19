package com.bobvane.hongguotv.data

import android.content.Context
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * 页面级缓存（接口 JSON）：内存 + 磁盘（filesDir/hgcache/<菜单>/<key>.json）。
 * 每个菜单一个子目录：discover / search / hotsearch / rank / filterpanel / filter / new / series / eps / seasons / rec。
 *
 * 规则：
 *  - 缓存优先：目录里有内容就立即显示（哪怕已过期），后台拉网络更新后再刷新界面（SWR）；
 *  - 容量上限：最多 400 条 / 8 MB，超出按最旧写入删；
 *  - 启动清理：删掉 7 天没更新的文件；
 *  - 设置页可手动「清除页面缓存」。
 */
object Cache {
    private val mem = ConcurrentHashMap<String, Pair<String, Long>>()
    @Volatile private var dir: File? = null

    const val MAX_ENTRIES = 400
    const val MAX_BYTES = 8L * 1024 * 1024
    const val EXPIRE_MS = 7L * 24 * 3600 * 1000
    /** 参考爱奇艺：剩余存储 < 100MB 时不写缓存/不预取。 */
    const val FREE_SPACE_MIN = 100L * 1024 * 1024
    @Volatile private var appDir: File? = null

    fun init(ctx: Context) {
        val files = ctx.applicationContext.filesDir
        appDir = files
        // 缓存结构升级（v2：按菜单分目录 + 单条裁剪）；旧目录直接清空
        runCatching { File(files, "hgcache").deleteRecursively() }
        val d = File(files, "hgcache_v2")
        runCatching { d.mkdirs() }
        dir = d
    }

    fun canWrite(): Boolean {
        val d = appDir ?: return false
        return runCatching { d.usableSpace >= FREE_SPACE_MIN }.getOrDefault(true)
    }

    /** 菜单子目录名：key 的第一段（如 rank_xxx -> rank）。 */
    private fun bucketOf(key: String): String {
        val b = key.substringBefore('_').ifBlank { "misc" }
        return b.replace(Regex("[^A-Za-z0-9-]"), "").ifBlank { "misc" }
    }

    private fun fileOf(key: String): File? {
        val d = dir ?: return null
        val sub = File(d, bucketOf(key)).apply { runCatching { mkdirs() } }
        val safe = key.replace(Regex("[^A-Za-z0-9_.-]"), "_").take(120)
        return File(sub, "$safe.json")
    }

    private fun allFiles(root: File? = dir): List<File> {
        val d = root ?: return emptyList()
        if (!d.exists()) return emptyList()
        return (d.listFiles() ?: emptyArray()).flatMap { f ->
            if (f.isDirectory) (f.listFiles()?.filter { it.isFile } ?: emptyList()) else listOf(f)
        }
    }

    fun put(key: String, json: String) {
        if (!canWrite()) return // 空间不足：不写盘（内存照常）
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

    /** 不管过期与否的旧数据（缓存优先显示 / 网络失败兜底）。 */
    fun getStale(key: String): String? {
        mem[key]?.let { return it.first }
        val f = fileOf(key) ?: return null
        if (!f.exists()) return null
        return runCatching { f.readText() }.getOrNull()?.also { mem[key] = it to f.lastModified() }
    }

    /** 启动清理：删掉超过 EXPIRE_MS 没更新的缓存文件，并顺手补上上限约束。 */
    fun pruneOld(expireMs: Long = EXPIRE_MS) {
        val d = dir ?: return
        val now = System.currentTimeMillis()
        runCatching {
            for (f in allFiles(d)) {
                if (now - f.lastModified() > expireMs) {
                    f.delete()
                    mem.remove(f.name.removeSuffix(".json"))
                }
            }
            enforceLimit()
        }
    }

    /** 容量上限：文件数 > MAX_ENTRIES 或总大小 > MAX_BYTES 时，删最久没更新的。 */
    fun enforceLimit() {
        val files = allFiles()
        if (files.isEmpty()) return
        var total = files.sumOf { it.length() }
        var count = files.size
        if (count <= MAX_ENTRIES && total <= MAX_BYTES) return
        for (f in files.sortedBy { it.lastModified() }) {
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
        val files = allFiles()
        return Stats(files.size, files.sumOf { it.length() })
    }

    fun clear() {
        mem.clear()
        val d = dir ?: return
        runCatching { d.listFiles()?.forEach { it.deleteRecursively() } }
    }
}
