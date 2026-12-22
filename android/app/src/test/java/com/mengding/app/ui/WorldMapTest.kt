package com.mengding.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import com.mengding.app.unity.PngGray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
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

    @Test fun initialCoversScreenAndCentersTown() {
        val v = MapView.initial(view, map, Offset(640f, 500f), 4f)
        // 竖屏：至少高度铺满（1920 / 1024），没有露底；放大 4 倍后小镇不贴边，能居中
        assertTrue(v.scale >= 1920f / 1024f - 1e-4f)
        assertTrue(v.offset.x <= 0f && v.offset.y <= 0f)
        assertTrue(v.offset.x + map.width * v.scale >= view.width - 1f)
        assertTrue(v.offset.y + map.height * v.scale >= view.height - 1f)
        // 小镇在屏幕中间附近
        val c = v.toScreen(Offset(640f, 500f))
        assertEquals(540f, c.x, 2f); assertEquals(960f, c.y, 2f)
    }

    /** 4.0.27：打开地图时，四个能去的地方都在屏幕里（竖屏、横屏、细长屏）；实在放不下就对准现在所在的地方 */
    @Test fun openShowsEveryPlayableLandmark() {
        val art = IntSize(1402, 1122)
        val goals = listOf(Offset(908f, 622f), Offset(767f, 435f), Offset(1018f, 412f), Offset(635f, 161f))
        val pad = Rect(80f, 42f, 80f, 105f)
        for (sz in listOf(IntSize(1080, 2340), IntSize(1080, 2520), IntSize(2340, 1080), IntSize(1600, 2560), IntSize(2208, 1840))) {
            val v = MapView.open(sz, art, goals[3], goals, 2.2f, pad)
            for (g in goals) {
                val p = v.toScreen(g)
                assertTrue("$sz $g → $p", p.x >= pad.left - 1f && p.x <= sz.width - pad.right + 1f && p.y >= pad.top - 1f && p.y <= sz.height - pad.bottom + 1f)
            }
            // 不露底
            assertTrue(v.offset.x <= .5f && v.offset.y <= .5f && v.offset.x + art.width * v.scale >= sz.width - .5f && v.offset.y + art.height * v.scale >= sz.height - .5f)
        }
        val narrow = IntSize(400, 2400)
        assertEquals(MapView.initial(narrow, art, goals[0], 2.2f), MapView.open(narrow, art, goals[0], goals, 2.2f, pad))
    }

    @Test fun pinchKeepsCentroidAndClamps() {
        val min = 1920f / 1024f
        val v = MapView.initial(view, map, Offset(640f, 500f), 2f)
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
    }

    /** world_gen.py 打出来的包：彩色 PNG（不走灰度解码）、地标里有且只有萌叮小镇能进 */
    @Test fun worldPackHasTownLandmark() {
        val pak = File("src/main/assets/hd2d/worldmap.pak")
        assertTrue(pak.exists())
        ZipFile(pak).use { z ->
            val png = z.getInputStream(z.getEntry("map.png")).readBytes()
            assertFalse(PngGray.isGray(png))
            val arr = Json.parseToJsonElement(String(z.getInputStream(z.getEntry("landmarks.json")).readBytes(), Charsets.UTF_8)).jsonObject["landmarks"]!!.jsonArray
            val playable = arr.map { it.jsonObject }.filter { it["playable"]?.jsonPrimitive?.booleanOrNull == true }
            // 4.0.26：萌叮小镇、松果林地、珊瑚港、金沙原四处能去（插画地图包 world_v2_pak.py）
            assertEquals(4, playable.size)
            val byName = playable.associateBy { it["name"]!!.jsonPrimitive.content }
            assertEquals("rikatown", byName["萌叮小镇"]!!["scene"]!!.jsonPrimitive.content)
            assertEquals("pineforest", byName["松果林地"]!!["scene"]!!.jsonPrimitive.content)
            assertEquals("coralharbor", byName["珊瑚港"]!!["scene"]!!.jsonPrimitive.content)
            assertEquals("goldsands", byName["金沙原"]!!["scene"]!!.jsonPrimitive.content)
            assertTrue(arr.size >= 6)
        }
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
    }
}
