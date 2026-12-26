package com.mengding.app.logic

import com.mengding.app.data.MoodLog
import com.mengding.app.data.PrivateState
import java.time.LocalDate

/** 每日心情：一天一条，当天随时能改。只记录，不打分、不分析、不评价 */
object Moods {
    class Mood(val key: String, val emoji: String, val name: String)

    const val MAX = 100

    val all = listOf(
        Mood("happy", "😄", tr("开心")), Mood("calm", "😌", tr("平静")), Mood("plain", "😐", tr("普通")),
        Mood("tired", "😪", tr("累了")), Mood("sad", "😢", tr("难过")), Mood("angry", "😤", tr("生气")),
    )

    fun of(key: String?): Mood? = all.firstOrNull { it.key == key }

    /** 记下或改掉今天的；以前的日子不动 */
    fun set(p: PrivateState, today: LocalDate, mood: String, text: String, now: Long): PrivateState {
        val day = today.toString()
        return p.copy(moods = (p.moods.filterNot { it.day == day } + MoodLog(day, mood, text.trim().take(MAX), now)).sortedBy { it.day })
    }

    fun clear(p: PrivateState, today: LocalDate): PrivateState = p.copy(moods = p.moods.filterNot { it.day == today.toString() })
}
