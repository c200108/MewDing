package com.mengding.app.pet

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory

/**
 * 气泡里的像素表情：assets/emotes/<物种>.png，6 列表情（顺序见 logic.Emote）× 4 行动画帧，每格 56×56。
 * 由美术/表情/<物种>/<物种>_emotes_56px_sheet.png 复制过来；没有这张图的物种气泡里只显示文字。
 */
object Emotes {
    const val SIZE = 56
    const val FRAMES = 4
    /** 每帧多少毫秒 */
    const val FRAME_MS = 180
    private val cache = HashMap<String, Bitmap?>()

    fun sheet(ctx: Context, species: String): Bitmap? = synchronized(cache) {
        cache.getOrPut(species) {
            runCatching {
                ctx.assets.open("emotes/$species.png").use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false })
                }
            }.getOrNull()
        }
    }

    fun has(ctx: Context, species: String) = sheet(ctx, species) != null

    /** 把一张食物图标排成和表情一样的 4 帧（上下轻轻点一下），好放进气泡里 */
    fun ofIcon(icon: Bitmap): Bitmap = Bitmap.createBitmap(SIZE, SIZE * FRAMES, Bitmap.Config.ARGB_8888).also { out ->
        val c = android.graphics.Canvas(out)
        val paint = android.graphics.Paint().apply { isFilterBitmap = false; isAntiAlias = false }
        for (i in 0 until FRAMES) {
            val top = i * SIZE + 4 - (if (i % 2 == 1) 2 else 0)
            c.drawBitmap(icon, null, android.graphics.Rect(4, top, SIZE - 4, top + SIZE - 8), paint)
        }
    }

    fun frame(tSec: Double) = ((tSec * 1000 / FRAME_MS).toInt()) % FRAMES
}
