package com.mengding.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 可选下载字体：每款都有钉死校验值的下载源，名字都写进了隐私政策第三方清单 */
class FontsTest {
    private val html by lazy { File("src/main/assets/legal/privacy.html").readText() }

    @Test fun everyFontHasPinnedHttpsSource() {
        AppFonts.all.filter { it.key != "system" }.forEach { o ->
            assertTrue(o.name, o.srcs.isNotEmpty() && o.srcs.all { it.url.startsWith("https://") })
            assertTrue("${o.name} 第一个下载源要有 SHA-256", o.srcs.first().sha256?.length == 64)
            assertTrue(o.name, o.sizeMb > 0)
        }
        assertTrue(AppFonts.all.map { it.key }.let { it.size == it.toSet().size })
    }

    @Test fun zipSourcesNameTheFileToExtract() {
        listOf("chill", "ark").forEach { k ->
            assertTrue(k, AppFonts.of(k).srcs.all { !it.zipped || it.entry != null })
        }
    }

    /** 4.0.20 字号：默认 = 标准 = 1（老用户升级后字号不变），坏值夹回范围，档位从小到大且都在范围内 */
    @Test fun fontScaleDefaultsAndClamp() {
        assertTrue(com.mengding.app.data.Settings().fontScale == 1f)
        assertTrue(FontSizes.nameOf(1f) == "标准")
        assertTrue(FontSizes.clamp(0f) == 1f && FontSizes.clamp(Float.NaN) == 1f)
        assertTrue(FontSizes.clamp(9f) == FontSizes.MAX && FontSizes.clamp(.2f) == FontSizes.MIN)
        val s = FontSizes.levels.map { it.scale }
        assertTrue(s == s.sorted() && s.all { it in FontSizes.MIN..FontSizes.MAX } && 1f in s)
    }

    /** 直接写 TextStyle(...) 会退回系统字体：都要套 appText；画布上的字要用 AppFonts.typeface。给医生看的 PDF 例外：一直用系统字体，好认、每个字都有 */
    @Test fun everyTextFollowsTheChosenFont() {
        val bad = File("src/main/java/com/mengding/app").walk().filter { it.extension == "kt" && it.name !in setOf("Theme.kt", "PeriodPdf.kt") }.flatMap { f ->
            val lines = f.readLines(); val all = f.readText()
            lines.mapIndexedNotNull { i, l ->
                val style = Regex("""(?<![A-Za-z])TextStyle\(""").findAll(l).any { m -> !l.substring(0, m.range.first).let { p -> p.endsWith("appText(") || p.endsWith("inkText(") } } && "FmtToggle(" !in l
                val paint = "Typeface.DEFAULT" in l && "AppFonts" !in all && "face ?: Typeface.DEFAULT" !in l
                if (style || paint) "${f.name}:${i + 1}" else null
            }
        }.toList()
        assertTrue("没跟随显示字体：$bad", bad.isEmpty())
    }

    @Test fun privacyPolicyListsEveryFont() {
        listOf("站酷快乐体", "目哉像素体", "得意黑", "霞鹜文楷", "未来荧黑", "站酷小薇", "站酷庆科黄油体", "寒蝉团圆体", "悠哉字体", "小赖字体", "方舟像素")
            .forEach { assertTrue(it, it in html) }
    }

    /** 字体页叠卡：下好的和系统默认在上面，没下的收成一摞；同时只开一张；没下载的名字小图一款不缺 */
    @Test fun fontDeck() {
        val keys = AppFonts.all.map { it.key }
        val (mine, more) = FontDeck.split(keys) { it == "muzai" }
        assertTrue(mine == listOf("system", "muzai") && more.size == keys.size - 2)
        assertTrue(FontDeck.toggle("system", "muzai") == "muzai" && FontDeck.toggle("muzai", "muzai") == null && FontDeck.toggle(null, "ark") == "ark")
        val art = File("src/main/res/drawable-nodpi").list()!!.filter { it.startsWith("fontname_") }.map { it.removePrefix("fontname_").removeSuffix(".webp") }.toSet()
        assertTrue(art == keys.toSet() - "system")
    }
}
