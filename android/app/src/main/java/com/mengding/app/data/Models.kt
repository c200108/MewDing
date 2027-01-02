package com.mengding.app.data

import com.mengding.app.logic.tr

import kotlinx.serialization.Serializable

/**
 * 数据分三层（需求 A5）：
 *  - [ConfigState]  配置：个人档案、设置、宠物、萌点。以后可以上云同步。明文存在 config.json。
 *  - [PrivateState] 个人敏感数据：喝水吃饭睡觉明细、经期、关心 TA。默认只在本机，加密存在 private.bin。
 *  - 公共资源：宠物精灵图等，在 assets 里，以后可以改成从服务器下载。
 */

@Serializable
enum class Gender(val label: String) { UNSET(tr("未填写")), FEMALE(tr("女")), MALE(tr("男")), PRIVATE(tr("不愿透露")) }

@Serializable
enum class SoundMode(val label: String) { SOFT(tr("轻柔提示音")), DING(tr("萌叮铃铛声")), PET(tr("宠物叫声")), SILENT(tr("静音（只震动）")) }

@Serializable
data class Meal(val label: String, val time: String)

@Serializable
data class Profile(
    val nickname: String = "",
    val gender: Gender = Gender.UNSET,
    val birthday: String? = null,
    val weightKg: Int? = null,
    val wake: String = "07:30",
    val sleep: String = "23:00",
    val meals: List<Meal> = listOf(Meal("早餐", "08:00"), Meal("午餐", "12:00"), Meal("晚餐", "18:30")),
    val onboarded: Boolean = false,
)

@Serializable
data class CloudPrefs(
    val enabled: Boolean = false,
    val config: Boolean = true,
    val water: Boolean = false,
    val sleep: Boolean = false,
    val meals: Boolean = false,
    val period: Boolean = false,
)

@Serializable
data class Settings(
    val waterGoalMl: Int = 2000,
    val cupMl: Int = 250,
    val waterIntervalMin: Int = 90,
    /** 喝水按进度提醒：从上一杯起算，剩的时间不够就勤一点（logic/WaterPlan.kt）；关掉就是固定间隔 */
    val waterSmart: Boolean = true,
    /** 自动食盆：部屋里的宠物饿了自己吃库存（logic/Feeding.kt） */
    val autoBowl: Boolean = false,
    val waterOn: Boolean = true,
    val mealOn: Boolean = true,
    val sleepOn: Boolean = true,
    val quietOn: Boolean = false,
    val quietStart: String = "12:30",
    val quietEnd: String = "13:30",
    /** 新用户默认萌叮铃铛声；老用户 config.json 里已经写着自己的选择，不受影响 */
    val sound: SoundMode = SoundMode.DING,
    /** null 表示跟随性别：女性默认打开，其他默认关闭 */
    val periodOn: Boolean? = null,
    val ovulationShown: Boolean = false,
    val periodAdvanceDays: Int = 2,
    val careTips: Boolean = true,
    val careModeOn: Boolean = false,
    /** 关心 TA 功能开关（提醒设置里）：null 跟随性别——女性默认开，男性和不愿透露默认关；开了便签里才有「关心 TA」 */
    val careOn: Boolean? = null,
    val persistentPet: Boolean = true,
    val floatingPet: Boolean = false,
    val stepWalk: Boolean = false,
    val privacyLock: Boolean = false,
    val disguise: Boolean = false,
    val iconAlias: String = "default",
    val petStyle: String = "pixel",
    val cloud: CloudPrefs = CloudPrefs(),
    /** 点宠物、按住宠物时发出叫声 */
    val petSoundOn: Boolean = true,
    /** 桌面宠物说话（文字气泡） */
    val speechOn: Boolean = true,
    val speechIntervalMin: Int = 30,
    val phrases: List<String> = DEFAULT_PHRASES,
    /** 1.3.1 以前的界面主题，现在只读：某种风格没单独选过配色时用它（ui/StyleLook.kt） */
    val uiTheme: String = "classic",
    /** 界面风格 → 配色代号（ui/Themes.kt），各风格分开记；没选过的不在里面 */
    val styleColor: Map<String, String> = emptyMap(),
    /** 界面风格 → 欢迎页代号（ui/StyleLook.kt 的 Welcomes） */
    val styleWelcome: Map<String, String> = emptyMap(),
    /** 弹窗、提示、按钮、开关等控件的画风：cream 奶油气泡 / comic 漫画贴纸 / line 清新线条 / pixel 像素游戏（ui/Md.kt）。存的一定是买过的（logic/StyleShop.kt），正在试用的看 ui/StyleTrial */
    val uiStyle: String = "line",
    /** 饭点时桌面宠物冒气泡提醒（点气泡就记这一餐） */
    val mealBubble: Boolean = true,
    /** 桌面宠物怎么跑：off 不跑；cross 横穿屏幕；edges 绕屏幕四条边跑 */
    val petRunMode: String = "cross",
    /** 横穿方向：auto 来回；left 一直向左；right 一直向右 */
    val petRunDir: String = "auto",
    /** 绕边方向：cw 顺时针；ccw 逆时针 */
    val petLapDir: String = "cw",
    /** 桌面宠物定时随机动一动（跑一趟、蹦一蹦、打滚转圈）；关着时它只在「陪我走路」+ 你在走路时才跑 */
    val petRandomMove: Boolean = false,
    /** 随机动一动的间隔（分钟），用户自己选 */
    val petRandomEveryMin: Int = 10,
    /** 旧版存的：桌面宠物多少分钟没人碰就自己躲到屏幕边上；0 = 不躲。-1 = 没存过。只用来换算，见 PetHide.secs */
    val petHideMin: Int = -1,
    /** 同上，按秒存；-1 = 还没在新版里选过 */
    val petHideSec: Int = -1,
    /** 小游戏的音效和背景音乐 */
    val gameSound: Boolean = true,
    /** 首页 HD-2D 小镇的背景音乐（场景右下角小喇叭开关） */
    val homeMusic: Boolean = true,
    /** 小游戏方向键、操作键按下时震一下 */
    val gameVibrate: Boolean = true,
    /** 显示字体（ui/AppFonts.kt）：system = 系统默认，其他的要先联网下载 */
    val fontKey: String = "system",
    /** 字号倍数（我的 → 显示字体 → 字号，ui/AppFonts.kt 的 FontSizes）：1 = 标准（原来的字号），全 App 的 sp 文字按它缩放 */
    val fontScale: Float = 1f,
    /** 本地天气：用户主动同意获取大致位置后才打开（ui/Weather.kt） */
    val localWeather: Boolean = false,
    /** 首页动态背景（2D）：auto = 按时间 / 天气 / 节日自动换，否则固定某个场景（ui/LiveScene.kt 的 Scenes.ALL） */
    val homeScene: String = "auto",
    /** 首页用 3D 小屋（Unity）；关掉或手机不支持时用上面的 2D 场景。老存档没有这个字段的当作打开（以前默认就是开的）；1.2.0 起新装的默认关，见 Store.fresh */
    val home3d: Boolean = true,
    /** 首页「我的组件」放哪几样、什么顺序（logic/HomeWidgets.kt）；null = 1.3.2 以前的存档，先用默认的，首页说一次再写上 */
    val homeWidgets: List<String>? = null,
    /** 立体场景资源包问到第几版了（ScenePackInfo.VERSION）：每一版只在首页问一次要不要下载 */
    val sceneAsked: Int = 0,
    /** 特殊场景（Unity 首页）的风格：只剩 hd2d（4.0.13 删了 voxel 微体素，老设置读入时由 Store.migrateConfig 换成 hd2d） */
    val sceneStyle: String = "hd2d",
    /** 特殊场景里显示 360° 遥控杆，拖动控制带出门的宠物行走（我的 → 界面主题 → 首页动态背景 → 特殊场景下的开关；默认关） */
    val joystick: Boolean = false,
    /** 立体场景动起来时跑多少帧：30 / 60 / 90 / 120，屏幕不支持的不能选（unity/SceneFps.kt；1.3.1 起，默认 30） */
    val sceneFps: Int = 30,
    /** 4.0.24：特殊场景左上角显示小地图（整张场景缩略图 + 宠物位置 + 屋门 / 主要建筑 + 当前镜头框；我的 → 界面主题 → 特殊场景下的开关；默认关） */
    val minimap: Boolean = false,
    /** 拍照的说明文字带上宠物所在的坐标（logic/Photo.kt；默认关） */
    val photoCoord: Boolean = false,
    /** 只锁经期页（ui/PeriodPages.kt 的 PeriodLock） */
    val periodLock: Boolean = false,
    /** 经期提醒直说；默认只写「日程提醒」。开着「通知伪装」时一律按伪装的说法 */
    val periodPlain: Boolean = false,
    /** 立体场景报过它有农场（ready 里的 farm = 1）；没有的话农场的入口全都不出现 */
    val farmScene: Boolean = false,
    /** 首页 2D 场景说话气泡的样式：cream 奶油可爱 / comic 卡通漫画 / line 简约线条 / ink 国漫水墨 / pixel 像素复古（ui/SceneBubble.kt） */
    val bubbleStyle: String = "cream",
    /** 已经看过的新手轻提示（按页面记：home / notes / shop / games / room / floating） */
    val tipsSeen: List<String> = emptyList(),
    /** 读取系统「健康数据共享」里的睡眠和步数（默认关，logic/HealthData.kt） */
    val healthData: Boolean = false,
    /** 用手机的计步传感器数今天的步数、记夜里多久没亮屏（logic/PhoneLog.kt；1.3.1 起，默认关，只存本机） */
    val phoneSteps: Boolean = false,
    val phoneNight: Boolean = false,
    /** 神秘任务抽到走路时不愿意给「身体活动」权限：以后不再抽走路 */
    val mysteryNoSteps: Boolean = false,
    /** 节日里首页画框换装饰、宠物说一句祝福、送限定服装 */
    val festive: Boolean = true,
    /** 自启动、后台锁定没有接口能查，只能用户去系统页设好后自己打勾 */
    val autostartChecked: Boolean = false,
)

/** 宠物默认会说的话（用户可以改） */
val DEFAULT_PHRASES = listOf(
    "今天也要加油呀",
    "记得好好喝水哦",
    "坐久了，起来伸个懒腰吧",
    "别忘了按时吃饭",
    "你已经很棒啦",
    "累了就歇一会儿，我陪着你",
    "深呼吸，放松一下肩膀",
    "今天也要对自己好一点",
    "早点睡，明天会更好",
)

@Serializable
data class Pet(
    val id: String,
    val species: String,
    val name: String,
    val stamina: Float = 85f,
    val satiety: Float = 80f,
    val hydration: Float = 80f,
    val exp: Int = 0,
    val sleeping: Boolean = false,
    /** 是你哄睡的：睡到精神好（体力 80）才自己醒；累趴下的睡到 30 就醒 */
    val lulled: Boolean = false,
    val adoptedAt: Long = 0,
    /** 旧版（0.3.0 开发中）的单件服装字段，读到后会迁移到 wearing */
    val outfit: String? = null,
    /** 正在穿的服装 key，每个分类最多一件，见 assets/outfits/outfits.json */
    val wearing: List<String> = emptyList(),
) {
    /** 实际穿着的：兼容旧字段 */
    val worn: List<String> get() = wearing.ifEmpty { listOfNotNull(outfit) }
}

/** 每天清零的计数 */
@Serializable
data class Daily(
    val date: String = "",
    val reminderPts: Int = 0,
    val gamePts: Int = 0,
    val gameSeconds: Int = 0,
    val companionMinutes: Int = 0,
    val companionPts: Int = 0,
    val waterGoalAwarded: Boolean = false,
    val sleepAwarded: Boolean = false,
    val recordAwarded: Boolean = false,
    val petExp: Int = 0,
    val waterOff: Boolean = false,
    /** 今天已经领过萌点的小游戏（adv / pac / link），每种每天一次 */
    val gamesAwarded: List<String> = emptyList(),
    /** 今日小任务：0 点后第一次打开时从池里抽 3 条（logic/Tasks.kt），领过的记在 tasksClaimed，全勤奖领过记 tasksBonus */
    val tasks: List<String> = emptyList(),
    val tasksClaimed: List<String> = emptyList(),
    val tasksBonus: Boolean = false,
    /** 今天的小任务进度：摸摸次数、玩了几局游戏、改了几次便签、喂了几次部屋宠物、完成了几次自定义提醒 */
    val pets: Int = 0,
    val games: Int = 0,
    val notes: Int = 0,
    val feeds: Int = 0,
    val customs: Int = 0,
    /** 今天的神秘任务（1.3.1 起）：空 = 还没揭开；领过记 mysteryClaimed。不算进全勤奖 */
    val mystery: String = "",
    val mysteryClaimed: Boolean = false,
    /** 今天走了几步（打开了计步才有，logic/PhoneLog.kt） */
    val steps: Int = 0,
    /** 今天完整陪完几次专注（前 4 次有萌点，logic/Focus.kt） */
    val focusDone: Int = 0,
)

@Serializable
data class Economy(
    val points: Int = 0,
    val lastCheckIn: String? = null,
    val checkInStreak: Int = 0,
    /** 补签卡：哪个月（yyyy-MM）用了几张，每月 2 张、不累积（logic/Economy.kt） */
    val makeupMonth: String = "",
    val makeupUsed: Int = 0,
    val waterStreak: Int = 0,
    val lastWaterGoalDay: String? = null,
    val sleepStreak: Int = 0,
    val lastSleepDay: String? = null,
    /** 打卡领养得到的免费领养次数 */
    val freeAdopts: Int = 0,
    val waterAdoptClaimed: Boolean = false,
    val sleepAdoptClaimed: Boolean = false,
    /** 买过的服装 */
    val ownedOutfits: List<String> = emptyList(),
    /** 小游戏最高分：pac = 萌宠吃豆，adv = 萌叮大冒险 */
    val gameBest: Map<String, Int> = emptyMap(),
    /** 萌叮大冒险已解锁到第几关 */
    val advUnlocked: Int = 1,
    /** 库存：商店买的食物、饮料，key -> 个数 */
    val pantry: Map<String, Int> = emptyMap(),
    /** 小游戏道具：key -> 个数（logic/GameItems.kt） */
    val gameItems: Map<String, Int> = emptyMap(),
    /** 成就徽章用的累计数：签到天数、摸摸次数、小游戏领到萌点的次数（摸摸和游戏从徽章上线起才开始记） */
    val checkInDays: Int = 0,
    val petCount: Int = 0,
    val gameClaims: Int = 0,
    /** 每个徽章已经领过奖的等级（0 = 还没解锁） */
    val badges: Map<String, Int> = emptyMap(),
    /** 徽章上线时用已有记录补算过了（只补一次累计签到天数） */
    val badgesSeeded: Boolean = false,
)

@Serializable
data class Snooze(val kind: String, val at: Long, val extra: String = "")

/** 回忆相册的一条（logic/PetGrowth.kt）。名字、物种、穿着存当时的；title 为空的只是占位，不显示 */
@Serializable
data class PetMemory(
    val key: String, val t: Long, val petId: String, val name: String, val species: String,
    val title: String = "", val worn: List<String> = emptyList(),
    /** 场景照片的文件名（logic/AlbumPhotos.kt）；空的是文字回忆。没带宠物拍的，petId、name、species 是空的 */
    val photo: String = "",
)

/** 一次专注：从 startAt 到 endAt，共 minutes 分钟 */
@Serializable
data class FocusRun(val startAt: Long, val endAt: Long, val minutes: Int)

/** 图鉴：found 每样捡到过几个；taken 今天捡过哪几处（场景:第几处）；pts 今天从图鉴得了多少萌点 */
@Serializable
data class DexState(val found: Map<String, Int> = emptyMap(), val day: String = "", val taken: List<String> = emptyList(), val pts: Int = 0)

/** 用萌点买的界面风格（清新线条免费，不用记）。trials：trialDay 那天每种试用了几次；notice：要不要弹一次「搬进商店了」 */
@Serializable
data class StyleOwn(val owned: List<String> = emptyList(), val trialDay: String = "", val trials: Map<String, Int> = emptyMap(), val notice: Boolean = false)

@Serializable
data class ConfigState(
    val profile: Profile = Profile(),
    val settings: Settings = Settings(),
    val pets: List<Pet> = emptyList(),
    val outingId: String? = null,
    val economy: Economy = Economy(),
    val daily: Daily = Daily(),
    val lastSimAt: Long = 0,
    val doubleRecoveryUntil: Long = 0,
    val lastAlarmCheck: Long = 0,
    val snoozes: List<Snooze> = emptyList(),
    /** 最近一次排好的闹钟时间（提醒体检里显示「下一个闹钟」） */
    val alarmAt: Long = 0,
    /** 最近一次排闹钟是什么时候（判断「应响未响」时，这之前改过的提醒不算漏） */
    val scheduledAt: Long = 0,
    /** 排闹钟那一刻手机已经开机多久：和 [scheduledAt] 对着看，就知道中间有没有关过机、改过时间 */
    val scheduledUp: Long = 0,
    /** 「提醒晚了没响」上次是什么时候提示的；点掉后到什么时候之前不再提示 */
    val missedToldAt: Long = 0,
    val missedMuteUntil: Long = 0,
    /** 最近一次导出（或导入）备份的时间；首页的备份提示上次点掉的时间 */
    val lastBackupAt: Long = 0,
    val backupAskAt: Long = 0,
    /** 回忆相册 */
    val album: List<PetMemory> = emptyList(),
    /** 图鉴小玩法（logic/Dex.kt） */
    val dex: DexState = DexState(),
    /** 正在进行的专注；null = 没在专注 */
    val focus: FocusRun? = null,
    /** 看过（或装的时候就是）哪一版的更新日志；和现在的版本不同就弹一次「更新了什么」 */
    val seenVersion: String = "",
    /** 界面风格买了哪些；null = 1.2.0 之前的存档，读入时由 StyleShop.migrate 补上 */
    val styleShop: StyleOwn? = null,
    /** 宠物哪一天说过节日祝福（一天只说一次） */
    val festiveSaid: String = "",
    /** 农场，规则在 logic/Farm.kt */
    val farm: FarmState = FarmState(),
)

// ---------------- 个人敏感数据 ----------------

@Serializable
data class WaterLog(val t: Long, val ml: Int, /** 喝的是什么，见 logic/WaterPlan.kt 的 Drinks */ val kind: String = "water")

@Serializable
data class MealLog(val day: String, val label: String, val t: Long, val note: String = "")

/** day 是"哪一晚"：晚上睡觉那天的日期 */
@Serializable
data class SleepLog(val day: String, val bedAt: Long? = null, val wakeAt: Long? = null, val quality: Int = 0)

@Serializable
data class DayNote(
    val day: String,
    val flow: Int = 0,
    val pain: Int = 0,
    val moods: List<String> = emptyList(),
    val symptoms: List<String> = emptyList(),
    /** 体温，摄氏度；null = 没量 */
    val temp: Double? = null,
    val memo: String = "",
    /** 选过痛感了。以前 pain = 0 分不清「不痛」和「没填」；moods、symptoms 存代号，见 logic/PeriodLog.kt */
    val painSet: Boolean = false,
)

@Serializable
data class CarePerson(
    val id: String,
    val name: String,
    val lastStart: String? = null,
    val cycle: Int = 28,
    val length: Int = 5,
)

/** 一天一条心情。mood 是 logic/Moods.kt 里的代号，不是分数 */
@Serializable
data class MoodLog(val day: String, val mood: String, val text: String = "", val t: Long = 0)

@Serializable
data class PrivateState(
    val water: List<WaterLog> = emptyList(),
    val meals: List<MealLog> = emptyList(),
    val sleeps: List<SleepLog> = emptyList(),
    /** 标记为经期的日期（yyyy-MM-dd） */
    val periodDays: List<String> = emptyList(),
    val notes: List<DayNote> = emptyList(),
    val care: List<CarePerson> = emptyList(),
    /** 自定义提醒（吃药、久坐、护眼、护肤……）和它们的完成 / 跳过记录 */
    val customs: List<CustomReminder> = emptyList(),
    val customLog: List<CustomLog> = emptyList(),
    /** 每日心情 */
    val moods: List<MoodLog> = emptyList(),
    /** 经期状态：normal / pregnant / rest，后两种不预测、不提醒 */
    val periodState: String = "normal",
    /** 上一次「补齐」补上的日子，用来撤销 */
    val periodAuto: List<String> = emptyList(),
)

/**
 * 自定义提醒（需求 C）。时间方式二选一：fixed 每天几个固定时刻（times）；interval 在 from–to 时段里每隔 everyMin 分钟。
 * 重复：daily 每天 / workdays 工作日（含法定放假和调休，logic/Workdays.kt） / weekdays 自选周几（1 = 周一 … 7 = 周日）。endDate 之后不再提醒。
 */
@Serializable
data class CustomReminder(
    val id: String,
    val name: String,
    /** 小图标：pill 药丸 / stretch 伸展 / eye 眼睛 / skin 护肤 / bell 铃铛（ui/Icons.kt） */
    val icon: String = "bell",
    val mode: String = "fixed",
    val times: List<String> = listOf("09:00"),
    val everyMin: Int = 60,
    val from: String = "09:00",
    val to: String = "18:00",
    val repeat: String = "daily",
    val weekdays: List<Int> = emptyList(),
    val endDate: String? = null,
    val enabled: Boolean = true,
)

/** 自定义提醒的一次完成（slot 是到点的时刻 "08:00"，首页提前打勾也记对应时刻）；skipped = 今天跳过 */
@Serializable
data class CustomLog(val id: String, val day: String, val t: Long, val slot: String = "", val skipped: Boolean = false)

// ---------------- 便签 ----------------

@Serializable
enum class BlockType { TEXT, IMAGE, AUDIO, TABLE, VIDEO }

/** 段落格式：整段生效 */
@Serializable
data class TextSpec(
    /** 0 小、1 正文、2 大、3 标题 */
    val size: Int = 1,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strike: Boolean = false,
    /** 颜色序号，见 NoteColors */
    val color: Int = 0,
    /** 0 左、1 中、2 右 */
    val align: Int = 0,
    /** 0 无、1 圆点、2 数字、3 待办 */
    val list: Int = 0,
    val quote: Boolean = false,
)

@Serializable
data class Block(
    val id: String,
    val type: BlockType = BlockType.TEXT,
    val text: String = "",
    val spec: TextSpec = TextSpec(),
    val checked: Boolean = false,
    /** 图片、音频：存在 filesDir/notes_media/ 下的文件名 */
    val file: String? = null,
    val durationMs: Long = 0,
    /** 音频是录音还是插入的文件 */
    val recorded: Boolean = false,
    val table: List<List<String>> = emptyList(),
)

@Serializable
enum class Repeat(val label: String) {
    ONCE(tr("仅一次")), DAILY(tr("每天")), WORKDAYS(tr("工作日")), WEEKENDS(tr("休息日")), DATES(tr("特定日期"))
}

@Serializable
enum class RemindMode(val label: String) { BUBBLE(tr("仅弹气泡")), BUBBLE_SOUND(tr("气泡 + 铃声 + 震动")) }

@Serializable
data class NoteReminder(
    val enabled: Boolean = true,
    val time: String = "09:00",
    val repeat: Repeat = Repeat.ONCE,
    /** 仅一次的日期 */
    val date: String? = null,
    /** 特定日期 */
    val dates: List<String> = emptyList(),
    val mode: RemindMode = RemindMode.BUBBLE_SOUND,
    /** 气泡里显示的话，空就用便签标题 */
    val text: String = "",
)

@Serializable
data class Note(
    val id: String,
    val title: String = "",
    val blocks: List<Block> = emptyList(),
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val pinned: Boolean = false,
    val reminder: NoteReminder? = null,
    /** 这条便签用哪款字体（AppFonts 的 key）；空 = 跟随界面字体 */
    val font: String = "",
    /** 行间距：0 紧凑、1 标准、2 宽松、3 很宽，见 NoteGap */
    val lineGap: Int = 1,
)

/** 回收站里的便签（logic/NoteTrash.kt） */
@Serializable
data class TrashedNote(val note: Note, val deletedAt: Long)

/** 一条待办。date + time 不为空就到点提醒一次；doneAt > 0 是做完了 */
@Serializable
data class Todo(
    val id: String,
    val text: String = "",
    val date: String? = null,
    val time: String? = null,
    val createdAt: Long = 0,
    val doneAt: Long = 0,
)

@Serializable
data class NotesState(val notes: List<Note> = emptyList(), val trash: List<TrashedNote> = emptyList(), val todos: List<Todo> = emptyList())
