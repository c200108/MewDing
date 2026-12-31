package com.mengding.app.logic

import com.mengding.app.data.PrivateState
import java.time.LocalDate

/** 给医生看的记录：挑哪些写、写成哪几行（纯计算）。只把记过的列出来，不算平均、不下结论。画成 PDF 在 [PeriodPdf] */
object PeriodReport {
    /** 心情和备注最私人，默认不写 */
    data class Pick(val cycles: Boolean = true, val flow: Boolean = true, val symptoms: Boolean = true,
                    val mood: Boolean = false, val temp: Boolean = true, val memo: Boolean = false) {
        val any get() = cycles || flow || symptoms || mood || temp || memo
    }

    enum class Kind { TITLE, HEAD, ROW, NOTE }
    class Line(val kind: Kind, val text: String)

    val flows = listOf(tr("少"), tr("中"), tr("多"))
    val pains = listOf(tr("不痛"), tr("轻微"), tr("明显"), tr("很痛"))

    fun from(today: LocalDate, months: Int): LocalDate = today.minusMonths(months.toLong()).plusDays(1)

    fun build(p: PrivateState, today: LocalDate, months: Int, k: Pick): List<Line> {
        val from = from(today, months)
        val out = mutableListOf(Line(Kind.TITLE, tr("经期记录")), Line(Kind.NOTE, tr("{0} 到 {1}", from, today)))
        if (k.cycles) {
            out += Line(Kind.HEAD, tr("每次经期"))
            val l = PeriodLog.spells(p, today).filter { it.start >= from }
            l.forEach { s ->
                out += Line(Kind.ROW, s.start.toString() + "　" + tr("{0} 天", s.days) + (s.next?.let { " · " + tr("到下一次开始隔 {0} 天", it) } ?: ""))
            }
            if (l.isEmpty()) out += Line(Kind.NOTE, tr("这段时间没有记录"))
        }
        if (k.flow || k.symptoms || k.mood || k.temp || k.memo) {
            out += Line(Kind.HEAD, tr("每天的记录"))
            val marked = p.periodDays.toSet()
            val rows = p.notes.mapNotNull { n ->
                val d = runCatching { LocalDate.parse(n.day) }.getOrNull()?.takeIf { it in from..today } ?: return@mapNotNull null
                val on = n.day in marked
                val bits = buildList {
                    if (k.flow && on) {
                        flows.getOrNull(n.flow - 1)?.let { add(tr("流量") + tr("：") + it) }
                        PeriodLog.pain(n)?.let { pains.getOrNull(it) }?.let { add(tr("痛感") + tr("：") + it) }
                    }
                    if (k.symptoms && n.symptoms.isNotEmpty()) add(n.symptoms.joinToString(tr("、")) { PeriodLog.nameOf(PeriodLog.symptoms, it) })
                    if (k.mood && n.moods.isNotEmpty()) add(tr("心情") + tr("：") + n.moods.joinToString(tr("、")) { PeriodLog.nameOf(PeriodLog.moods, it) })
                    if (k.temp && n.temp != null) add(PeriodLog.tempText(n.temp))
                    if (k.memo && n.memo.isNotBlank()) add(tr("备注") + tr("：") + n.memo.trim())
                }
                if (bits.isEmpty()) null else d to d.toString() + "　" + (if (on && k.cycles) tr("经期") + " · " else "") + bits.joinToString(" · ")
            }.sortedBy { it.first }
            rows.forEach { out += Line(Kind.ROW, it.second) }
            if (rows.isEmpty()) out += Line(Kind.NOTE, tr("这段时间没有记录"))
        }
        return out
    }
}
