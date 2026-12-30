package com.mengding.app.logic

import com.mengding.app.ui.nothingToShow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ChangelogTest {
    private val real = Changelog.parse(File("src/main/assets/changelog.md").readText())
    private val verbs = listOf("新增", "上新", "扩大", "支持", "优化", "重做", "减小", "修复")

    /** 用户 2026-12-25 定的写法：动作 + 内容；大更新 100 字以内，小更新 30 字以内 */
    @Test fun everyVersionFollowsTheWritingRules() {
        assertTrue(real.isNotEmpty())
        real.forEach { e ->
            val items = Markdown.parse(e.body)
            assertTrue("${e.version} 只用列表", items.all { it is Markdown.Item })
            assertTrue("${e.version} 最多 5 条", items.size in 1..5)
            val lines = items.map { Markdown.plain((it as Markdown.Item).text) }
            lines.forEach { l -> assertTrue("${e.version}「$l」要用动作开头", verbs.any { l.startsWith(it) }) }
            val max = if (e.version.endsWith(".0")) 100 else 30
            val n = lines.sumOf { l -> l.count { !it.isWhitespace() } }
            assertTrue("${e.version} 有 $n 字，最多 $max", n <= max)
            assertTrue(e.version, "test" !in e.version && UpdateCheck.numbers(e.version).size == 3)
        }
        assertEquals(real.map { it.version }, real.map { it.version }.sortedWith { a, b -> UpdateCheck.compareNames(b, a) })
    }

    @Test fun parsesVersionDateAndBody() {
        val l = Changelog.parse("# 标题\r\n\r\n## 5.1.0\r\n- 新增甲\r\n\r\n## 5.0.0 · 2026-12-23\n- 重做乙\n- 优化丙\n")
        assertEquals(Changelog.Entry("5.1.0", "", "- 新增甲"), l[0])
        assertEquals(Changelog.Entry("5.0.0", "2026-12-23", "- 重做乙\n- 优化丙"), l[1])
    }

    @Test fun popsUpOncePerVersionForExistingUsers() {
        val l = Changelog.parse("## 5.1.0\n- 新增甲\n## 5.0.0\n- 重做乙")
        assertEquals("5.1.0", Changelog.toShow(l, "5.1.0", "", true).single().version)          // 从没有这个功能的旧版升上来
        assertEquals("5.1.0", Changelog.toShow(l, "5.1.0-test", "5.0.0", true).single().version)
        assertTrue(Changelog.toShow(l, "5.1.0", "5.1.0", true).isEmpty())
        assertTrue(Changelog.toShow(l, "5.1.0", "5.1.0-test", true).isEmpty())                    // 测试版看过，正式版不再弹
        assertTrue(Changelog.toShow(l, "5.1.0", "", false).isEmpty())
        assertTrue(Changelog.toShow(l, "5.1.1", "5.1.0", true).isEmpty())                         // 没写日志的版本不弹
        assertNotNull(Changelog.of(l, "v5.0.0-test"))
    }

    /** 跳着升级：把中间没看过的都列出来，从新到旧 */
    @Test fun listsEveryVersionSinceLastSeen() {
        fun v(now: String, seen: String) = Changelog.toShow(real, now, seen, true).map { it.version }
        assertEquals(listOf("1.3.1", "1.3.0", "1.2.1", "1.2.0", "1.1.2"), v("1.3.1", "1.1.1"))
        assertEquals(listOf("1.3.1"), v("1.3.1", "1.3.0-test2"))
        assertEquals(listOf("1.3.1"), v("1.3.1-test1", "1.3.0"))
        assertEquals("装回旧版不弹", emptyList<String>(), v("1.3.0", "1.3.1"))
        assertEquals("没记过看到哪一版，只列现在的", listOf("1.3.1"), v("1.3.1", ""))
    }

    /** 1.2.2、1.1.3 没有单独出包，跟 1.3.2 一起弹；1.3.1 里没有它们 */
    @Test fun listsSmallVersionsShippedInTheSamePackage() {
        val en = Changelog.parse(File("src/main/assets/changelog_en.md").readText())
        listOf(real, en).forEach { log ->
            fun v(now: String, seen: String) = Changelog.toShow(log, now, seen, true).map { it.version }
            assertEquals(listOf("1.3.2", "1.2.2", "1.1.3"), v("1.3.2", "1.3.1"))
            assertEquals(listOf("1.3.2", "1.2.2", "1.1.3"), v("1.3.2", ""))
            assertEquals(listOf("1.3.2", "1.3.1", "1.2.2", "1.1.3"), v("1.3.2", "1.3.0"))
            assertTrue("看过就不再弹", v("1.3.2", "1.3.2").isEmpty())
        }
        assertEquals("平时就是自己", "1.3.1", Changelog.of(real, "1.3.1")!!.shippedIn)
    }

    /** 同一版的 test 包互相升级时没有说明可弹，也要记下新版本号，不然后面的弹窗一直等 */
    @Test fun marksVersionSeenWhenThereIsNothingToShow() {
        val l = Changelog.parse("## 1.3.0\n- 新增甲\n## 1.1.1\n- 修复乙")
        assertTrue(nothingToShow(l, "1.3.0-test2", "1.3.0-test1"))
        assertTrue("这一版没写日志", nothingToShow(l, "1.3.1", "1.3.0"))
        assertFalse("有说明先弹", nothingToShow(l, "1.3.0-test2", "1.1.1"))
        assertFalse("从没记过的旧版先弹", nothingToShow(l, "1.3.0-test2", ""))
        assertFalse("已经记下了", nothingToShow(l, "1.3.0-test2", "1.3.0-test2"))
    }
}
