package com.mengding.app.pet

import com.mengding.app.logic.tr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.mengding.app.logic.Festivals
import org.json.JSONArray

/**
 * 喂宠物的食物和饮料。
 *   assets/foods/<key>_icon.png  32×32 像素图标；assets/foods/bite/<key>_<0..4>.png  吃掉一点点的分段图
 *   assets/foods/foods.json  名字、分组、数值、最爱。5.1.0 起由 美术/商店新品/catalog.py 和 export_shop.py 生成
 * 喂到宠物"最爱"的那样，饱食 / 水分额外 +10、体力额外 +2，并且播放开心动画。
 */
object Foods {
    data class Item(
        val key: String, val name: String, val drink: Boolean,
        val satiety: Int, val hydration: Int, val stamina: Int, val price: Int, val favorite: List<String>, val group: String = "",
    )

    private val items = ArrayList<Item>()
    private val icons = HashMap<String, Bitmap>()

    @Synchronized
    fun all(ctx: Context): List<Item> {
        if (items.isEmpty()) {
            val arr = JSONArray(ctx.assets.open("foods/foods.json").bufferedReader().readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val fav = o.getJSONArray("favorite").let { a -> (0 until a.length()).map { a.getString(it) } }
                items += Item(
                    o.getString("key"), tr(o.getString("name")), o.getString("kind") == "drink",
                    o.getInt("satiety"), o.getInt("hydration"), o.getInt("stamina"), o.getInt("price"), fav, tr(o.optString("group")),
                )
            }
        }
        return items
    }

    /** 货架分组，按目录里出现的先后：主食 / 果蔬 / 零食 / 甜点 / 节日，茶和水 / 果汁 / 奶类 / 热饮 */
    fun groups(ctx: Context, drink: Boolean): List<String> = all(ctx).filter { it.drink == drink }.map { it.group }.distinct()

    /** 今天的单价：节日食物在节日前后三天半价，其余原价 */
    fun price(i: Item): Int = if (Festivals.sale(i.key) != null) (i.price + 1) / 2 else i.price

    fun of(ctx: Context, key: String) = all(ctx).firstOrNull { it.key == key }

    @Synchronized
    fun iconBitmap(ctx: Context, key: String): Bitmap = icons.getOrPut(key) {
        ctx.assets.open("foods/${key}_icon.png").use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false })!!
        }
    }

    /** 效果说明，例如"饱食 +30 · 体力 +10" */
    fun effect(i: Item, species: String? = null): String = buildList {
        val fav = species != null && species in i.favorite
        if (i.satiety > 0) add(tr("饱食 +{0}", i.satiety + if (fav && !i.drink) 10 else 0))
        if (i.hydration > 0) add(tr("水分 +{0}", i.hydration + if (fav && i.drink) 10 else 0))
        if (i.stamina > 0) add(tr("体力 +{0}", i.stamina))
    }.joinToString(" · ")
}
