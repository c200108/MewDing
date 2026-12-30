package com.mengding.app.logic

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

/** 场景里的位置：离西南角往东 x 米、往北 y 米（Unity 的 PwScene.Coord 算好发来） */
data class Coord(val x: Int, val y: Int) {
    override fun toString() = "($x, $y)"
    companion object {
        /** "72,37" → 坐标；格式不对是 null */
        fun parse(s: String?): Coord? = s?.split(',')?.takeIf { it.size == 2 }?.map { it.trim().toIntOrNull() ?: return null }?.let { Coord(it[0], it[1]) }
    }
}

/** 首页场景拍照：四种相框，写上日期和地点。照片里只有场景和宠物，不带任何健康记录 */
object Photo {
    enum class Frame { WHITE, FILM, NOTE, PIXEL }

    fun nameOf(f: Frame) = when (f) { Frame.WHITE -> tr("拍立得"); Frame.FILM -> tr("胶片"); Frame.NOTE -> tr("手账"); Frame.PIXEL -> tr("像素") }

    /** 照片下面那行字。at = 要写上的坐标，不写是 null */
    fun caption(base: String, at: Coord?): String = if (at == null) base else "$base $at"

    /** 照片在画布上的位置和画布大小：边宽都按照片宽度算，横图竖图都合适 */
    class Layout(val w: Int, val h: Int, val x: Int, val y: Int, val text: Float, val baseline: Float)

    fun layout(f: Frame, pw: Int, ph: Int): Layout {
        val u = minOf(pw, ph) / 100f
        val side = (when (f) { Frame.WHITE -> 6f; Frame.FILM -> 3f; Frame.NOTE -> 7f; Frame.PIXEL -> 6f } * u).toInt()
        val top = (when (f) { Frame.FILM -> 11f; Frame.NOTE -> 9f; else -> 6f } * u).toInt()
        val bottom = (when (f) { Frame.FILM -> 11f; else -> 18f } * u).toInt()
        val h = ph + top + bottom
        val size = (if (f == Frame.FILM) 4f else 6f) * u
        return Layout(pw + side * 2, h, side, top, size, h - bottom / 2f + size * .35f)
    }

    fun render(src: Bitmap, f: Frame, caption: String): Bitmap {
        val l = layout(f, src.width, src.height)
        val out = Bitmap.createBitmap(l.w, l.h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val u = minOf(src.width, src.height) / 100f
        val box = RectF(l.x.toFloat(), l.y.toFloat(), (l.x + src.width).toFloat(), (l.y + src.height).toFloat())
        c.drawColor(when (f) { Frame.WHITE -> 0xFFFDFBF6.toInt(); Frame.FILM -> 0xFF1E1B1C.toInt(); Frame.NOTE -> 0xFFF7EBD3.toInt(); Frame.PIXEL -> 0xFFB47A4C.toInt() })
        when (f) {
            Frame.FILM -> {          // 上下两排齿孔
                p.color = 0xFFF3EDE2.toInt()
                val n = (l.w / (7f * u)).toInt().coerceAtLeast(4); val step = l.w / n.toFloat()
                for (i in 0 until n) for (y in listOf(3f * u, l.h - 6f * u)) c.drawRoundRect(RectF(step * (i + .28f), y, step * (i + .72f), y + 3f * u), u * .7f, u * .7f, p)
            }
            Frame.NOTE -> {          // 横格纸
                p.color = 0xFFE6D3B1.toInt(); p.strokeWidth = maxOf(1f, u * .25f)
                var y = 5f * u; while (y < l.h) { c.drawLine(0f, y, l.w.toFloat(), y, p); y += 5f * u }
            }
            Frame.PIXEL -> {         // 方块拼的木框
                val s = 1.5f * u
                p.isAntiAlias = false
                p.color = 0xFF7A4A33.toInt(); c.drawRect(0f, 0f, l.w.toFloat(), s, p); c.drawRect(0f, l.h - s, l.w.toFloat(), l.h.toFloat(), p); c.drawRect(0f, 0f, s, l.h.toFloat(), p); c.drawRect(l.w - s, 0f, l.w.toFloat(), l.h.toFloat(), p)
                c.drawRect(box.left - s, box.top - s, box.right + s, box.bottom + s, p)
                p.color = 0xFFDDA66C.toInt(); c.drawRect(s, s, l.w - s, s * 2, p); c.drawRect(s, s, s * 2, l.h - s, p)
            }
            Frame.WHITE -> Unit
        }
        c.drawBitmap(src, Rect(0, 0, src.width, src.height), box, null)
        if (f == Frame.NOTE) {       // 两角贴纸胶带
            for ((x, a, col) in listOf(Triple(box.left + 9 * u, -28f, 0xCCF2A7B5.toInt()), Triple(box.right - 9 * u, 28f, 0xCC9CCFC0.toInt()))) {
                c.save(); c.rotate(a, x, box.top); p.color = col; c.drawRect(x - 11 * u, box.top - 3 * u, x + 11 * u, box.top + 3 * u, p); c.restore()
            }
        }
        p.isAntiAlias = true
        p.color = when (f) { Frame.FILM -> 0xFFF2B75A.toInt(); Frame.PIXEL -> 0xFFFFF3DC.toInt(); else -> 0xFF5B4A44.toInt() }
        p.typeface = Typeface.create(com.mengding.app.ui.AppFonts.typeface ?: Typeface.DEFAULT, Typeface.BOLD); p.textAlign = Paint.Align.CENTER; p.textSize = l.text
        val max = l.w * .9f
        if (p.measureText(caption) > max) p.textSize *= max / p.measureText(caption)
        // 胶片的字写在下面齿孔和照片之间
        val y = if (f == Frame.FILM) box.bottom + 4f * u else l.baseline
        c.drawText(caption, l.w / 2f, y, p)
        return out
    }

    private fun fileName() = "MewDing_" + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")) + ".jpg"

    /** 存进相册的「萌叮」相簿；安卓 10 起往相册存自己的图不需要权限 */
    fun save(ctx: Context, b: Bitmap): Boolean {
        val cr = ctx.contentResolver
        val v = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName()); put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/MewDing"); put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri: Uri = runCatching { cr.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v) }.getOrNull() ?: return false
        val ok = runCatching { cr.openOutputStream(uri)!!.use { b.compress(Bitmap.CompressFormat.JPEG, 94, it) } }.getOrDefault(false)
        if (ok) cr.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null) else runCatching { cr.delete(uri, null, null) }
        return ok
    }

    /** 分享用的临时文件放在 cache/share，过一小时自动清 */
    fun shareIntent(ctx: Context, b: Bitmap): Intent? = runCatching {
        val f = File(File(ctx.cacheDir, "share").apply { mkdirs() }, fileName())
        f.outputStream().use { check(b.compress(Bitmap.CompressFormat.JPEG, 94, it)) }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.share", f)
        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri(null, uri) }, tr("分享照片"))
    }.getOrNull()
}
