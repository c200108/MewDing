package com.mengding.app.ui

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.roundToInt

/** 节日挂在首页画框上的一件：图，和它左上角相对挂点的位置（dp，见 assets/fest/parts.json） */
internal class FestPart(val img: ImageBitmap, val x: Float, val y: Float, val w: Float, val h: Float)

internal object FestParts {
    val NAMES = listOf("garland", "corner", "center", "prop")

    fun style(k: MdKind) = when (k) { MdKind.CREAM -> "cream"; MdKind.COMIC -> "comic"; MdKind.LINE -> "line"; else -> "pixel" }

    /** 只在当天要画时读这四张；离开首页就跟着界面一起放掉 */
    fun load(ctx: Context, art: String, k: MdKind): Map<String, FestPart>? = runCatching {
        val all = JSONObject(ctx.assets.open("fest/parts.json").bufferedReader().use { it.readText() })
        NAMES.associateWith { n ->
            val key = "${style(k)}_${art}_$n"; val o = all.getJSONObject(key)
            fun f(s: String) = o.getDouble(s).toFloat()
            val opt = BitmapFactory.Options().apply { inScaled = false }
            FestPart(ctx.assets.open("fest/$key.webp").use { BitmapFactory.decodeStream(it, null, opt)!! }.asImageBitmap(), f("x"), f("y"), f("w"), f("h"))
        }
    }.getOrNull()
}

/**
 * 节日装饰：上沿一条、两个上角、正中一件、左下角一件，盖在场景和画框上面、名字牌和按钮下面。
 * 会探出画框上沿一点（气球最多 19dp），所以单独一层画，不在画框里裁掉；不接收点击，读屏也不念。
 */
@Composable
internal fun FestiveFrame(art: String, modifier: Modifier) {
    val ctx = LocalContext.current; val kind = Md.kind
    val parts by produceState<Map<String, FestPart>?>(null, art, kind) { value = withContext(Dispatchers.IO) { FestParts.load(ctx.applicationContext, art, kind) } }
    val p = parts ?: return
    Canvas(modifier) {
        val pixel = kind == MdKind.PIXEL
        // 像素风按木框的格子走（1 像素 = 1.5dp，取整到屏幕像素），不然和木框对不齐
        val u = if (pixel) pxCell / 1.5f else 1.dp.toPx()
        val side = (if (kind == MdKind.CREAM) 8f else 2.5f) * u
        clipRect(side, -40 * u, size.width - side, size.height) { part(p.getValue("garland"), size.width / 2, 0f, u, pixel) }
        part(p.getValue("corner"), 0f, 0f, u, pixel)
        scale(-1f, 1f, Offset(size.width / 2, 0f)) { part(p.getValue("corner"), 0f, 0f, u, pixel) }
        part(p.getValue("center"), size.width / 2, 0f, u, pixel)
        // 内沿：画框留的 7dp 边
        val inner = 7.dp.toPx()
        if (pixel) part(p.getValue("prop"), 0f, size.height, u, true)
        else part(p.getValue("prop"), inner + (if (kind == MdKind.CREAM) 10 else 6).dp.toPx(), size.height - inner, u, false)
    }
}

private fun DrawScope.part(p: FestPart, ax: Float, ay: Float, u: Float, pixel: Boolean) = drawImage(p.img,
    dstOffset = IntOffset((ax + p.x * u).roundToInt(), (ay + p.y * u).roundToInt()),
    dstSize = IntSize((p.w * u).roundToInt(), (p.h * u).roundToInt()),
    filterQuality = if (pixel) FilterQuality.None else FilterQuality.High)
