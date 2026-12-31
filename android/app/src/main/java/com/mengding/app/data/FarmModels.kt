package com.mengding.app.data

import kotlinx.serialization.Serializable

// 农场的存档（1.4.0）。挂在 ConfigState.farm 上；字段只增不改、全部有默认值，状态用字符串代号，规则都在 logic/Farm.kt。

/** 一格地。need、grown 是毫秒：长够 need 就熟，只有土是湿的时候 grown 才往上走 */
@Serializable
data class FarmCell(
    val crop: String = "",
    /** 哪一刻种下的；这一格会不会来虫由它和格子编号算出来 */
    val plantedAt: Long = 0,
    val grown: Long = 0,
    val need: Long = 0,
    /** 浇的水管到什么时候；空地也能先浇 */
    val wetUntil: Long = 0,
    /** 这一茬施过肥了 */
    val fert: Boolean = false,
    /** 这一茬的虫已经捉掉了 */
    val clean: Boolean = false,
)

/** 一块田。open = 已经开出来的格数，从第 0 格数起；没存过的田按 Farm.fields 里送的格数算 */
@Serializable
data class FarmField(val id: String = "", val open: Int = 0, val sprinkler: Boolean = false, val cells: List<FarmCell> = emptyList())

/** 一只动物。grown、prod 只在有东西吃的时候往上走（毫秒）；ready = 围栏里攒着没收的份数 */
@Serializable
data class FarmAnimal(
    val id: String = "", val kind: String = "",
    /** pen 围栏 / barn 谷仓 */
    val place: String = "pen",
    val slot: Int = 0, val grown: Long = 0, val prod: Long = 0, val ready: Int = 0,
)

/** 当天的订单；定下来就不变，免得卖掉一样东西订单跟着换 */
@Serializable
data class FarmOrder(val good: String = "", val n: Int = 0, val reward: Int = 0, val merchant: String = "", val done: Boolean = false)

/** 和收货商的往来：day 这一天，每人已经收了多少萌点的货 */
@Serializable
data class FarmTrade(val day: String = "", val sold: Map<String, Int> = emptyMap(), val order: FarmOrder = FarmOrder())

@Serializable
data class FarmState(
    /** 算到哪一刻了。手机时间往回调时它不动 */
    val at: Long = 0,
    val fields: List<FarmField> = emptyList(),
    /** 谷仓里自己种的、养出来的东西：代号 -> 件数。和 Economy.pantry（买来的）分开，只有这里的能卖 */
    val goods: Map<String, Int> = emptyMap(),
    /** 谷仓扩了几次 */
    val barnLevel: Int = 0,
    /** 买来的耗材：feed 饲料 / fert 化肥 / spray 农药 -> 份数 */
    val items: Map<String, Int> = emptyMap(),
    /** 存着的种子：作物代号 -> 份数，种一格用一份 */
    val seeds: Map<String, Int> = emptyMap(),
    /** 买过的工具：can 大水壶 / sickle 镰刀 */
    val tools: List<String> = emptyList(),
    val animals: List<FarmAnimal> = emptyList(),
    /** 下一只动物用的编号 */
    val nextId: Int = 1,
    /** 扩过位置的地方：pen / barn */
    val wide: List<String> = emptyList(),
    /** 食槽里还剩多少：pen / barn -> 数量，单位见 Farm.PORTION */
    val trough: Map<String, Long> = emptyMap(),
    val trade: FarmTrade = FarmTrade(),
)
