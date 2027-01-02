package com.mengding.app.pet

import com.mengding.app.logic.tr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray

/**
 * 宠物服装（换装商店 / 衣柜）。
 *   assets/outfits/<key>_icon.png        32×32 像素商店图标（最早 10 件：美术/商店服装/make_pixel.py；5.1.0 的 30 件：美术/商店新品/outfit_icons.py）
 *   assets/pets/wear/<宠物>__<key>.webp  穿在这只宠物身上的"差异层"精灵图（美术/像素宠物/outfit_draw.py、美术/商店新品/outfit_new.py、rod_wear.py）
 * 穿戴不是贴图：差异层是按宠物身形真正画上去的结果（帽子压住头顶、耳朵钻出来、披风在背后被身体挡住……），
 * 叠在宠物精灵图上面就是穿好的样子。每个分类同一时间只能穿一件，多件按 LAYER_ORDER 叠。
 */
object Outfits {
    data class Item(val key: String, val name: String, val price: Int, val category: String,
        /** 节日限定：logic/Festive.kt 的代号，只在那几天免费送，商店里不卖 */
        val festival: String? = null)

    /** 手里拿的（1.4.3 起，目前只有鱼竿）。平面图里斜背在身后，所以垫在最底下 */
    const val HELD = "手持"

    /** 分类，也是叠放顺序：后面的盖住前面的（帽子最上面） */
    val CATEGORIES = listOf(HELD, "背饰", "衣服", "颈饰", "眼镜", "发饰", "帽子")

    private val items = ArrayList<Item>()
    private val icon = HashMap<String, Bitmap>()

    @Synchronized
    fun all(ctx: Context): List<Item> {
        if (items.isEmpty()) {
            val arr = JSONArray(ctx.assets.open("outfits/outfits.json").bufferedReader().readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                items += Item(o.getString("key"), tr(o.getString("name")), o.getInt("price"), o.optString("category", "帽子"), o.optString("festival").ifEmpty { null })
            }
        }
        return items
    }

    fun of(ctx: Context, key: String?): Item? = key?.let { k -> all(ctx).firstOrNull { it.key == k } }

    /** 按叠放顺序排好（手持在最下，帽子在最上） */
    fun ordered(ctx: Context, keys: List<String>): List<String> =
        keys.mapNotNull { of(ctx, it) }.sortedBy { CATEGORIES.indexOf(it.category) }.map { it.key }

    /** 穿上 key：同分类的旧服装换下来 */
    fun put(ctx: Context, wearing: List<String>, key: String): List<String> {
        val cat = of(ctx, key)?.category ?: return wearing
        return wearing.filter { of(ctx, it)?.category != cat } + key
    }

    /** 手里拿着什么；没拿是空串。立体场景里手持物和衣服分开发 */
    fun held(ctx: Context, keys: List<String>): String = keys.firstOrNull { of(ctx, it)?.category == HELD }.orEmpty()

    /** 去掉手持物，只剩身上穿的 */
    fun clothes(ctx: Context, keys: List<String>): List<String> = keys.filter { of(ctx, it)?.category != HELD }

    /** 萌度：每 10 萌点价格折算为 1 萌度，当前穿着实时计算。 */
    fun cuteness(ctx: Context, keys: List<String>): Int =
        keys.mapNotNull { of(ctx, it) }.sumOf { it.price / 10 }

    @Synchronized
    fun iconBitmap(ctx: Context, key: String): Bitmap = icon.getOrPut(key) {
        ctx.assets.open("outfits/${key}_icon.png").use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false })!!
        }
    }
}
