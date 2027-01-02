package com.mengding.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

/** 世界地图：平移缩放的数学（不拖出屏幕、捏合中心不动）、点地标，以及打进 App 的资源包内容 */
class WorldMapTest {
    private val view = IntSize(1080, 1920)
    private val map = IntSize(1280, 1024)
    private val world = IntSize(3000, 2300)
    private val screens = listOf(IntSize(1080, 2340), IntSize(1080, 2520), IntSize(2340, 1080), IntSize(1600, 2560), IntSize(2208, 1840), IntSize(720, 1280))

    /** 打开时：宠物所在的地方在屏幕正中，放大倍数是整数（像素边整齐），不露出地图外面 */
    @Test fun opensOnPetPlace() {
        val places = pack().first
        for ((sz, d) in screens.zip(listOf(2.75f, 2.75f, 2.75f, 2f, 2.6f, 2f))) for (m in places) {
            val s = MapView.nearScale(d, sz, world)
            assertEquals(s, s.toInt().toFloat(), 0f)
            val v = MapView.at(sz, world, Offset(m.x, m.y), s)
            val p = v.toScreen(Offset(m.x, m.y))
            assertEquals("$sz $d ${m.name}", sz.width / 2f, p.x, 1f); assertEquals("$sz $d ${m.name}", sz.height / 2f, p.y, 1f)
            assertTrue(v.offset.x <= .5f && v.offset.y <= .5f && v.offset.x + world.width * s >= sz.width - .5f && v.offset.y + world.height * s >= sz.height - .5f)
        }
    }

    /** 看全图：8 个地点和空位都在屏幕里，也不被底下那排地名挡住 */
    @Test fun wholeMapShowsEverything() {
        val (places, slots) = pack()
        for (sz in screens) {
            val v = MapView.at(sz, world, Offset(1500f, 1150f), MapView.wholeScale(sz, world, 165f), 165f)
            for (o in places.map { Offset(it.x, it.y) } + slots) {
                val p = v.toScreen(o)
                assertTrue("$sz $o → $p", p.x > 0 && p.x < sz.width && p.y > 0 && p.y < sz.height - 165f)
            }
            assertEquals(sz.width / 2f, v.toScreen(Offset(1500f, 1150f)).x, 1f); assertEquals((sz.height - 165f) / 2f, v.toScreen(Offset(1500f, 1150f)).y, 1f)
        }
    }

    /** 飞过去：开头和结尾正好是两个取景，中间缩放在两头之间 */
    @Test fun flyBetween() {
        val sz = IntSize(1080, 2340)
        val a = MapView.at(sz, world, Offset(1500f, 1150f), MapView.wholeScale(sz, world)); val b = MapView.at(sz, world, Offset(1925f, 1470f), 4f)
        val s = MapView.between(a, b, 0f, sz, world); val e = MapView.between(a, b, 1f, sz, world); val m = MapView.between(a, b, .5f, sz, world)
        assertEquals(a.scale, s.scale, 1e-3f); assertEquals(a.offset.y, s.offset.y, 1f)
        assertEquals(b.scale, e.scale, 1e-3f); assertEquals(b.offset.x, e.offset.x, 2f); assertEquals(b.offset.y, e.offset.y, 2f)
        assertTrue(m.scale > a.scale && m.scale < b.scale)
    }

    @Test fun pinchKeepsCentroidAndClamps() {
        val min = 1920f / 1024f
        val v = MapView.at(view, map, Offset(640f, 500f), 3.75f)
        val centroid = Offset(500f, 900f)
        val before = v.toMap(centroid)
        val z = v.transform(centroid, Offset.Zero, 1.5f, min, min * 8, view, map)
        val after = z.toMap(centroid)
        assertEquals(before.x, after.x, .5f); assertEquals(before.y, after.y, .5f)
        // 缩得再小也不小于铺满；拖得再远也不露底
        val small = v.transform(centroid, Offset.Zero, .01f, min, min * 8, view, map)
        assertEquals(min, small.scale, 1e-4f)
        val far = v.transform(centroid, Offset(1e5f, 1e5f), 1f, min, min * 8, view, map)
        assertEquals(0f, far.offset.x, 1e-3f); assertEquals(0f, far.offset.y, 1e-3f)
    }

    @Test fun hitPicksNearestWithinRadius() {
        val marks = listOf(WorldLandmark("a", "town", "A", 100f, 100f, true), WorldLandmark("b", "lake", "B", 130f, 100f, false))
        val v = MapView(2f, Offset.Zero)
        assertEquals("a", MapView.hit(marks, v, Offset(205f, 200f), 40f)?.id)
        assertEquals("b", MapView.hit(marks, v, Offset(255f, 200f), 40f)?.id)
        assertNull(MapView.hit(marks, v, Offset(600f, 600f), 40f))
        // 名牌离房子远时，点名牌也算（名牌是横的，左右放宽）
        val far = listOf(WorldLandmark("c", "town", "C", 100f, 100f, true, "", 100f, 300f))
        assertEquals("c", MapView.hit(far, v, Offset(200f, 615f), 40f)?.id); assertEquals("c", MapView.hit(far, v, Offset(265f, 620f), 40f)?.id)
        assertNull(MapView.hit(far, v, Offset(200f, 400f), 40f))
        // 放大看时整座房子都点得到（松果林地的树冠离中心 45 格），看全图时还是只认 radiusPx
        val tree = listOf(WorldLandmark("t", "forest", "T", 1600f, 1040f, true))
        val near = MapView(4f, Offset(-1600f * 4 + 540, -1040f * 4 + 1170))
        assertEquals("t", MapView.hit(tree, near, Offset(540f, 990f), 80f)?.id)
        assertNull(MapView.hit(tree, near, Offset(540f, 800f), 80f))
        assertNull(MapView.hit(tree, MapView(.35f, Offset.Zero), Offset(560f, 364f - 90f), 80f))
    }

    private fun entry(name: String): ByteArray = ZipFile(File("src/main/assets/hd2d/worldmap.pak")).use { z -> z.getInputStream(z.getEntry(name)).readBytes() }

    private fun pack(): Pair<List<WorldLandmark>, List<Offset>> {
        val o = Json.parseToJsonElement(String(entry("landmarks.json"), Charsets.UTF_8)).jsonObject
        assertEquals(world.width, o["w"]!!.jsonPrimitive.int); assertEquals(world.height, o["h"]!!.jsonPrimitive.int)
        fun JsonObject.f(k: String) = this[k]!!.jsonPrimitive.float
        return o["landmarks"]!!.jsonArray.map { it.jsonObject }.map { m ->
            WorldLandmark(m["id"]!!.jsonPrimitive.content, m["kind"]!!.jsonPrimitive.content, m["name"]!!.jsonPrimitive.content, m.f("x"), m.f("y"),
                m["playable"]!!.jsonPrimitive.boolean, m["scene"]!!.jsonPrimitive.contentOrNull ?: "", m.f("labelX"), m.f("labelY"))
        } to o["slots"]!!.jsonArray.map { it.jsonObject }.map { Offset(it.f("x"), it.f("y")) }
    }

    /** 资源包：图是 WebP 而且不会被解包程序改掉（条目名不能是 .webp、.png），尺寸和坐标对得上；四处能去、四处没开放、八个空位，互相不挤 */
    @Test fun worldPack() {
        val img = entry("map.img")
        assertEquals("RIFF", String(img, 0, 4, Charsets.US_ASCII)); assertEquals("WEBPVP8L", String(img, 8, 8, Charsets.US_ASCII))
        val bits = (0 until 4).fold(0L) { a, i -> a or ((img[21 + i].toLong() and 0xFF) shl (8 * i)) }        // VP8L：宽、高各 14 位，存的是减 1
        assertEquals(world.width, (bits and 0x3FFF).toInt() + 1); assertEquals(world.height, ((bits shr 14) and 0x3FFF).toInt() + 1)
        assertTrue(File("src/main/assets/hd2d/worldmap.pak").length() < 4_000_000)
        val (places, slots) = pack()
        assertEquals(mapOf("萌叮小镇" to "RikaTown", "松果林地" to "pineforest", "珊瑚港" to "coralharbor", "金沙原" to "goldsands",
            "雪岭" to "snowridge", "红枫台地" to "mapleterrace", "鹿鸣潭" to "deerlake", "兔耳坡" to "earhill"), places.filter { it.playable }.associate { it.name to it.unityScene })
        assertEquals(6, slots.size); assertEquals(8, places.map { it.id }.toSet().size)
        val all = places.map { Offset(it.x, it.y) } + slots
        for (i in all.indices) {
            assertTrue(all[i].x > 60 && all[i].x < world.width - 60 && all[i].y > 60 && all[i].y < world.height - 60)
            for (j in 0 until i) assertTrue("${all[i]} ${all[j]}", (all[i] - all[j]).getDistance() > 150f)
        }
        assertTrue(entry("label.ttf").size in 5_000..60_000)
    }

    /** 字库里有哪些字：读 cmap 里的格式 4 */
    private fun glyphs(b: ByteArray): Set<Int> {
        fun u16(i: Int) = (b[i].toInt() and 0xFF shl 8) or (b[i + 1].toInt() and 0xFF)
        fun u32(i: Int) = (u16(i) shl 16) or u16(i + 2)
        val cmap = (0 until u16(4)).map { 12 + it * 16 }.first { String(b, it, 4, Charsets.US_ASCII) == "cmap" }.let { u32(it + 8) }
        val t = (0 until u16(cmap + 2)).map { cmap + u32(cmap + 4 + it * 8 + 4) }.first { u16(it) == 4 }
        val n = u16(t + 6) / 2; val end = t + 14; val start = end + n * 2 + 2; val delta = start + n * 2; val range = delta + n * 2
        return (0 until n).flatMap { s ->
            (u16(start + s * 2)..u16(end + s * 2)).filter { c ->
                val r = u16(range + s * 2)
                c != 0xFFFF && (if (r == 0) (c + u16(delta + s * 2)) and 0xFFFF else u16(range + s * 2 + r + (c - u16(start + s * 2)) * 2)) != 0
            }
        }.toSet()
    }

    /** 建筑名字：能进的屋子都标了，不重名，都在自己那片地方附近；字库里每个字都有（没有的会变成方框） */
    @Test fun placeNames() {
        val o = Json.parseToJsonElement(String(entry("landmarks.json"), Charsets.UTF_8)).jsonObject
        val marks = pack().first.associateBy { it.id }
        val ps = o["places"]!!.jsonArray.map { it.jsonObject }
        val names = ps.map { it["name"]!!.jsonPrimitive.content }
        assertEquals(names.size, names.toSet().size)
        for (n in listOf("农场", "谷仓", "农舍")) assertTrue(n, n in names)
        val rooms = com.mengding.app.logic.Places.ALL.values.filter { !it.outdoor && it.id != "captain" }.map { it.title }       // 船长室在大帆船里
        assertEquals(emptyList<String>(), rooms.filter { it !in names })
        ps.forEach { p ->
            // 岔路口、枫林路这些连接路段没有大牌子
            val m = marks[p["area"]!!.jsonPrimitive.content] ?: return@forEach assertTrue("$p", com.mengding.app.logic.Places.isOutdoor(p["area"]!!.jsonPrimitive.content))
            assertTrue("$p", m.playable && kotlin.math.hypot(p["x"]!!.jsonPrimitive.float - m.x, p["y"]!!.jsonPrimitive.float - m.y) < 300f)
        }
        val font = glyphs(entry("label.ttf"))
        (names + marks.values.map { it.name } + "你在这里").forEach { n -> assertEquals(n, "", n.filter { it.code !in font }) }
    }

    /** 名牌伸出屏幕左右边就挪回来；地方本身不在屏幕里的不管 */
    @Test fun plateStaysOnScreen() {
        assertEquals(440f, MapView.plateLeft(540f, 200, 1080, 20f), .01f)
        assertEquals(20f, MapView.plateLeft(260f, 600, 1080, 20f), .01f)
        assertEquals(1080f - 600 - 20, MapView.plateLeft(1000f, 600, 1080, 20f), .01f)
        assertEquals(-400f, MapView.plateLeft(-100f, 600, 1080, 20f), .01f)
        assertEquals(-60f, MapView.plateLeft(540f, 1200, 1080, 20f), .01f)
    }

    @Test fun landmarkSceneAndHere() {
        val town = WorldLandmark("t", "town", "萌叮小镇", 0f, 0f, true, "rikatown")
        val forest = WorldLandmark("f", "forest", "松果林地", 0f, 0f, true, "pineforest")
        val lake = WorldLandmark("l", "lake", "鹿鸣潭", 0f, 0f, false)
        assertEquals("RikaTown", town.unityScene)
        assertEquals("pineforest", forest.unityScene)
        assertTrue(town.isHere("RikaTown")); assertTrue(town.isHere("PetRoom")); assertFalse(town.isHere("pineforest"))
        assertTrue(forest.isHere("pineforest")); assertFalse(forest.isHere("RikaTown"))
        assertFalse(lake.isHere("RikaTown"))
        // 在屋子里：地图上还是标在这间屋子所在的地方
        assertTrue(town.isHere("library")); assertTrue(forest.isHere("treehouse")); assertFalse(town.isHere("treehouse")); assertFalse(lake.isHere("library"))
    }
}
