package com.bobvane.hongguotv.data

import android.util.Log
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 红果的 MP4 是 CENC（scheme = cenc，AES-CTR，每 sample 8 字节 IV，无 subsample 映射）：
 *  moov 里 tenc=1（isProtected）、senc 每 sample 一个 8 字节 IV，样本数据在 mdat。
 * ExoPlayer 的 progressive MP4 提取器不管 CENC，所以这里自己解密到本地文件再交给播放器。
 * 说明：结构参考 NAS 上验证过的 Python 原型（docs/ 未入库；见聊天记录 2026-12-18）。
 */
object CencDecryptor {

    private class Box(val type: String, val start: Int, val size: Int, val hdr: Int)

    private fun boxes(b: ByteArray, from: Int, to: Int): List<Box> {
        val out = ArrayList<Box>()
        var p = from
        while (p + 8 <= to) {
            var size = u32(b, p)
            val type = String(b, p + 4, 4, Charsets.US_ASCII)
            var hdr = 8
            if (size == 1) {
                if (p + 16 > to) break
                size = (u32(b, p + 8).toLong() shl 32 or u32(b, p + 12).toLong()).toInt()
                hdr = 16
            } else if (size == 0) {
                size = to - p
            }
            if (size < 8 || p + size > to) break
            out.add(Box(type, p, size, hdr))
            p += size
        }
        return out
    }

    private fun children(b: ByteArray, box: Box): List<Box> = boxes(b, box.start + box.hdr, box.start + box.size)

    private fun u32(b: ByteArray, p: Int): Int =
        ((b[p].toInt() and 0xFF) shl 24) or ((b[p + 1].toInt() and 0xFF) shl 16) or
            ((b[p + 2].toInt() and 0xFF) shl 8) or (b[p + 3].toInt() and 0xFF)

    private class Track(val sizes: IntArray, val samplesPerChunk: List<Triple<Int, Int, Int>>, val chunks: LongArray, val ivs: List<ByteArray>)

    private fun findStbl(b: ByteArray, trak: Box): Box? {
        for (c in children(b, trak)) {
            if (c.type == "mdia" || c.type == "minf" || c.type == "stbl") {
                if (c.type == "stbl") return c
                val r = findStbl(b, c)
                if (r != null) return r
            }
        }
        return null
    }

    private fun parseTrack(b: ByteArray, trak: Box): Track? {
        val stbl = findStbl(b, trak) ?: return null
        val kids = children(b, stbl).associateBy { it.type }

        // stsz
        val stsz = kids["stsz"] ?: return null
        var q = stsz.start + stsz.hdr + 4
        val sampleSize = u32(b, q); val sampleCount = u32(b, q + 4); q += 8
        val sizes = IntArray(sampleCount)
        if (sampleSize != 0) {
            java.util.Arrays.fill(sizes, sampleSize)
        } else {
            for (i in 0 until sampleCount) sizes[i] = u32(b, q + 4 * i)
        }

        // stsc
        val stscBox = kids["stsc"] ?: return null
        q = stscBox.start + stscBox.hdr + 4
        val stscN = u32(b, q); q += 4
        val stsc = ArrayList<Triple<Int, Int, Int>>(stscN)
        for (i in 0 until stscN) {
            stsc.add(Triple(u32(b, q), u32(b, q + 4), u32(b, q + 8))); q += 12
        }

        // stco / co64
        val chunks: LongArray
        if (kids["stco"] != null) {
            val c = kids["stco"]!!
            q = c.start + c.hdr + 4
            val n = u32(b, q); q += 4
            chunks = LongArray(n) { u32(b, q + 4 * it).toLong() and 0xFFFFFFFFL }
        } else if (kids["co64"] != null) {
            val c = kids["co64"]!!
            q = c.start + c.hdr + 4
            val n = u32(b, q); q += 4
            chunks = LongArray(n) {
                ((u32(b, q + 8 * it).toLong() shl 32) or (u32(b, q + 8 * it + 4).toLong() and 0xFFFFFFFFL))
            }
        } else return null

        // senc
        val ivs = ArrayList<ByteArray>()
        val senc = kids["senc"]
        if (senc != null) {
            q = senc.start + senc.hdr
            val version = b[q].toInt() and 0xFF
            val flags = ((b[q + 1].toInt() and 0xFF) shl 16) or ((b[q + 2].toInt() and 0xFF) shl 8) or (b[q + 3].toInt() and 0xFF)
            q += 4
            val cnt = u32(b, q); q += 4
            val ivLen = if (version == 0) 8 else 16
            val subsample = (flags and 2) != 0
            for (i in 0 until cnt) {
                if (q + ivLen > b.size) break
                ivs.add(b.copyOfRange(q, q + ivLen)); q += ivLen
                if (subsample) {
                    val sc = ((b[q].toInt() and 0xFF) shl 8) or (b[q + 1].toInt() and 0xFF); q += 2
                    q += sc * 6
                }
            }
        }
        return Track(sizes, stsc, chunks, ivs)
    }

    private fun sampleOffsets(t: Track): List<Long> {
        val offs = ArrayList<Long>(t.sizes.size)
        var si = 0
        t.samplesPerChunk.forEachIndexed { ei, (firstChunk, spc, _) ->
            val lastChunk = if (ei + 1 < t.samplesPerChunk.size) t.samplesPerChunk[ei + 1].first - 1 else t.chunks.size
            for (ci in (firstChunk - 1) until lastChunk) {
                var off = t.chunks[ci]
                for (k in 0 until spc) {
                    if (si >= t.sizes.size) return offs
                    offs.add(off); off += t.sizes[si]; si++
                }
            }
        }
        return offs
    }

    /** 只读取顶层的 moov box（几 KB~几 MB），不把整个视频读进内存。 */
    private fun readMoov(src: File): ByteArray? {
        RandomAccessFile(src, "r").use { raf ->
            val len = raf.length()
            var pos = 0L
            val hdr = ByteArray(16)
            while (pos + 8 <= len) {
                raf.seek(pos)
                raf.readFully(hdr, 0, 8)
                var size = u32(hdr, 0).toLong() and 0xFFFFFFFFL
                val type = String(hdr, 4, 4, Charsets.US_ASCII)
                var hdrLen = 8L
                if (size == 1L) {
                    if (pos + 16 > len) break
                    raf.readFully(hdr, 8, 8)
                    size = (u32(hdr, 8).toLong() shl 32) or (u32(hdr, 12).toLong() and 0xFFFFFFFFL)
                    hdrLen = 16L
                } else if (size == 0L) {
                    size = len - pos
                }
                if (size < hdrLen || pos + size > len) break
                if (type == "moov") {
                    if (size > 64L * 1024 * 1024) return null
                    val b = ByteArray(size.toInt())
                    raf.seek(pos)
                    raf.readFully(b)
                    return b
                }
                pos += size
            }
        }
        return null
    }

    /** 流式解密到 dst；返回是否成功。src 不会被修改。内存峰值只有最大样本大小（几百 KB），不再整文件读入堆。 */
    fun decrypt(src: File, dst: File, keyHex: String): Boolean {
        return try {
            val key = hexToBytes(keyHex)
            if (key.size != 16) return false
            val t0 = System.currentTimeMillis()
            val moovBytes = readMoov(src) ?: return false
            val top = boxes(moovBytes, 0, moovBytes.size)
            val moov = top.firstOrNull { it.type == "moov" } ?: return false
            val keySpec = SecretKeySpec(key, "AES")
            val cipher = Cipher.getInstance("AES/CTR/NoPadding")

            // 1) 顺序拷贝 src -> dst（256KB 缓冲，顺序 I/O）
            if (dst.exists()) dst.delete()
            FileInputStream(src).use { ins ->
                FileOutputStream(dst).use { outs ->
                    val copyBuf = ByteArray(256 * 1024)
                    while (true) {
                        val n = ins.read(copyBuf)
                        if (n < 0) break
                        outs.write(copyBuf, 0, n)
                    }
                }
            }
            val total = dst.length()

            // 2) 解析每轨的样本信息，按样本原地解密（复用同一块缓冲）
            val trackList = ArrayList<Track>()
            var maxSample = 0
            for (trak in children(moovBytes, moov).filter { it.type == "trak" }) {
                val t = parseTrack(moovBytes, trak) ?: continue
                if (t.ivs.isEmpty()) continue
                trackList.add(t)
                for (sz in t.sizes) if (sz > maxSample) maxSample = sz
            }
            if (maxSample <= 0 || maxSample > 64 * 1024 * 1024) return false
            val inBuf = ByteArray(maxSample)
            val outBuf = ByteArray(maxSample)
            var decrypted = 0
            RandomAccessFile(dst, "rw").use { raf ->
                for (t in trackList) {
                    val offs = sampleOffsets(t)
                    val n = minOf(offs.size, t.ivs.size)
                    for (i in 0 until n) {
                        val off = offs[i]
                        val size = t.sizes[i]
                        if (size <= 0 || size > maxSample) continue
                        if (off < 0 || off + size > total) continue
                        raf.seek(off)
                        raf.readFully(inBuf, 0, size)
                        val iv = ByteArray(16)
                        System.arraycopy(t.ivs[i], 0, iv, 0, t.ivs[i].size.coerceAtMost(16))
                        cipher.init(Cipher.DECRYPT_MODE, keySpec, IvParameterSpec(iv))
                        val outLen = cipher.doFinal(inBuf, 0, size, outBuf, 0)
                        raf.seek(off)
                        raf.write(outBuf, 0, outLen)
                        decrypted++
                    }
                }
            }
            Log.d("ohg", "CENC decrypted samples=$decrypted -> ${dst.name} (${dst.length()} bytes, ${System.currentTimeMillis() - t0}ms)")
            true
        } catch (e: Throwable) {
            Log.d("ohg", "CENC decrypt failed: $e")
            try { dst.delete() } catch (_: Throwable) {}
            false
        }
    }

    private fun hexToBytes(s: String): ByteArray {
        val out = ByteArray(s.length / 2)
        for (i in out.indices) out[i] = s.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        return out
    }
}
