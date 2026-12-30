package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import com.mengding.app.data.Settings
import com.mengding.app.data.Store
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeWidgetsTest {
    private val json = Json { ignoreUnknownKeys = true }

    /** 老存档没有这个字段：也用默认这几样，字段还是空的，首页据此说一次；新装的直接是默认，不说 */
    @Test fun oldAndNewUsersGetTheSameDefault() {
        val old = Store.migrateConfig(json.decodeFromString(ConfigState.serializer(), """{"settings":{"waterGoalMl":1800}}""")).settings
        assertNull(old.homeWidgets); assertEquals(HomeWidgets.DEFAULT, HomeWidgets.shown(old)); assertEquals(HomeWidgets.DEFAULT, Store.fresh().settings.homeWidgets)
    }

    @Test fun toggleAddsAndRemoves() {
        var s = Settings()
        s = HomeWidgets.toggle(s, "meal"); s = HomeWidgets.toggle(s, "notes"); s = HomeWidgets.toggle(s, "dex")
        assertEquals(listOf("room", "reminders", "dex"), HomeWidgets.tiles(s)); assertEquals(listOf("water", "meal"), HomeWidgets.cards(s))
        // 全收起来也记得住，不会变回默认
        s = HomeWidgets.ALL.fold(s) { a, k -> if (k in HomeWidgets.shown(a)) HomeWidgets.toggle(a, k) else a }
        val back = json.decodeFromString(Settings.serializer(), json.encodeToString(Settings.serializer(), s))
        assertEquals(emptyList<String>(), HomeWidgets.shown(back))
    }

    @Test fun dragOnlyReordersTiles() {
        val s = Settings(homeWidgets = listOf("water", "notes", "room", "meal", "dex"))
        val t = HomeWidgets.move(HomeWidgets.tiles(s), "dex", 0)
        assertEquals(listOf("dex", "notes", "room"), t)
        assertEquals(listOf("dex", "notes", "room", "water", "meal"), HomeWidgets.reorder(s, t).homeWidgets)
        assertEquals("拖出边界就放到头尾", listOf("notes", "room", "dex"), HomeWidgets.move(t, "dex", 99))
    }

    @Test fun unknownOnesAreIgnored() = assertEquals(listOf("room"), HomeWidgets.shown(Settings(homeWidgets = listOf("gone", "room", "room"))))
}
