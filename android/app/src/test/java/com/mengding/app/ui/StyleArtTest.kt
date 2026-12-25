package com.mengding.app.ui

import androidx.compose.ui.graphics.vector.PathParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 奶油、漫画、线条三种风格的图标：每个都画齐三套，路径能解析，用到的颜色字符在各主题的调色板里都有 */
class StyleArtTest {
    private val kinds = listOf(MdKind.CREAM, MdKind.COMIC, MdKind.LINE)
    private val icons = StyleIcons::class.java.declaredFields.filter { it.type == StyleIcon::class.java }
        .map { it.isAccessible = true; it.name to it.get(StyleIcons) as StyleIcon }

    private fun eachLayer(f: (String, MdKind, VLayer) -> Unit) = icons.forEach { (n, icon) ->
        kinds.forEach { k -> icon.of(k).layers.forEach { f("$n $k", k, it) } }
    }

    @Test fun allIconsAreThere() {
        assertEquals(18, icons.size)
        icons.forEach { (n, i) -> kinds.forEach { assertTrue("$n $it 没有画", i.of(it).layers.isNotEmpty()) } }
    }

    @Test fun pathsParse() = eachLayer { n, _, l -> assertTrue("$n: ${l.d}", PathParser().parsePathString(l.d).toNodes().size > 1) }

    @Test fun onlyKnownColors() = Themes.all.forEach { t ->
        listOf(false, true).forEach { dark ->
            listOf(false, true).forEach { off ->
                kinds.forEach { k ->
                    val pal = StylePal.of(k, t, dark, off)
                    icons.forEach { (n, i) -> i.of(k).layers.forEach { assertNotNull("$n $k ${t.key} 没定义 '${it.color}'", pal.map[it.color]) } }
                }
            }
        }
    }

    /** 白裁边只有漫画风的亮图标有，没点亮的不描 */
    @Test fun stickerEdgeOnlyInComic() {
        val t = Themes.all.first()
        kinds.forEach { k -> assertEquals(k == MdKind.COMIC, StylePal.of(k, t, false).sticker != null) }
        assertEquals(null, StylePal.of(MdKind.COMIC, t, false, off = true).sticker)
    }
}
