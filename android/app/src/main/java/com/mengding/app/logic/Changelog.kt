package com.mengding.app.logic

import android.content.Context

/**
 * App 内的更新日志（关于萌叮 → 更新日志，以及更新后第一次打开弹的那一次）。
 * 内容在 assets/changelog.md，随安装包，不联网。每版一节：「## 版本号 · 日期」，日期可以先不写，下面是列表。
 * 没有单独出包的小版本写「## 1.2.2 · 随 1.3.2」（英文 With 1.3.2）：更新说明跟着 1.3.2 一起弹。
 *
 * 写法（ChangelogTest 会检查）：
 * - 每条「动作 + 内容」，动作用新增、上新、扩大、支持、优化、重做、减小、修复；一版最多 5 条。
 * - 大更新（x.y.0）整版不超过 100 字，小更新不超过 30 字。
 * - 只写用户感觉得到的改动，不写技术细节、测试情况、安装包大小和校验码。
 */
object Changelog {
    data class Entry(val version: String, val date: String, val body: String) {
        /** 跟着哪一版的安装包发出去的，平时就是自己 */
        val shippedIn: String get() = WITH.matchEntire(date)?.groupValues?.get(1) ?: version
    }

    private val WITH = Regex("""(?:随|With)\s+(\d+\.\d+\.\d+)""")

    fun parse(md: String): List<Entry> {
        val out = ArrayList<Entry>()
        var head = ""; val body = StringBuilder()
        fun flush() {
            if (head.isNotEmpty()) out += Entry(head.substringBefore('·').trim(), head.substringAfter('·', "").trim(), body.toString().trim())
            body.setLength(0)
        }
        md.replace("\r\n", "\n").lines().forEach { l ->
            if (l.startsWith("## ")) { flush(); head = l.removePrefix("## ").trim() } else body.append(l).append('\n')
        }
        flush()
        return out
    }

    fun load(ctx: Context): List<Entry> =
        runCatching { parse(ctx.assets.open(if (com.mengding.app.AppLang.current == com.mengding.app.AppLang.EN) "changelog_en.md" else "changelog.md").bufferedReader().use { it.readText() }) }.getOrDefault(emptyList())

    /** 5.1.0 和 5.1.0-test 算同一版 */
    fun of(list: List<Entry>, version: String): Entry? =
        list.firstOrNull { UpdateCheck.numbers(it.version).isNotEmpty() && UpdateCheck.compareNames(it.version, version) == 0 }

    /**
     * 打开 App 时弹「更新了什么」要列哪几版：上次看过的之后、到现在这一版为止，从新到旧。
     * 随这一版一起发的小版本也列。新用户不弹，看过这一版的不弹，中间都没写日志也不弹；没记过看到哪一版的老版本升上来，只列现在这一版。
     */
    fun toShow(list: List<Entry>, current: String, seen: String, onboarded: Boolean): List<Entry> = when {
        !onboarded -> emptyList()
        UpdateCheck.numbers(seen).isEmpty() -> list.filter { UpdateCheck.numbers(it.version).isNotEmpty() && UpdateCheck.compareNames(it.shippedIn, current) == 0 }
        else -> list.filter { UpdateCheck.numbers(it.version).isNotEmpty() &&
            UpdateCheck.compareNames(it.shippedIn, seen) > 0 && UpdateCheck.compareNames(it.shippedIn, current) <= 0 }
    }
}
