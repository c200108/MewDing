package com.mengding.app.logic

import com.mengding.app.data.DayNote
import com.mengding.app.data.PrivateState
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 经期记录的扩展（1.4.0）：代号、往后几次、历史长短、体温、补齐、暂停预测。都是纯函数。
 * 只把记过的事实排出来，不打分，也不说「正常 / 不正常」。预测的算法还在 [Period]。
 */
object PeriodLog {
    // ---------------- 状态 ----------------

    const val NORMAL = "normal"
    const val PREGNANT = "pregnant"
    /** 暂停：产后、哺乳、吃药等，用户自己选，不问原因 */
    const val REST = "rest"
    val states = listOf(NORMAL to tr("正常记录"), PREGNANT to tr("孕期中"), REST to tr("调理中"))

    /** 能不能预测和提醒；认不出的代号（以后版本加的）当正常 */
    fun active(p: PrivateState): Boolean = p.periodState != PREGNANT && p.periodState != REST

    /** 界面、提醒、小组件、宠物动作都改用这个：暂停时没有任何预测；今天标成了经期，仍然算在经期里 */
    fun forecast(p: PrivateState, today: LocalDate = Time.today()): Period.Forecast {
        if (active(p)) return Period.forecast(p, today)
        val now = if (today.toString() in p.periodDays) Period.cycles(p.periodDays).firstOrNull { today >= it.start && today <= it.end } else null
        return Period.Forecast(28, 5, null, null, null, null, tr("预测已经暂停"), now)
    }

    // ---------------- 心情、症状的代号 ----------------

    /** old = 以前直接存进去的文字（中文、英文） */
    class Tag(val key: String, val name: String, val old: List<String>)

    val moods = listOf(
        Tag("happy", tr("开心"), listOf("开心", "Happy")),
        Tag("calm", tr("平静"), listOf("平静", "Calm")),
        Tag("irritable", tr("烦躁"), listOf("烦躁", "Irritable")),
        Tag("low", tr("低落"), listOf("低落", "Low")),
        Tag("sensitive", tr("敏感"), listOf("敏感", "Sensitive")),
    )
    val symptoms = listOf(
        Tag("cramps", tr("腹痛"), listOf("腹痛", "Cramps")),
        Tag("backache", tr("腰酸"), listOf("腰酸", "Back ache")),
        Tag("headache", tr("头痛"), listOf("头痛", "Headache")),
        Tag("breasts", tr("乳房胀痛"), listOf("乳房胀痛", "Tender breasts")),
        Tag("acne", tr("长痘"), listOf("长痘", "Acne")),
        Tag("fatigue", tr("疲惫"), listOf("疲惫", "Fatigue")),
        Tag("insomnia", tr("失眠"), listOf("失眠", "Insomnia")),
        Tag("appetite", tr("食欲大"), listOf("食欲大", "Cravings")),
    )

    private fun code(tags: List<Tag>, text: String) = tags.firstOrNull { text == it.key || text in it.old }?.key ?: text

    /** 显示用的文字；认不出的原样显示 */
    fun nameOf(tags: List<Tag>, key: String): String = tags.firstOrNull { it.key == key }?.name ?: key

    /** 旧记录换成新写法，换过的再换一次不变。旧的 pain = 0 分不清「不痛」和「没填」，一律当没填 */
    fun upgrade(n: DayNote): DayNote = n.copy(
        moods = n.moods.map { code(moods, it) }.distinct(),
        symptoms = n.symptoms.map { code(symptoms, it) }.distinct(),
        painSet = n.painSet || n.pain > 0,
    )

    /** 读存档、导入备份后都走一遍 */
    fun upgrade(p: PrivateState): PrivateState = p.notes.map { upgrade(it) }.let { if (it == p.notes) p else p.copy(notes = it) }

    /** 痛感 0～3；null = 没填 */
    fun pain(n: DayNote): Int? = if (n.painSet || n.pain > 0) n.pain else null
    /** v = null 是取消，回到没填 */
    fun setPain(n: DayNote, v: Int?): DayNote = n.copy(pain = (v ?: 0).coerceIn(0, 3), painSet = v != null)

    // ---------------- 现在到哪了 ----------------

    private fun past(p: PrivateState, today: LocalDate) = Period.cycles(p.periodDays).filter { it.start <= today }

    /** 末次月经：最近一次经期的第一天。孕期、暂停时也照样给 */
    fun lastStart(p: PrivateState, today: LocalDate = Time.today()): LocalDate? = past(p, today).lastOrNull()?.start

    /** 周期第几天，经期第一天是第 1 天。没有记录、暂停预测、离上次超过 [LONGEST] 天（多半是漏记）时不给 */
    fun cycleDay(p: PrivateState, today: LocalDate = Time.today()): Int? {
        if (!active(p)) return null
        val s = lastStart(p, today) ?: return null
        return (days(s, today) + 1).takeIf { it <= LONGEST }
    }

    private fun days(a: LocalDate, b: LocalDate) = ChronoUnit.DAYS.between(a, b).toInt()

    // ---------------- 往后几次 ----------------

    class Coming(val start: LocalDate, val end: LocalDate, val ovulation: LocalDate, val fertileFrom: LocalDate, val fertileTo: LocalDate)

    /** 往后推 n 次，都按同一个平均周期，越往后越不准。没有记录或暂停时是空的 */
    fun coming(p: PrivateState, today: LocalDate = Time.today(), n: Int = 3): List<Coming> {
        val f = forecast(p, today)
        val first = f.nextStart ?: return emptyList()
        return List(n) { i ->
            val s = first.plusDays(i.toLong() * f.cycleLen)
            val ov = s.minusDays(14)
            Coming(s, s.plusDays(f.periodLen - 1L), ov, ov.minusDays(5), ov.plusDays(1))
        }
    }

    // ---------------- 历史 ----------------

    /** 和 Period.forecast 一样，15～60 天以外的间隔多半是漏记或误点 */
    private const val SHORTEST = 15
    private const val LONGEST = 60

    /** 一个周期。length = 到下一次第一天的天数；counted = 算不算进平均（太短太长的照样列出来，但不算） */
    class Past(val start: LocalDate, val periodDays: Int, val length: Int, val counted: Boolean)
    /** list 旧的在前；一个能算的都没有时后三个是 null */
    class History(val list: List<Past>, val average: Int?, val longest: Int?, val shortest: Int?)

    /** 最近 n 个已经结束的周期；正在过的这个还不知道多长，不在里面 */
    fun history(p: PrivateState, today: LocalDate = Time.today(), n: Int = 12): History {
        val list = past(p, today).zipWithNext { a, b ->
            val len = days(a.start, b.start)
            Past(a.start, days(a.start, a.end) + 1, len, len in SHORTEST..LONGEST)
        }.takeLast(n)
        val ok = list.filter { it.counted }.map { it.length }
        return History(list, if (ok.isEmpty()) null else Math.round(ok.average()).toInt(), ok.maxOrNull(), ok.minOrNull())
    }

    /** 一次经期：哪天开始、几天、到下一次第一天隔几天（最近这次还不知道，是 null） */
    class Spell(val start: LocalDate, val days: Int, val next: Int?)

    /** 每一次经期，旧的在前。还没到的日子（补齐时标到后面去的）不算进天数 */
    fun spells(p: PrivateState, today: LocalDate = Time.today()): List<Spell> {
        val l = past(p, today)
        return l.mapIndexed { i, c -> Spell(c.start, days(c.start, minOf(c.end, today)) + 1, l.getOrNull(i + 1)?.let { days(c.start, it.start) }) }
    }

    // ---------------- 体温 ----------------

    class Temp(val day: LocalDate, val value: Double)

    /** from 到 to（都含）之间量过的体温，按日期排；没量的日子不补 */
    fun temps(p: PrivateState, from: LocalDate, to: LocalDate): List<Temp> = p.notes.mapNotNull { n ->
        val d = runCatching { LocalDate.parse(n.day) }.getOrNull()
        if (n.temp == null || d == null || d < from || d > to) null else Temp(d, n.temp)
    }.sortedBy { it.day }

    /** 加减按钮：一格 0.05，范围 34～42；还没量过时从 36.5 开始 */
    fun stepTemp(now: Double?, up: Boolean): Double {
        if (now == null) return 36.5
        val cell = Math.round(now * 20) + if (up) 1 else -1
        return cell.coerceIn(34 * 20L, 42 * 20L) / 20.0
    }

    fun tempText(v: Double): String = String.format(java.util.Locale.ROOT, "%.2f℃", v)

    // ---------------- 标第一天，后面几天点一下补齐 ----------------

    /** 只标这一天 */
    fun mark(p: PrivateState, day: LocalDate): PrivateState {
        val key = day.toString()
        return if (key in p.periodDays) p else p.copy(periodDays = p.periodDays + key, periodAuto = emptyList())
    }

    /**
     * day 是刚标的第一天时，按平时的长度后面还差哪几天。前两天标过（接着上一次）、后面几天已经有标记（往前补一天）、
     * 正在暂停预测，都不提补齐，返回空的。
     */
    fun missing(p: PrivateState, day: LocalDate): List<String> {
        val key = day.toString()
        if (key !in p.periodDays || !active(p)) return emptyList()
        val len = Period.forecast(p.copy(periodDays = p.periodDays - key), day).periodLen
        if ((-2L..len.toLong() + 1).any { it != 0L && day.plusDays(it).toString() in p.periodDays }) return emptyList()
        return (1L until len).map { day.plusDays(it).toString() }
    }

    /** 补齐，补的日子记在 periodAuto 里，可以用 [undoFill] 撤掉 */
    fun fill(p: PrivateState, day: LocalDate): PrivateState =
        missing(p, day).let { if (it.isEmpty()) p else p.copy(periodDays = p.periodDays + it, periodAuto = it) }

    /** 只撤掉补齐的，第一天留着 */
    fun undoFill(p: PrivateState): PrivateState =
        if (p.periodAuto.isEmpty()) p else p.copy(periodDays = p.periodDays - p.periodAuto.toSet(), periodAuto = emptyList())

    /** 取消一天；取消的是补齐的那段里的某天，说明已经结束了，后面补的一起去掉 */
    fun unmark(p: PrivateState, day: LocalDate): PrivateState {
        val key = day.toString()
        val gone = when {
            key in p.periodAuto -> p.periodAuto.filter { it >= key }.toSet()
            p.periodAuto.firstOrNull() == day.plusDays(1).toString() -> p.periodAuto.toSet() + key    // 第一天点错了，跟着它补的也不要
            else -> setOf(key)
        }
        return p.copy(periodDays = p.periodDays - gone, periodAuto = p.periodAuto - gone)
    }
}
