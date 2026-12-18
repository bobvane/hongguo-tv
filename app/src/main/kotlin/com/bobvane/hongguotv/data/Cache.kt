package com.bobvane.hongguotv.data

import android.content.Context
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** 轻量本地缓存：内存 + 磁盘（filesDir/hgcache/<key>.json）。断网时可用旧数据兜底。 */
object Cache {
    private val mem = ConcurrentHashMap<String, Pair<String, Long>>()
    @Volatile private var dir: File? = null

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

    fun clear() {
        mem.clear()
        runCatching { dir?.listFiles()?.forEach { it.delete() } }
    }
}
