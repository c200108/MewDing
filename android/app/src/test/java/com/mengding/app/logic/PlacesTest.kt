package com.mengding.app.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 能去的地方：和 Unity 的场景编号对得上，名字、归属没有写错，地名字体里每个字都有 */
class PlacesTest {
    @Test fun areasAndTheirRooms() {
        assertEquals(43, Places.ALL.size)
        assertEquals(listOf("RikaTown", "pineforest", "mapleterrace", "mapleroad", "deerlake", "crossroad", "snowridge", "earhill", "towngate", "woodvillage", "southcoast", "coralharbor", "goldsands"), Places.ALL.values.filter { it.outdoor }.map { it.id })
        assertEquals(mapOf("RikaTown" to 13, "pineforest" to 6, "coralharbor" to 6, "goldsands" to 5), Places.ALL.values.filter { !it.outdoor }.groupingBy { it.region }.eachCount())
        assertEquals(43, Places.ALL.values.map { it.title }.toSet().size)   // 没有重名
    }

    @Test fun lookups() {
        assertEquals("图书馆", Places.title("library")); assertEquals("RikaTown", Places.region("library"))
        assertTrue(Places.isRoom("PetRoom")); assertFalse(Places.isRoom("goldsands")); assertTrue(Places.isOutdoor("goldsands"))
        // 不认识的编号：名字当作小镇，既不算大地图也不算屋子
        assertEquals("萌叮小镇", Places.title("nowhere")); assertEquals("nowhere", Places.region("nowhere"))
        assertFalse(Places.isRoom("nowhere")); assertFalse(Places.isOutdoor("nowhere"))
    }

    /** Unity 那边的场景表（主仓库里才有，公开仓库没有 unity 目录就跳过） */
    @Test fun sameIdsAsUnity() {
        val f = File("../../unity/Assets/PixelWorld/Scripts/PwScene.cs"); if (!f.exists()) return
        // 场景编号两张表：能单独打开的，和连成一整片的
        val list = Regex("""Ids\s*=\s*(?:new\s*\w*\[\]\s*)?\{([^}]*)\}""").findAll(f.readText()).joinToString { it.groupValues[1] }
        assertEquals(Regex("\"(\\w+)\"").findAll(list).map { it.groupValues[1] }.toSet(), Places.ALL.keys)
    }

    /** 传送时跳出来的地名用一份只装了这些字的像素字体：加了新地方要重新做字体 */
    @Test fun nameFontHasEveryCharacter() {
        val have = cmap(File("src/main/res/font/places_pixel.otf").readBytes())
        val need = Places.ALL.values.flatMap { it.title.toList() }.toSet()
        assertEquals(emptySet<Char>(), need.filter { it.code !in have }.toSet())
    }

    /** 读字体文件里的字符表（格式 4） */
    private fun cmap(b: ByteArray): Set<Int> {
        fun u16(i: Int) = (b[i].toInt() and 255 shl 8) or (b[i + 1].toInt() and 255)
        fun u32(i: Int) = u16(i) * 65536 + u16(i + 2)
        val at = (0 until u16(4)).map { 12 + it * 16 }.first { String(b, it, 4, Charsets.US_ASCII) == "cmap" }.let { u32(it + 8) }
        val out = mutableSetOf<Int>()
        for (t in 0 until u16(at + 2)) {
            val s = at + u32(at + 4 + t * 8 + 4); if (u16(s) != 4) continue
            val seg = u16(s + 6) / 2
            for (k in 0 until seg) {
                val end = u16(s + 14 + k * 2); val start = u16(s + 16 + seg * 2 + k * 2)
                if (start != 0xFFFF) out += start..end
            }
        }
        return out
    }
}
