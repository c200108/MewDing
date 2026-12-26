package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import com.mengding.app.data.StyleOwn

/**
 * 界面风格（ui/Md.kt 的 4 套画风）用萌点买，永久有效；清新线条免费，也是默认。
 * 没买的可以试用：每次 10 分钟，每种每天 3 次。存的 settings.uiStyle 永远是买过的，试用只在内存里（ui/StyleTrial），
 * 所以 App 被关掉、手机重启后试用就结束。
 */
object StyleShop {
    const val FREE = "line"
    val PRICES = mapOf(FREE to 0, "cream" to 200, "comic" to 300, "pixel" to 400)
    const val TRIAL_MS = 10 * 60_000L
    const val TRIALS_A_DAY = 3

    fun price(key: String) = PRICES[key] ?: 0
    fun owned(st: ConfigState, key: String) = key == FREE || key in st.styleShop?.owned.orEmpty()

    enum class Buy { OK, OWNED, POOR, UNKNOWN }

    /** 买下并马上用上；重复买、萌点不够都不扣 */
    fun buy(st: ConfigState, key: String): Pair<ConfigState, Buy> {
        if (key !in PRICES) return st to Buy.UNKNOWN
        if (owned(st, key)) return st to Buy.OWNED
        val paid = Economy.spend(st, price(key)) ?: return st to Buy.POOR
        val own = st.styleShop ?: StyleOwn()
        return paid.copy(settings = paid.settings.copy(uiStyle = key), styleShop = own.copy(owned = own.owned + key)) to Buy.OK
    }

    /** 换成买过的风格；没买过的不换 */
    fun use(st: ConfigState, key: String): ConfigState =
        if (key in PRICES && owned(st, key)) st.copy(settings = st.settings.copy(uiStyle = key)) else st

    fun trialsLeft(st: ConfigState, key: String, today: String): Int {
        val own = st.styleShop ?: return TRIALS_A_DAY
        return if (own.trialDay != today) TRIALS_A_DAY else (TRIALS_A_DAY - (own.trials[key] ?: 0)).coerceAtLeast(0)
    }

    /** 记一次试用；买过的、今天次数用完的返回 null */
    fun startTrial(st: ConfigState, key: String, today: String): ConfigState? {
        if (key !in PRICES || owned(st, key) || trialsLeft(st, key, today) <= 0) return null
        val own = st.styleShop ?: StyleOwn()
        val trials = if (own.trialDay == today) own.trials else emptyMap()
        return st.copy(styleShop = own.copy(trialDay = today, trials = trials + (key to (trials[key] ?: 0) + 1)))
    }

    /** 1.2.0 之前的存档、备份里没有 styleShop：都从清新线条开始，用过萌叮的弹一次说明。以后的存档只保证正在用的是买过的 */
    fun migrate(st: ConfigState): ConfigState = when {
        st.styleShop == null -> st.copy(settings = st.settings.copy(uiStyle = FREE), styleShop = StyleOwn(notice = st.profile.onboarded))
        !owned(st, st.settings.uiStyle) || st.settings.uiStyle !in PRICES -> st.copy(settings = st.settings.copy(uiStyle = FREE))
        else -> st
    }
}
