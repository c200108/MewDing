package com.mengding.app.data

import com.mengding.app.logic.tr

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** 本地存储。改动先进内存，界面马上看到；写文件交给后台线程（[BackgroundSaver]），要确保写完时调 [flush]。 */
object Store {
    /** 新装的空存档：带上 styleShop，和老存档区分开；首页先用像素场景，立体场景要另外下载 */
    fun fresh() = ConfigState(styleShop = StyleOwn(), settings = Settings(home3d = false, homeWidgets = com.mengding.app.logic.HomeWidgets.DEFAULT))

    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private lateinit var dir: File
    private val _config = MutableStateFlow(fresh())
    private val _private = MutableStateFlow(PrivateState())
    private val _notes = MutableStateFlow(NotesState())
    val notes: StateFlow<NotesState> = _notes
    val config: StateFlow<ConfigState> = _config
    val private: StateFlow<PrivateState> = _private

    val cfg get() = _config.value
    val priv get() = _private.value
    val notesNow get() = _notes.value

    /** 便签里的图片、音频放这里（App 私有目录，别的 App 看不到） */
    val mediaDir: File get() = File(dir, "notes_media").also { it.mkdirs() }

    /** 启动时发现数据文件坏了：names 是哪几类；restored = 已经用上一份恢复，否则两份都读不出来 */
    data class Damage(val restored: List<String>, val lost: List<String>)
    private val _damage = MutableStateFlow<Damage?>(null)
    val damage: StateFlow<Damage?> = _damage
    fun damageSeen() { _damage.value = null }

    /** 有记录还没存进手机（多半是存储满了），全部补存上了才变回 false */
    private val _saveFailed = MutableStateFlow(false)
    val saveFailed: StateFlow<Boolean> = _saveFailed

    fun init(ctx: Context) {
        dir = ctx.filesDir
        val restored = mutableListOf<String>(); val lost = mutableListOf<String>()
        fun <T : Any> load(name: String, label: String, decode: (ByteArray) -> T): T? {
            val r = SafeFile(dir, name).read(decode)
            if (r.state == SafeFile.State.RESTORED) restored += label
            if (r.state == SafeFile.State.LOST) lost += label
            return r.value
        }
        load("config.json", tr("设置、宠物和萌点")) { json.decodeFromString(ConfigState.serializer(), String(it, Charsets.UTF_8)) }?.let { loaded ->
            val migrated = migrateConfig(loaded)
            _config.value = migrated
            if (migrated != loaded) write("config.json")
        }
        load("private.bin", tr("喝水、吃饭、睡觉、经期和自定义提醒")) {
            json.decodeFromString(PrivateState.serializer(), String(Crypto.decrypt(it), Charsets.UTF_8))
        }?.let { loaded ->
            val p = com.mengding.app.logic.PeriodLog.upgrade(loaded)   // 心情、症状换成代号（1.4.0）
            _private.value = p
            if (p != loaded) write("private.bin")
        }
        load("notes.bin", tr("便签")) {
            json.decodeFromString(NotesState.serializer(), String(Crypto.decrypt(it), Charsets.UTF_8))
        }?.let { _notes.value = it }
        if (restored.isNotEmpty() || lost.isNotEmpty()) _damage.value = Damage(restored, lost)
    }

    @Synchronized
    fun update(f: (ConfigState) -> ConfigState) {
        val next = f(_config.value)
        if (next == _config.value) return
        _config.value = next
        write("config.json")
    }

    @Synchronized
    fun updatePrivate(f: (PrivateState) -> PrivateState) {
        val next = f(_private.value)
        if (next == _private.value) return
        _private.value = next
        write("private.bin")
    }

    /** 便签文字和个人记录一样加密保存 */
    @Synchronized
    fun updateNotes(f: (NotesState) -> NotesState) {
        val next = f(_notes.value)
        if (next == _notes.value) return
        _notes.value = next
        write("notes.bin")
    }

    /** 整体替换（导入备份时用） */
    @Synchronized
    fun replaceAll(c0: ConfigState, p: PrivateState) {
        val c = migrateConfig(c0)
        _config.value = c
        _private.value = com.mengding.app.logic.PeriodLog.upgrade(p)
        write("config.json")
        write("private.bin")
    }

    /** 老版本设置升级：4.0.13 删了首页「微体素」风格，存的是 voxel（或别的旧值）的一律换成 HD-2D；1.2.0 界面风格改成用萌点买 */
    fun migrateConfig(c: ConfigState): ConfigState = com.mengding.app.logic.StyleShop.migrate(
        if (c.settings.sceneStyle == "hd2d") c else c.copy(settings = c.settings.copy(sceneStyle = "hd2d")))

    /** 注销账号：内存里的数据全部换回默认值（文件由 AccountEraser 删） */
    @Synchronized
    fun resetMemory() {
        _config.value = fresh()
        _private.value = PrivateState()
        _notes.value = NotesState()
        _damage.value = null
        saver.clear()
    }

    private val saver = BackgroundSaver(
        SaveQueue({ name, bytes -> SafeFile(dir, name).write(bytes) }, ::encode),
        java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "store") },
    ) { failed -> _saveFailed.value = failed }

    private fun encode(name: String): ByteArray = when (name) {
        "config.json" -> json.encodeToString(ConfigState.serializer(), cfg).toByteArray()
        "private.bin" -> Crypto.encrypt(json.encodeToString(PrivateState.serializer(), priv).toByteArray())
        else -> Crypto.encrypt(json.encodeToString(NotesState.serializer(), notesNow).toByteArray())
    }

    private fun write(name: String) = saver.mark(name)

    /** 等改动都写进手机再返回（退到后台、通知和小组件打卡、闪退时）。一般几十毫秒，平时点按钮不要调 */
    fun flush() = saver.flush()

    /** 把没存上的再存一次（回到 App、点首页提示时）；返回现在是不是都存上了 */
    fun retrySave(): Boolean = saver.retry()
}

/** 用安卓系统密钥库里的 AES 密钥加密，密钥拿不出手机。 */
object Crypto {
    private const val ALIAS = "mengding_private"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return gen.generateKey()
    }

    fun encrypt(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        return c.iv + c.doFinal(plain)
    }

    fun decrypt(data: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12))
        return c.doFinal(data, 12, data.size - 12)
    }
}
