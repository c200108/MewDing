package com.mengding.app.pet

import com.mengding.app.logic.Festivals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** 商店目录：数量、价格、分类、最爱、图是否齐全，以及节日半价的日子 */
class ShopCatalogTest {
    private val assets = File("src/main/assets")

    private fun rows(path: String): List<Map<String, String>> =
        Regex("\\{[^{}]*\\}").findAll(File(assets, path).readText()).map { m ->
            Regex("\"(\\w+)\":\\s*(\"[^\"]*\"|\\d+|\\[[^\\]]*\\])").findAll(m.value).associate { it.groupValues[1] to it.groupValues[2].trim('"') }
        }.toList()

    private val foods = rows("foods/foods.json")
    private val outfits = rows("outfits/outfits.json")
    private val pets = Regex("\\{\\s*\"key\":\\s*\"(\\w+)\",\\s*\"name\"").findAll(File(assets, "pets/meta.json").readText()).map { it.groupValues[1] }.toList()

    @Test
    fun counts() {
        assertEquals(29, foods.count { it["kind"] == "food" })
        assertEquals(17, foods.count { it["kind"] == "drink" })
        assertEquals(46, outfits.size)
        assertEquals("节日限定", mapOf("tiger_hat" to "spring", "party_hat" to "birthday"), outfits.filter { "festival" in it }.associate { it["key"] to it["festival"] })
        assertEquals("key 不能重复", foods.size, foods.map { it["key"] }.toSet().size)
        assertEquals("key 不能重复", outfits.size, outfits.map { it["key"] }.toSet().size)
    }

    @Test
    fun pricesInRange() {
        foods.forEach { assertTrue("${it["name"]} 的价格", it["price"]!!.toInt() in 1..12) }
        outfits.forEach { assertTrue("${it["name"]} 的价格", it["price"]!!.toInt() in 40..300) }
    }

    /** 老用户已经买过、囤过的东西，key 和价格不能变 */
    @Test
    fun oldItemsUnchanged() {
        val food = mapOf("rice_ball" to 4, "dried_fish" to 5, "carrot" to 2, "apple" to 3, "bone_biscuit" to 5, "worm_gummy" to 6,
            "strawberry_cake" to 12, "water" to 1, "milk" to 3, "honey_water" to 4, "orange_juice" to 5, "hot_cocoa" to 6)
        food.forEach { (k, p) -> assertEquals(k, p.toString(), foods.first { it["key"] == k }["price"]) }
        val wear = mapOf("strawberry_hat" to 70, "bow" to 40, "scarf" to 90, "glasses" to 80, "nightcap" to 80, "rain_hat" to 100,
            "chef_hat" to 120, "sakura_clip" to 50, "cape" to 200, "santa_hat" to 150)
        wear.forEach { (k, p) -> assertEquals(k, p.toString(), outfits.first { it["key"] == k }["price"]) }
    }

    @Test
    fun groupsAndCategories() {
        assertEquals(listOf("主食", "果蔬", "零食", "甜点", "节日"), foods.filter { it["kind"] == "food" }.map { it["group"] }.distinct())
        assertEquals(listOf("茶和水", "果汁", "奶类", "热饮"), foods.filter { it["kind"] == "drink" }.map { it["group"] }.distinct())
        assertEquals(Outfits.CATEGORIES.toSet(), outfits.map { it["category"] }.toSet())
    }

    /** 鱼竿是手持的，背在身后：叠在所有衣服下面 */
    @Test
    fun rodsAreHeldAndDrawnFirst() {
        assertEquals(listOf("rod_bamboo", "rod_maple", "rod_coral", "rod_sakura"), outfits.filter { it["category"] == Outfits.HELD }.map { it["key"] })
        assertEquals(Outfits.HELD, Outfits.CATEGORIES.first())
        assertEquals(7, Outfits.CATEGORIES.size)
    }

    @Test
    fun everyPetHasFavorites() {
        assertEquals(15, pets.size)
        pets.forEach { p ->
            val fav = foods.filter { "\"$p\"" in it["favorite"]!! }
            assertTrue("$p 至少两样最爱的食物", fav.count { it["kind"] == "food" } >= 2)
            assertTrue("$p 至少一样最爱的饮料", fav.any { it["kind"] == "drink" })
        }
    }

    @Test
    fun everyItemHasArt() {
        foods.forEach { assertTrue("缺 ${it["key"]} 图标", File(assets, "foods/${it["key"]}_icon.png").exists()) }
        outfits.forEach { o ->
            assertTrue("缺 ${o["key"]} 图标", File(assets, "outfits/${o["key"]}_icon.png").exists())
            pets.forEach { p -> assertTrue("$p 没有 ${o["key"]} 的穿戴图", File(assets, "pets/wear/${p}__${o["key"]}.webp").exists()) }
        }
    }

    @Test
    fun festivalSales() {
        assertEquals("圣诞", Festivals.sale("gingerbread", LocalDate.of(2026, 12, 24)))
        assertEquals("圣诞", Festivals.sale("gingerbread", LocalDate.of(2026, 12, 26)))
        assertNull(Festivals.sale("gingerbread", LocalDate.of(2026, 12, 27)))
        assertEquals("冬至", Festivals.sale("tangyuan", LocalDate.of(2027, 12, 22)))
        assertEquals("元宵", Festivals.sale("tangyuan", LocalDate.of(2027, 2, 20)))
        assertEquals("端午", Festivals.sale("zongzi", LocalDate.of(2027, 6, 9)))
        assertEquals("中秋", Festivals.sale("mooncake", LocalDate.of(2027, 9, 14)))
        assertNull("只有自己的节日才半价", Festivals.sale("mooncake", LocalDate.of(2027, 6, 9)))
        assertNull(Festivals.sale("carrot", LocalDate.of(2026, 12, 25)))
        assertEquals(LocalDate.of(2028, 12, 21), Festivals.winterSolstice(2028))
    }

    @Test
    fun festivalPriceIsHalfRoundedUp() {
        val i = Foods.Item("carrot", "胡萝卜", false, 15, 0, 0, 2, emptyList())
        assertEquals("不是节日食物就是原价", 2, Foods.price(i))
        val g = Foods.Item("gingerbread", "姜饼人", false, 26, 0, 6, 9, emptyList(), "节日")
        assertEquals(if (Festivals.sale("gingerbread") != null) 5 else 9, Foods.price(g))
    }
}
