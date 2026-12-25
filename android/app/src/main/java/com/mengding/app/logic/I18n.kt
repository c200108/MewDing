package com.mengding.app.logic

/**
 * 多语言：代码里直接写中文，用 tr() 包一层。非中文时按中文原文查 assets/i18n/<语言>.json，
 * 查不到就显示中文。变化的部分写成 {0}、{1}。
 * 语言在进程启动时定下（换语言要重启 App），所以顶层常量里直接调用也安全。
 * 存进用户数据的内置文字（饭点名、默认气泡、服装分类）保持中文原文，显示时再 tr()。
 */
object I18n {
    @Volatile
    var table: Map<String, String> = emptyMap()

    private val slot = Regex("\\{(\\d)\\}")

    fun format(key: String, args: Array<out Any?>): String {
        val s = table[key] ?: key
        return if (args.isEmpty()) s else slot.replace(s) { m -> args.getOrNull(m.groupValues[1].toInt()).toString() }
    }
}

fun tr(key: String, vararg args: Any?): String = I18n.format(key, args)
