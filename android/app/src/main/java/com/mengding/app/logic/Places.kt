package com.mengding.app.logic

/** 首页特殊场景里的一个地方。id 和 Unity 的场景编号一致（PixelWorld 的 PwScene.Ids）；region = 它在哪张大地图里 */
data class Place(val id: String, val title: String, val region: String) {
    /** 大地图（在外面走的），不是推门进去的屋子 */
    val outdoor: Boolean get() = id == region
}

/** 能去的地方都在这里：室外的大地方，还有每个大地方里能推门进去的屋子（宠物部屋算在小镇里）。
 * 1.4.3 起室外 13 处连成一整片，走着就能到；光圈只用来进出屋子 */
object Places {
    const val TOWN = "RikaTown"

    val ALL: Map<String, Place> = buildMap {
        fun area(id: String, title: String, vararg rooms: Pair<String, String>) {
            put(id, Place(id, title, id))
            rooms.forEach { (r, name) -> put(r, Place(r, name, id)) }
        }
        area(TOWN, tr("萌叮小镇"),
            "PetRoom" to tr("宠物部屋"), "clocktower" to tr("钟楼"), "library" to tr("图书馆"), "bathhouse" to tr("汤屋"), "teahouse" to tr("茶屋"), "bakery" to tr("面包房"),
            "greenhouse" to tr("花店温室"), "inn" to tr("旅馆"), "postoffice" to tr("叮咚邮局"), "dojo" to tr("道场"), "shrine" to tr("神社"), "farmhouse" to tr("农舍"), "barn" to tr("谷仓"))
        area("pineforest", tr("松果林地"),
            "pineshop" to tr("松果杂货铺"), "mushroomhouse" to tr("蘑菇屋"), "treehouse" to tr("树屋"), "mill" to tr("水车磨坊"), "ranger" to tr("护林木屋"), "crystalcave" to tr("水晶洞"))
        area("mapleterrace", tr("红枫台地")); area("mapleroad", tr("枫林路")); area("deerlake", tr("鹿鸣潭")); area("crossroad", tr("岔路口")); area("snowridge", tr("雪岭"))
        area("earhill", tr("兔耳坡")); area("towngate", tr("小镇路牌")); area("woodvillage", tr("林间小村")); area("southcoast", tr("南边海岸"))
        area("coralharbor", tr("珊瑚港"),
            "lighthouse" to tr("灯塔"), "seacatdiner" to tr("海猫餐馆"), "shipyard" to tr("修船坞"), "seagallery" to tr("海底观景廊"), "conch" to tr("海螺屋"), "captain" to tr("船长室"))
        area("goldsands", tr("金沙原"),
            "domeinn" to tr("圆顶驿站"), "bigtent" to tr("商队大帐"), "cattemple" to tr("猫神殿"), "observ" to tr("观星台"), "pottery" to tr("陶器坊"))
    }

    operator fun get(id: String): Place? = ALL[id]

    /** 显示名；不认识的编号当作在小镇 */
    fun title(id: String): String = (ALL[id] ?: ALL.getValue(TOWN)).title

    /** 在哪张大地图里（大地图就是它自己） */
    fun region(id: String): String = ALL[id]?.region ?: id

    fun isOutdoor(id: String): Boolean = ALL[id]?.outdoor == true

    /** 走过去不用换场景：同一个地方，或者都在室外（室外连成一整片） */
    fun joined(a: String, b: String): Boolean = a == b || (isOutdoor(a) && isOutdoor(b))

    /** 推门进去的屋子（包括宠物部屋） */
    fun isRoom(id: String): Boolean = ALL[id]?.outdoor == false
}
