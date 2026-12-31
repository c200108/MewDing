package com.mengding.app.logic

import com.mengding.app.data.Settings

/**
 * 首页「我的组件」：摆哪几样、按什么顺序，存在 settings.homeWidgets。收起只是首页不显示，提醒、数据都不动。
 * null = 1.3.2 以前的存档，还没看过这一版首页：先用默认这几样，提示一次后写成默认值。
 */
object HomeWidgets {
    /** 组件库里的顺序。period 只给开了经期功能的人看，farm 只在立体场景有农场时出现（HomeWidgetsUi 的 usable） */
    val ALL = listOf("notes", "room", "reminders", "water", "games", "meal", "sleep", "tasks", "mood", "focus", "dex", "soothe", "period", "farm")
    /** 整张卡片的；其他的是小图标，点了打开一页 */
    val CARDS = setOf("water", "meal", "sleep", "tasks")
    val DEFAULT = listOf("notes", "room", "reminders", "water")

    fun shown(s: Settings): List<String> = (s.homeWidgets ?: DEFAULT).filter { it in ALL }.distinct()
    fun tiles(s: Settings) = shown(s).filter { it !in CARDS }
    fun cards(s: Settings) = shown(s).filter { it in CARDS }

    fun toggle(s: Settings, key: String): Settings = shown(s).let { l -> s.copy(homeWidgets = if (key in l) l - key else l + key) }

    /** 图标拖到第 to 个；卡片的顺序不受影响 */
    fun move(tiles: List<String>, key: String, to: Int): List<String> =
        if (key !in tiles) tiles else (tiles - key).toMutableList().also { it.add(to.coerceIn(0, it.size), key) }

    fun reorder(s: Settings, tiles: List<String>): Settings {
        val now = tiles(s)
        // 拖的时候别处改过（几乎不会）：多的补在后面，没有的不加
        return s.copy(homeWidgets = tiles.filter { it in now } + now.filter { it !in tiles } + cards(s))
    }
}
