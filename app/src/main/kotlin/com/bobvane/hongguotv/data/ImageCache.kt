package com.bobvane.hongguotv.data

import android.content.Context
import coil.Coil
import java.io.File

/** 图片缓存（Coil 默认落在 cacheDir/image_cache），纳入设置页统计与清理。 */
object ImageCache {
    fun dir(ctx: Context): File = File(ctx.applicationContext.cacheDir, "image_cache")

    fun stats(ctx: Context): Pair<Int, Long> {
        val files = dir(ctx).listFiles() ?: emptyArray()
        return files.size to files.sumOf { it.length() }
    }

    fun clear(ctx: Context) {
        runCatching { dir(ctx).listFiles()?.forEach { it.deleteRecursively() } }
        runCatching { Coil.imageLoader(ctx.applicationContext).memoryCache?.clear() }
        runCatching { Coil.imageLoader(ctx.applicationContext).diskCache?.clear() }
    }
}
