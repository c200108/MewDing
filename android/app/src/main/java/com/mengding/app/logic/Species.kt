package com.mengding.app.logic

/** 宠物图鉴。key 对应 assets/pets/<key>.webp */
data class Species(val key: String, val name: String, val defaultName: String, val intro: String)

object Catalog {
    val all = listOf(
        Species("cat", tr("小猫"), tr("叮叮"), tr("奶桃色小猫，额头有虎斑纹，尾巴总在摇")),
        Species("dog", tr("小狗"), tr("旺财"), tr("柴犬色大垂耳，被摸会吐舌头")),
        Species("guinea_pig", tr("豚鼠"), tr("团子"), tr("三花毛色，圆滚滚一只")),
        Species("sugar_glider", tr("蜜袋鼯"), tr("小飞"), tr("被拎起来会张开飞膜")),
        Species("snake", tr("小蛇"), tr("青青"), tr("盘成两圈，会吐分叉的小舌头")),
        Species("lizard", tr("蜥蜴"), tr("豹豹"), tr("豹纹守宫，咧嘴笑，环纹尾巴")),
        Species("chinchilla", tr("龙猫"), tr("灰灰"), tr("灰色大毛球，圆耳朵、蓬松大尾巴，开心了会原地蹦高")),
        Species("hamster", tr("仓鼠"), tr("瓜子"), tr("金黄色小圆球，吃东西会把腮帮子塞得鼓鼓的")),
        Species("turtle", tr("小乌龟"), tr("慢慢"), tr("背着六边形花纹的壳，走得慢吞吞，害羞就缩进壳里")),
        Species("bunny", tr("小兔"), tr("糯米"), tr("长耳朵小白兔，一蹦一蹦地走，被摸时耳朵耷拉下来")),
        Species("clownfish", tr("小丑鱼"), tr("尼莫"), tr("橙白条纹，在水里摆尾游，喝水改成吐泡泡")),
        Species("hedgehog", tr("刺猬"), tr("栗子"), tr("一身小刺，被拎起来或睡觉时缩成刺球")),
        Species("swan", tr("天鹅"), tr("白白"), tr("雪白的羽毛、橙色小嘴，走路一摇一摆地扇翅膀")),
        Species("pig", tr("小香猪"), tr("噜噜"), tr("粉嘟嘟的卷尾巴小猪，吃饭拱得最起劲")),
        Species("tarantula", tr("塔兰图拉毒蛛"), tr("八爪"), tr("红膝毛蛛，8 条腿交替爬行，其实很温顺")),
    )

    fun of(key: String) = all.firstOrNull { it.key == key } ?: all[0]

    /** 领养第 n 只（已经有 owned 只）的价格：第 2 只 150，之后每只 +100 */
    fun price(owned: Int): Int = 150 + (owned - 1).coerceAtLeast(0) * 100

    /** 等级：每级需要的累计经验 */
    private val levelExp = intArrayOf(0, 60, 150, 280, 450, 660, 910, 1200, 1530, 1900)

    fun level(exp: Int): Int = levelExp.indexOfLast { exp >= it } + 1

    fun expRange(exp: Int): Pair<Int, Int> {
        val lv = level(exp)
        val lo = levelExp[lv - 1]
        val hi = if (lv < levelExp.size) levelExp[lv] else lo
        return lo to hi
    }

    /** 升级解锁的新动作（需求 E4b）。动画还在画，先列出来 */
    val unlocks = listOf(3 to tr("打滚"), 5 to tr("转圈"), 7 to tr("坐下作揖"), 10 to tr("专属彩蛋动作"))
}
