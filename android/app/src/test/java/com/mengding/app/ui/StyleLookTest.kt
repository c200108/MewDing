package com.mengding.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.mengding.app.data.ConfigState
import com.mengding.app.data.Settings
import com.mengding.app.data.Store
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StyleLookTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val styles = listOf("line", "cream", "comic", "pixel")

    /** 1.3.1 以前选过主题的：升上来四种风格都还是那个颜色，存档里没有新字段也读得进来 */
    @Test fun oldThemeKeepsItsColor() {
        listOf("classic", "a", "b", "d", "e").forEach { old ->
            val st = Store.migrateConfig(json.decodeFromString(ConfigState.serializer(), """{"settings":{"uiTheme":"$old"}}"""))
            assertEquals(old, st.settings.uiTheme)
            styles.forEach { assertEquals(old, StyleLook.color(st.settings, it).key) }
        }
        styles.forEach { assertEquals("新用户是薄荷绿", "classic", StyleLook.color(Settings(), it).key) }
    }

    @Test fun unknownKeysFallBack() {
        val s = Settings(uiTheme = "c", styleColor = mapOf("pixel" to "gone"), styleWelcome = mapOf("pixel" to "gone", "cream" to "gone"))
        styles.forEach { assertEquals("classic", StyleLook.color(s, it).key) }
        assertEquals("night", StyleLook.welcome(s, "pixel").key)
        assertEquals(Welcomes.of("cream").first(), StyleLook.welcome(s, "cream"))
    }

    @Test fun everyStyleRemembersItsOwn() {
        var s = Settings(uiTheme = "a")
        s = StyleLook.setColor(s, "pixel", "pink")
        s = StyleLook.setColor(s, "cream", "d")
        s = StyleLook.setWelcome(s, "pixel", "north")
        assertEquals(listOf("a", "d", "a", "pink"), styles.map { StyleLook.color(s, it).key })
        assertEquals("north", StyleLook.welcome(s, "pixel").key)
        assertEquals("老字段只读", "a", s.uiTheme)
        val back = json.decodeFromString(Settings.serializer(), json.encodeToString(Settings.serializer(), s))
        assertEquals(s.styleColor, back.styleColor); assertEquals(s.styleWelcome, back.styleWelcome)
    }

    @Test fun keysAreUnique() {
        assertEquals(6, Themes.all.map { it.key }.toSet().size)
        styles.forEach { st -> val l = Welcomes.of(st); assertEquals(st, 3, l.size); assertEquals(l.size, l.map { it.key }.toSet().size) }
    }

    /** 加了新的，默认的还是原来那张；选过的不变 */
    @Test fun firstWelcomeStaysTheDefault() {
        assertEquals(listOf("steps", "cottage", "ridge", "night"), styles.map { StyleLook.welcome(Settings(), it).key })
        assertEquals(listOf("ridge", "night", "harbor"), Welcomes.of("comic").map { it.key })
        assertEquals(listOf("cottage", "lake", "florist"), Welcomes.of("cream").map { it.key })
    }

    /** 每张欢迎页的图层文件都在，也没有用不到的图占地方 */
    @Test fun everyLayerFileExists() {
        val used = Regex("R\\.drawable\\.(welcome_\\w+)").findAll(File("src/main/java/com/mengding/app/ui/StyleLook.kt").readText()).map { it.groupValues[1] }.toSet()
        val files = File("src/main/res/drawable-nodpi").listFiles()!!.filter { it.name.startsWith("welcome_") }
        assertEquals(used.sorted(), files.map { it.nameWithoutExtension }.sorted())
        assertTrue(files.all { it.length() > 1000 })
        listOf("comic_night", "comic_harbor", "cream_lake", "cream_florist").forEach { assertTrue(it, "welcome_$it" in used) }
    }

    private fun contrast(a: Color, b: Color): Float { val x = a.luminance() + .05f; val y = b.luminance() + .05f; return maxOf(x, y) / minOf(x, y) }

    /**
     * 实心按钮、选中的标签：浅色四种风格都是 solid 配白字；深色前三种是 primaryDeep 配白字，像素是亮主色配深字。
     * 浅色的线按一直在用的薄荷绿（2.64）定，新配色不能比它更难认
     */
    @Test fun buttonTextIsReadable() = Themes.all.forEach { t ->
        assertTrue("${t.key} 浅色 ${contrast(t.solid, Color.White)}", contrast(t.solid, Color.White) >= 2.6f)
        assertTrue("${t.key} 深色", contrast(t.primaryDeep, Color.White) >= 3.5f)
        assertTrue("${t.key} 深色像素", contrast(t.darkPrimary, Color(0xFF0E2A22)) >= 4.5f)
    }

    /** 常见手机：木牌和底图同一个变换；矮屏、三键导航栏、平板横屏时爪印都不能掉出屏幕 */
    @Test fun signStaysOnScreen() {
        val all = styles.flatMap { Welcomes.of(it) }.distinct()
        assertEquals(12, all.size)
        all.forEach { p -> assertEquals(WelcomeSpec.cover(1080f, 2340f), if (p.motion != Motion.PIXEL) WelcomeSpec.above(p, 1080f, 2340f, 90f) else WelcomeSpec.below(p, 1080f, 2340f, 0f)) }
        listOf(Triple(1080f, 2340f, 126f), Triple(1260f, 2800f, 60f), Triple(1080f, 1920f, 126f), Triple(720f, 1280f, 0f), Triple(1600f, 2560f, 80f), Triple(2560f, 1600f, 80f), Triple(2340f, 1080f, 60f)).forEach { (w, h, inset) ->
            val f = WelcomeSpec.cover(w, h)
            assertTrue("$w×$h 铺满", f.dx <= .01f && f.dy <= .01f)
            all.forEach { p ->
                val up = p.motion != Motion.PIXEL
                val g = if (up) WelcomeSpec.above(p, w, h, inset) else WelcomeSpec.below(p, w, h, inset)
                val top = g.dy + p.textTop * g.s; val bottom = g.dy + p.textBottom * g.s
                assertTrue("${p.key} $w×$h 顶部 $top", if (up) top >= inset else top >= h * .25f)
                assertTrue("${p.key} $w×$h 底部 $bottom", if (up) bottom <= h * .62f else bottom <= h - inset)
                // 标题、标语左右都在屏幕里（两种语言）；图四周留了 70 以上的空白，框右边可以探出去 40
                listOfNotNull(p.sign, p.tag).takeIf { up }?.flatMap { listOf(it.zhBox, it.enBox) }?.forEach { b ->
                    assertTrue("${p.key} $w×$h 左右", g.dx + b.x * g.s >= 0f && g.dx + (b.x + b.w - 40f) * g.s <= w)
                }
            }
        }
    }

    @Test fun animationEndsOnTheFinalPicture() {
        val end = WelcomeSpec.MS
        assertEquals(1f, WelcomeSpec.zoomAt(end, .09f), 0f); assertEquals(1.035f, WelcomeSpec.zoomAt(0, .035f), .001f)
        assertEquals(0f, WelcomeSpec.writeAt(120), 0f); assertEquals(1f, WelcomeSpec.writeAt(670), 0f)
        assertEquals(0f, WelcomeSpec.brushAt(120), 0f); assertEquals(1f, WelcomeSpec.brushAt(720), 0f)
        assertEquals("盖章前看不见", 0f, WelcomeSpec.stampAt(150).alpha, 0f)
        assertEquals("中途压到 0.97", .97f, WelcomeSpec.stampAt(150 + 266).scale, .002f)
        listOf(490, end).forEach { assertEquals(WelcomeSpec.Stamp(1f, 0f, 1f), WelcomeSpec.stampAt(it)) }
        listOf(Motion.WRITE, Motion.STAMP, Motion.BRUSH).forEach { assertEquals(0f, WelcomeSpec.fadeAt(it, it.tagFrom), 0f); assertEquals(1f, WelcomeSpec.fadeAt(it, 1150), 0f) }
        assertEquals("爪印一个一个落下，之前看不见", listOf(1f, 0f, 0f), (0..2).map { WelcomeSpec.stepAt(it, 1150) })
        assertTrue((0..2).all { WelcomeSpec.stepAt(it, end) == 1f })
        assertEquals(0f, WelcomeSpec.signAt(end).first, .001f); assertEquals(1f, WelcomeSpec.signAt(end).second, 0f)
        assertEquals("一开始看不见木牌", 0f, WelcomeSpec.signAt(100).second, 0f)
        assertEquals(1f, WelcomeSpec.tagAt(end), 0f); assertEquals(0f, WelcomeSpec.tagAt(700), 0f)
        assertEquals(listOf(true, true, false), (0..2).map { WelcomeSpec.pawLit(it, 1300) })
        assertTrue((0..2).all { WelcomeSpec.pawLit(it, end) })
    }
}
