package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import com.mengding.app.data.Pet
import com.mengding.app.data.PrivateState
import java.time.LocalDateTime

/** 宠物看着现在的时段、天气、节日和你今天的记录说的话。只提你做到的事，不催、不评价 */
object PetLines {
    /** 天气归成几类；null = 没开本地天气或还没取到 */
    enum class Sky { SUNNY, CLOUDY, RAIN, SNOW }

    /** 越靠前越值得说：纪念日、节日 > 今天做到的事 > 天气 > 时段 */
    fun lines(st: ConfigState, p: PrivateState, pet: Pet?, now: LocalDateTime, sky: Sky?, temp: Int?): List<List<String>> {
        val day = now.toLocalDate()
        val special = ArrayList<String>()
        pet?.let { PetGrowth.anniversary(it, day) }?.let { special += listOf(tr("今天是我们在一起 {0} 的日子！", it), tr("{0} 啦，谢谢你一直陪着我", it)) }
        if (Festive.birthday(st.profile.birthday, day)) special += listOf(tr("生日快乐！今天你最大"), tr("祝你生日快乐，要开开心心的"))
        festival(day)?.let { special += it }

        val did = ArrayList<String>()
        val ml = p.water.filter { Time.dateOf(it.t) == day }.sumOf { it.ml }
        val goal = st.settings.waterGoalMl
        if (ml >= goal) did += listOf(tr("今天的水喝够啦，真棒！"), tr("你今天喝水达标了，我看到啦"))
        else if (ml >= goal / 2) did += listOf(tr("水已经喝了一半多啦"), tr("再喝几杯就达标咯"))
        val labels = st.profile.meals.map { it.label }
        val ate = p.meals.filter { it.day == day.toString() }.map { it.label }
        if (labels.isNotEmpty() && ate.containsAll(labels)) did += tr("三餐都好好吃了，给你点赞")
        if (st.daily.date == day.toString() && st.daily.tasks.isNotEmpty() && st.daily.tasksClaimed.containsAll(st.daily.tasks)) did += tr("今天的小任务全做完啦！")
        if (st.economy.lastCheckIn == day.toString() && st.economy.checkInStreak >= 3) did += tr("连续签到 {0} 天啦，每次见到你都好开心", st.economy.checkInStreak)

        val weather = when (sky) {
            Sky.RAIN -> listOf(tr("下雨了，出门记得带伞"), tr("听，雨滴在敲窗户"), tr("下雨天最适合窝在一起"))
            Sky.SNOW -> listOf(tr("下雪啦！想去踩脚印"), tr("外面好白呀，多穿一点哦"))
            Sky.SUNNY -> if (now.hour in 7..17) listOf(tr("天气真好，出去走走吧"), tr("太阳晒得暖洋洋的")) else listOf(tr("今晚天很晴，去看看星星吧"))
            Sky.CLOUDY -> if (now.hour in 7..17) listOf(tr("云朵把太阳藏起来啦")) else listOf(tr("今晚云有点多，星星躲起来了"))
            null -> emptyList()
        } + when {
            temp == null -> emptyList()
            temp >= 33 -> listOf(tr("今天好热，多喝点水呀"))
            temp <= 3 -> listOf(tr("好冷呀，手要捂热一点"))
            else -> emptyList()
        }

        val time = when (now.hour) {
            in 5..8 -> listOf(tr("早上好呀，新的一天开始啦"), tr("伸个懒腰，早安"), tr("早饭要吃点热乎的"))
            in 9..10 -> listOf(tr("上午也要加油哦"), tr("忙起来也别忘了我"))
            in 11..13 -> listOf(tr("中午啦，好好吃饭"), tr("吃完眯一会儿吧"))
            in 14..17 -> listOf(tr("下午容易犯困，起来动一动"), tr("再坚持一下就傍晚啦"))
            in 18..20 -> listOf(tr("晚上好，今天辛苦啦"), tr("回家的感觉真好"))
            in 21..22 -> listOf(tr("夜里安静下来了"), tr("准备休息了吗？我也困了"))
            else -> listOf(tr("这么晚还没睡呀，我陪你"), tr("夜深了，早点休息哦"))
        } + when {
            // 按放假和调休算，补班的周末不说休息
            !Workdays.isWorkday(day) -> listOf(tr("休息的日子就该慢悠悠的"))
            !Workdays.isWorkday(day.plusDays(1)) -> listOf(tr("明天休息，可以睡懒觉啦"))
            else -> emptyList()
        }
        return listOf(special, did, weather, time)
    }

    private fun festival(day: java.time.LocalDate): List<String>? {
        when (Festivals.springDay(day)) {
            0 -> return listOf(tr("除夕啦，一起守岁吧"), tr("年夜饭有我的份吗？"))
            1 -> return listOf(tr("新年好！恭喜发财"), tr("大年初一，祝你一整年都顺顺利利"))
            in 2..6 -> return listOf(tr("过年好呀，今天去哪儿玩？"))
        }
        when (Festivals.name(day)) {
            "元宵" -> return listOf(tr("元宵节快乐！想吃汤圆"), tr("今晚一起看花灯吧"))
            "端午" -> return listOf(tr("端午安康，粽子要甜的还是咸的？"))
            "中秋" -> return listOf(tr("中秋快乐，月亮好圆呀"), tr("月饼分我一小口嘛"))
            "冬至" -> return listOf(tr("冬至到啦，吃点热乎的"))
            "圣诞" -> return listOf(tr("圣诞快乐！铃铛叮叮响"), tr("我的礼物就是你呀"))
        }
        return when (day.monthValue to day.dayOfMonth) {
            1 to 1 -> listOf(tr("新年快乐！今年也请多关照"))
            2 to 14 -> listOf(tr("情人节快乐，我最喜欢你"))
            5 to 1 -> listOf(tr("劳动节快乐，今天好好歇着"))
            6 to 1 -> listOf(tr("儿童节快乐，今天可以撒娇"))
            10 to 1 -> listOf(tr("国庆节快乐，放假啦"))
            12 to 31 -> listOf(tr("今年的最后一天，谢谢你陪我"))
            else -> null
        }
    }

    /** 挑一句：有纪念日或节日时多半说它，其余按「做到的事 3、天气 2、时段 2」的机会来；不和上一句重复 */
    fun pick(groups: List<List<String>>, last: String, rnd: kotlin.random.Random = kotlin.random.Random.Default): String? {
        val weight = listOf(6, 3, 2, 2)
        val bag = groups.mapIndexed { i, g -> g.filter { it != last } to weight.getOrElse(i) { 1 } }.filter { it.first.isNotEmpty() }
        if (bag.isEmpty()) return null
        var n = rnd.nextInt(bag.sumOf { it.second })
        for ((g, w) in bag) { if (n < w) return g.random(rnd); n -= w }
        return null
    }
}
