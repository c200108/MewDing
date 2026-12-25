package com.mengding.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 像素图标的字符网格：每行一样长、只用调色板里有的字符，五套界面主题都有配色 */
class PixelArtTest {
    private val arts = listOf(
        "Today" to PxArts.Today, "Shop" to PxArts.Shop, "Me" to PxArts.Me, "Period" to PxArts.Period,
        "Notes" to PxArts.Notes, "Games" to PxArts.Games, "Room" to PxArts.Room, "Remind" to PxArts.Remind,
        "Water" to PxArts.Water, "Meal" to PxArts.Meal, "Sleep" to PxArts.Sleep, "Bell" to PxArts.Bell,
        "Sound" to PxArts.Sound, "Mute" to PxArts.Mute, "Plus" to PxArts.Plus, "Pin" to PxArts.Pin,
    )

    @Test fun gridsAreRectangular() = arts.forEach { (n, a) -> a.rows.forEachIndexed { i, r -> assertEquals("$n 第 $i 行", a.w, r.length) } }

    @Test fun onlyKnownColors() = arts.forEach { (n, a) -> a.rows.forEach { r -> r.forEach { assertTrue("$n 用了没定义的 '$it'", PxPalette.known(it)) } } }

    /** 底栏图标要放得进金框（内框 21×17 格），首页入口要放得进 36 格小木框（内框 28 格） */
    @Test fun iconsFitTheirFrames() {
        listOf(PxArts.Today, PxArts.Shop, PxArts.Me, PxArts.Period).forEach { assertTrue(it.w <= 21 && it.h <= 17) }
        listOf(PxArts.Notes, PxArts.Games, PxArts.Room, PxArts.Remind).forEach { assertTrue(it.w <= 28 && it.h <= 28) }
    }

    @Test fun everyThemeHasColors() = Themes.all.forEach { assertTrue(it.key, PxPalette.hasTheme(it.key)) }

    @Test fun framesAreSquareAndColored() = listOf(PxFrames.panel, PxFrames.scene, PxFrames.gold, PxFrames.cap).forEach { f ->
        f.corner.forEach { r -> assertEquals(f.n, r.length); r.forEach { assertTrue(it == '.' || it == '_' || it in f.color) } }
        f.edge.forEach { assertTrue(it in f.color) }
    }

    /** 常见屏幕密度下，一格都是整数个像素 */
    @Test fun cellIsWholePixels() {
        assertEquals(3, pxCellOf(2f)); assertEquals(4, pxCellOf(2.625f)); assertEquals(4, pxCellOf(2.75f))
        assertEquals(5, pxCellOf(3f)); assertEquals(5, pxCellOf(3.5f)); assertEquals(6, pxCellOf(4f)); assertEquals(2, pxCellOf(1f))
    }
}
