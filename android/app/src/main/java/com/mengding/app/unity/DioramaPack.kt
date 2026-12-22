package com.mengding.app.unity

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Log
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipInputStream

/**
 * 世界地图「晨风岛」的资源包 assets/hd2d/worldmap.pak（zip：地图图片 + landmarks.json）。不联网。
 * 第一次用时解到 files/hd2d/worldmap/，换了新包（大小或校验值变了）再重解。
 * 五个大场景的数据在 Unity 自己的资源里（unity/Assets/PixelWorld），不经过这里。
 */
object DioramaPack {
    private const val TAG = "DioramaPack"
    const val WORLD = "worldmap"

    fun dir(ctx: Context, id: String) = File(ctx.filesDir, "hd2d/$id")

    /** 5.0.0 起不再用的旧小镇烘焙缓存（老版本解出来的，最多几十 MB），升级后清掉。别在主线程调 */
    fun cleanOld(ctx: Context) {
        runCatching { dir(ctx, "rikatown").deleteRecursively(); File(ctx.filesDir, "hd2d/rikatown.pak").delete() }
    }

    /** 确保 <id>（世界地图）已经解好（同步，耗时操作，别在主线程调） */
    @Synchronized
    fun ensure(ctx: Context, id: String): Boolean {
        val pak = ctx.assets.open("hd2d/$id.pak").use { it.readBytes() }
        val stamp = "${pak.size}-${crc(pak)}"
        val out = dir(ctx, id)
        val ready = File(out, "ready.json")
        if (ready.exists() && runCatching { JSONObject(ready.readText()).optString("stamp") }.getOrNull() == stamp) return true
        ready.delete()
        val t0 = SystemClock.elapsedRealtime()
        val tmp = File(out.parentFile, "$id.tmp")
        tmp.deleteRecursively(); tmp.mkdirs()
        val dims = JSONObject()
        ZipInputStream(pak.inputStream()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                if (e.isDirectory) continue
                val name = File(e.name).name
                val bytes = zip.readBytes()
                val base = name.substringBeforeLast('.')
                when {
                    name.endsWith(".webp") -> {
                        val (w, h) = webpToRgb(bytes, File(tmp, "$base.rgb"))
                        dims.put(base, JSONObject().put("w", w).put("h", h))
                    }
                    name.endsWith(".png") && !PngGray.isGray(bytes) -> File(tmp, name).writeBytes(bytes)   // 彩色 PNG（世界地图）原样放，App 直接解码
                    name.endsWith(".png") -> {
                        val png = PngGray.decode(bytes)
                        File(tmp, base + if (png.bitDepth == 16) ".rg" else ".r8").writeBytes(png.samples)
                        dims.put(base, JSONObject().put("w", png.width).put("h", png.height))
                    }
                    else -> File(tmp, name).writeBytes(bytes)
                }
            }
        }
        val ms = SystemClock.elapsedRealtime() - t0
        File(tmp, "ready.json").writeText(JSONObject().put("stamp", stamp).put("files", dims).put("unpackMs", ms).toString())
        out.deleteRecursively()
        if (!tmp.renameTo(out)) { tmp.copyRecursively(out, overwrite = true); tmp.deleteRecursively() }
        Log.i(TAG, "unpacked $id (${pak.size / 1024} KB) in $ms ms")
        return true
    }

    private fun crc(b: ByteArray) = CRC32().also { it.update(b) }.value

    /** WebP → RGB24 原始像素（上行在前），按 64 行一块转 */
    private fun webpToRgb(bytes: ByteArray, dst: File): Pair<Int, Int> {
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 })
            ?: error("webp decode failed: ${dst.name}")
        try {
            val w = bmp.width; val h = bmp.height
            BufferedOutputStream(FileOutputStream(dst), 1 shl 20).use { os ->
                val rows = 64
                val px = IntArray(w * rows)
                val rgb = ByteArray(w * rows * 3)
                var y = 0
                while (y < h) {
                    val n = minOf(rows, h - y)
                    bmp.getPixels(px, 0, w, 0, y, w, n)
                    argbToRgb(px, w * n, rgb)
                    os.write(rgb, 0, w * n * 3)
                    y += n
                }
            }
            return w to h
        } finally { bmp.recycle() }
    }

    /** ARGB_8888 整数像素 → RGB 字节（纯计算，单测覆盖） */
    fun argbToRgb(px: IntArray, count: Int, out: ByteArray) {
        var o = 0
        for (i in 0 until count) {
            val c = px[i]
            out[o] = (c shr 16).toByte(); out[o + 1] = (c shr 8).toByte(); out[o + 2] = c.toByte()
            o += 3
        }
    }
}

/**
 * 只认灰度（颜色类型 0）、不隔行的 PNG，8 位或 16 位。返回的 samples 是原始样本字节（16 位时大端：高字节在前），上行在前。
 * 纯 JVM 代码，单测直接跑。
 */
object PngGray {
    class Image(val width: Int, val height: Int, val bitDepth: Int, val samples: ByteArray)

    /** IHDR 里的颜色类型是 0（灰度） */
    fun isGray(png: ByteArray) = png.size > 33 && String(png, 12, 4, Charsets.US_ASCII) == "IHDR" && png[25].toInt() == 0

    fun decode(png: ByteArray): Image {
        require(png.size > 8 && png[1] == 'P'.code.toByte() && png[2] == 'N'.code.toByte() && png[3] == 'G'.code.toByte()) { "not a PNG" }
        var p = 8
        var w = 0; var h = 0; var depth = 0
        val idat = ByteArrayOutputStream()
        while (p + 8 <= png.size) {
            val len = int32(png, p); val type = String(png, p + 4, 4, Charsets.US_ASCII)
            val data = p + 8
            when (type) {
                "IHDR" -> {
                    w = int32(png, data); h = int32(png, data + 4); depth = png[data + 8].toInt() and 0xFF
                    val color = png[data + 9].toInt() and 0xFF; val interlace = png[data + 12].toInt()
                    require(color == 0 && (depth == 8 || depth == 16) && interlace == 0) { "unsupported PNG: color=$color depth=$depth interlace=$interlace" }
                }
                "IDAT" -> idat.write(png, data, len)
                "IEND" -> break
            }
            p = data + len + 4
        }
        require(w > 0 && h > 0) { "PNG without IHDR" }
        val bpp = depth / 8
        val stride = w * bpp
        val raw = inflate(idat.toByteArray(), (stride + 1) * h)
        val out = ByteArray(stride * h)
        var ri = 0
        for (y in 0 until h) {
            val filter = raw[ri++].toInt()
            val row = y * stride; val prev = row - stride
            for (x in 0 until stride) {
                val a = if (x >= bpp) out[row + x - bpp].toInt() and 0xFF else 0
                val b = if (y > 0) out[prev + x].toInt() and 0xFF else 0
                val c = if (y > 0 && x >= bpp) out[prev + x - bpp].toInt() and 0xFF else 0
                val v = raw[ri++].toInt() and 0xFF
                out[row + x] = when (filter) {
                    0 -> v
                    1 -> v + a
                    2 -> v + b
                    3 -> v + ((a + b) ushr 1)
                    4 -> v + paeth(a, b, c)
                    else -> error("bad PNG filter $filter")
                }.toByte()
            }
        }
        return Image(w, h, depth, out)
    }

    private fun paeth(a: Int, b: Int, c: Int): Int {
        val p = a + b - c
        val pa = Math.abs(p - a); val pb = Math.abs(p - b); val pc = Math.abs(p - c)
        return if (pa <= pb && pa <= pc) a else if (pb <= pc) b else c
    }

    private fun int32(b: ByteArray, i: Int) =
        (b[i].toInt() and 0xFF shl 24) or (b[i + 1].toInt() and 0xFF shl 16) or (b[i + 2].toInt() and 0xFF shl 8) or (b[i + 3].toInt() and 0xFF)

    private fun inflate(data: ByteArray, expected: Int): ByteArray {
        val inf = java.util.zip.Inflater()
        inf.setInput(data)
        val out = ByteArray(expected)
        var n = 0
        while (n < expected && !inf.finished()) {
            val k = inf.inflate(out, n, expected - n)
            if (k == 0 && (inf.needsInput() || inf.needsDictionary())) break
            n += k
        }
        inf.end()
        require(n == expected) { "PNG data short: $n / $expected" }
        return out
    }
}
