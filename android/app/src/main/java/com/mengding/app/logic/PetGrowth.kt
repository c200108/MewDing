package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import com.mengding.app.data.Pet
import com.mengding.app.data.PetMemory
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 宠物的成长线：亲密度、相册、纪念日。
 * 亲密度由「在一起的天数」和「宠物自己的经验」（摸摸、喂食、出门陪伴）推出来，不单独存；和你自己的喝水吃饭打卡没有关系。
 */
object PetGrowth {
    data class Stage(val need: Int, val name: String)

    val stages = listOf(Stage(0, tr("初次见面")), Stage(40, tr("熟悉起来")), Stage(120, tr("亲密伙伴")), Stage(300, tr("形影不离")), Stage(600, tr("一辈子的好朋友")))

    /** 到这一档，桌面宠物多一个「连招」 */
    const val COMBO_STAGE = 3

    /** 在一起第几天（领养当天是第 1 天） */
    fun daysTogether(p: Pet, today: LocalDate): Int =
        if (p.adoptedAt <= 0) 1 else (ChronoUnit.DAYS.between(Time.dateOf(p.adoptedAt), today).toInt() + 1).coerceAtLeast(1)

    fun bond(p: Pet, today: LocalDate): Int = daysTogether(p, today).coerceAtMost(365) + p.exp / 4

    fun stage(bond: Int): Int = stages.indexOfLast { bond >= it.need }

    /** 今天是纪念日就返回「100 天」「1 周年」这样的说法。闰年 2 月 29 日领养的，平年算 2 月 28 日 */
    fun anniversary(p: Pet, today: LocalDate): String? {
        if (p.adoptedAt <= 0) return null
        val from = Time.dateOf(p.adoptedAt)
        val years = today.year - from.year
        if (years >= 1 && from.plusYears(years.toLong()) == today) return tr("{0} 周年", years)
        return when (daysTogether(p, today)) { 7 -> tr("7 天"); 30 -> tr("30 天"); 100 -> tr("100 天"); else -> null }
    }

    /** 文字回忆最多留多少条（15 只宠物每只都全记满也够）；照片另算，见 AlbumPhotos.MAX */
    internal const val KEEP = 400

    /** 文字回忆超了就去掉最早的几条，照片一张都不动 */
    internal fun trim(list: List<PetMemory>): List<PetMemory> {
        var over = list.count { it.photo.isEmpty() } - KEEP
        return if (over <= 0) list else list.filterNot { it.photo.isEmpty() && over-- > 0 }
    }

    /**
     * 把新发生的事记进相册：领养、升到有新动作的等级、亲密度升档、第一次穿衣服、纪念日。每件事只记一次（key 不重复）。
     * 老用户第一次用到相册：领养按当时的日期补上；等级和亲密度只记现在到了哪一档，不把以前每一档都补成今天。
     */
    fun settle(st: ConfigState, now: Long): ConfigState {
        val today = Time.dateOf(now)
        val have = st.album.mapTo(HashSet()) { it.key }
        val add = ArrayList<PetMemory>()
        for (p in st.pets) {
            fun put(key: String, title: String, t: Long = now, worn: List<String> = p.worn) {
                if (have.add("${p.id}|$key")) add += PetMemory("${p.id}|$key", t, p.id, p.name, p.species, title, worn)
            }
            val known = "${p.id}|adopt" in have
            put("adopt", tr("来到萌叮的第一天"), if (p.adoptedAt > 0) p.adoptedAt else now, if (known) p.worn else emptyList())
            val lv = Catalog.level(p.exp)
            val reached = Catalog.unlocks.filter { lv >= it.first }
            val bs = stage(bond(p, today))
            if (known) {
                reached.forEach { (need, name) -> put("lv$need", tr("升到 {0} 级，学会了{1}", need, name)) }
                for (k in 1..bs) put("bond$k", tr("你们成了「{0}」", stages[k].name))
            } else {
                // 以前就到了的：只写最高的一档，其余只占住 key，不出现在相册里
                reached.lastOrNull()?.let { put("lv${it.first}", tr("已经 {0} 级，会{1}了", lv, it.second)) }
                reached.dropLast(1).forEach { put("lv${it.first}", "") }
                if (bs >= 1) put("bond$bs", tr("你们已经是「{0}」", stages[bs].name))
                for (k in 1 until bs) put("bond$k", "")
            }
            if (p.worn.isNotEmpty()) put("wear", if (known) tr("第一次打扮自己") else tr("穿着喜欢的衣服"))
            anniversary(p, today)?.let { put("day$it", tr("在一起 {0}", it)) }
        }
        return if (add.isEmpty()) st else st.copy(album = trim(st.album + add))
    }

    /** 相册里要显示的，新的在前；petId = null 是全部宠物。没带宠物时拍的照片，每只的相册里都有 */
    fun shown(st: ConfigState, petId: String?): List<PetMemory> =
        st.album.filter { it.title.isNotEmpty() && (petId == null || it.petId == petId || it.petId.isEmpty()) }.sortedByDescending { it.t }
}
