package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import com.mengding.app.data.Economy as Eco
import com.mengding.app.data.Profile
import com.mengding.app.data.Settings
import com.mengding.app.data.Store
import com.mengding.app.data.StyleOwn
import com.mengding.app.ui.MdStyles
import com.mengding.app.ui.StyleTrial
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** 界面风格用萌点买：升级、购买、试用 */
class StyleShopTest {
    private fun st(points: Int = 0, style: String = "line", own: StyleOwn? = StyleOwn()) =
        ConfigState(profile = Profile(onboarded = true), settings = Settings(uiStyle = style), economy = Eco(points = points), styleShop = own)

    /** 老存档：JSON 里没有 styleShop */
    private fun old(style: String) = Store.json.encodeToString(ConfigState.serializer(), st(500, style, null)).replace(",\"styleShop\":null", "").also { assertFalse("styleShop" in it) }

    @Test fun oldUsersStartFromLineAndSeeNoticeOnce() {
        for (style in listOf("cream", "comic", "pixel", "line")) {
            val m = Store.migrateConfig(Store.json.decodeFromString(ConfigState.serializer(), old(style)))
            assertEquals("line", m.settings.uiStyle)
            assertEquals(StyleOwn(notice = true), m.styleShop)
            assertEquals("萌点不动", 500, m.economy.points)
            val seen = m.copy(styleShop = m.styleShop!!.copy(notice = false))
            assertSame("只升级一次", seen, Store.migrateConfig(seen))
        }
    }

    @Test fun newInstallHasNoNotice() {
        val f = Store.fresh()
        assertEquals("line", f.settings.uiStyle); assertFalse(f.styleShop!!.notice)
        assertSame(f, Store.migrateConfig(f))
        val again = Store.json.decodeFromString(ConfigState.serializer(), Store.json.encodeToString(ConfigState.serializer(), f))
        assertEquals(f, Store.migrateConfig(again))
    }

    @Test fun newBackupKeepsPurchases() {
        val c = st(style = "pixel", own = StyleOwn(owned = listOf("pixel")))
        val back = Store.json.decodeFromString(ConfigState.serializer(), Store.json.encodeToString(ConfigState.serializer(), c))
        assertEquals(c, Store.migrateConfig(back))
        assertEquals("存着没买过的风格就回到免费的", "line", Store.migrateConfig(st(style = "comic")).settings.uiStyle)
    }

    @Test fun buy() {
        assertEquals(mapOf("line" to 0, "cream" to 200, "comic" to 300, "pixel" to 400), StyleShop.PRICES)
        assertEquals(MdStyles.all.map { it.key }.toSet(), StyleShop.PRICES.keys)
        val (a, ok) = StyleShop.buy(st(450), "pixel")
        assertEquals(StyleShop.Buy.OK, ok); assertEquals(50, a.economy.points); assertEquals("pixel", a.settings.uiStyle); assertTrue(StyleShop.owned(a, "pixel"))
        assertEquals(a to StyleShop.Buy.OWNED, StyleShop.buy(a, "pixel"))
        assertEquals(a to StyleShop.Buy.POOR, StyleShop.buy(a, "cream"))
        assertEquals(StyleShop.Buy.OWNED, StyleShop.buy(a, "line").second)
        assertEquals(StyleShop.Buy.UNKNOWN, StyleShop.buy(a, "x").second)
        assertEquals("刚好够", 0, StyleShop.buy(st(200), "cream").first.economy.points)
    }

    @Test fun useOnlyOwned() {
        val a = st(style = "cream", own = StyleOwn(owned = listOf("cream")))
        assertEquals("line", StyleShop.use(a, "line").settings.uiStyle)
        assertSame(a, StyleShop.use(a, "pixel"))
    }

    @Test fun threeTrialsADayEach() {
        var s = st()
        repeat(3) { i -> assertEquals(3 - i, StyleShop.trialsLeft(s, "pixel", "2026-12-26")); s = StyleShop.startTrial(s, "pixel", "2026-12-26")!! }
        assertNull(StyleShop.startTrial(s, "pixel", "2026-12-26"))
        assertEquals("各算各的", 3, StyleShop.trialsLeft(s, "comic", "2026-12-26"))
        assertEquals("试用不改存着的风格", "line", s.settings.uiStyle)
        assertEquals("第二天重新算", 2, StyleShop.trialsLeft(StyleShop.startTrial(s, "pixel", "2026-12-27")!!, "pixel", "2026-12-27"))
        assertNull("买过的不用试", StyleShop.startTrial(st(own = StyleOwn(owned = listOf("pixel"))), "pixel", "2026-12-26"))
        assertNull(StyleShop.startTrial(st(), "line", "2026-12-26"))
    }

    @Test fun trialOverridesSavedStyleUntilItEnds() {
        assertEquals("pixel", StyleTrial.effective(st(), StyleTrial.Run("pixel", 60)))
        assertEquals("line", StyleTrial.effective(st(), null))
        assertEquals(600_000L, StyleShop.TRIAL_MS)
    }
}
