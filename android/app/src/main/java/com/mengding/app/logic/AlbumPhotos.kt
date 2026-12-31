package com.mengding.app.logic

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.mengding.app.data.ConfigState
import com.mengding.app.data.PetMemory
import com.mengding.app.data.Store
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt

/**
 * 回忆相册里的场景照片（1.4.0）：存到系统相册的同时，在 App 自己的目录里留一份小一点的。
 * 文件在 filesDir/album_photos，记录和文字回忆一起放在 ConfigState.album（photo = 文件名）。
 * 最多 [MAX] 张，满了就不再收、请用户自己清理，不会悄悄删旧的。注销账号时随整个数据目录一起删。
 */
object AlbumPhotos {
    const val MAX = 200
    /** 长边最多多少像素 */
    const val EDGE = 1280

    enum class Saved { OK, FULL, FAILED }

    // ---------------- 纯逻辑（单测覆盖） ----------------

    fun count(st: ConfigState): Int = st.album.count { it.photo.isNotEmpty() }

    /** 满了返回 null */
    fun added(st: ConfigState, m: PetMemory): ConfigState? = if (count(st) >= MAX) null else st.copy(album = st.album + m)

    /** 只删照片；文字回忆删了下次结算又会补上，所以不给删 */
    fun removed(st: ConfigState, key: String): ConfigState = st.copy(album = st.album.filterNot { it.key == key && it.photo.isNotEmpty() })

    /** 备份里不带照片 */
    fun without(st: ConfigState): ConfigState = if (count(st) == 0) st else st.copy(album = st.album.filter { it.photo.isEmpty() })

    /** 导入备份：文字回忆用备份里的，手机上已有的照片留着 */
    fun afterImport(backup: ConfigState, now: ConfigState): ConfigState = without(backup).let { b -> b.copy(album = b.album + now.album.filter { it.photo.isNotEmpty() }) }

    /** 缩到长边不超过 edge，只缩不放 */
    fun fit(w: Int, h: Int, edge: Int = EDGE): Pair<Int, Int> {
        val long = maxOf(w, h)
        if (long <= edge) return w to h
        return (w * edge.toFloat() / long).roundToInt().coerceAtLeast(1) to (h * edge.toFloat() / long).roundToInt().coerceAtLeast(1)
    }

    /** 解码时缩小几倍：缩完长边仍不小于 edge */
    fun sample(w: Int, h: Int, edge: Int): Int {
        var s = 1
        while (maxOf(w, h) / (s * 2) >= edge) s *= 2
        return s
    }

    // ---------------- 读写（都要在后台线程） ----------------

    private fun dir(ctx: Context) = File(ctx.filesDir, "album_photos")
    private fun file(ctx: Context, name: String) = File(dir(ctx), File(name).name)

    /** 先把文件写完整，再加记录；中间哪一步没成都不留半张 */
    fun save(ctx: Context, b: Bitmap, title: String): Saved {
        if (count(Store.cfg) >= MAX) return Saved.FULL
        val now = Time.now()
        val name = "${now}_${UUID.randomUUID().toString().take(8)}.jpg"
        val out = file(ctx, name); val tmp = File(dir(ctx), "$name.tmp")
        val ok = runCatching {
            dir(ctx).mkdirs()
            val (w, h) = fit(b.width, b.height)
            val small = if (w == b.width && h == b.height) b else Bitmap.createScaledBitmap(b, w, h, true)
            tmp.outputStream().use { check(small.compress(Bitmap.CompressFormat.JPEG, 85, it)) }
            check(tmp.renameTo(out))
        }.isSuccess
        if (!ok) { tmp.delete(); return Saved.FAILED }
        var kept = false
        Store.update { st ->
            val pet = PetSim.outing(st)
            val m = PetMemory("photo|$name", now, pet?.id ?: "", pet?.name ?: "", pet?.species ?: "", title, photo = name)
            added(st, m).also { kept = it != null } ?: st
        }
        if (!kept) out.delete()
        return if (kept) Saved.OK else Saved.FULL
    }

    /** 先去掉记录，再删文件 */
    fun delete(ctx: Context, m: PetMemory) {
        if (m.photo.isEmpty()) return
        Store.update { removed(it, m.key) }
        file(ctx, m.photo).delete()
    }

    /** 读一张，长边缩到 edge 上下；文件不在了返回 null */
    fun load(ctx: Context, name: String, edge: Int): Bitmap? = runCatching {
        val path = file(ctx, name).absolutePath
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, o)
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample(o.outWidth, o.outHeight, edge) })
    }.getOrNull()
}
