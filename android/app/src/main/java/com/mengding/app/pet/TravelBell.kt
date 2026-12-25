package com.mengding.app.pet

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.mengding.app.data.Store
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/**
 * 换场景时宠物头顶那只小铃铛的声音：现算出来的三个音，比打卡的「叮」（[Ding]）轻得多。
 * 跟着首页的小喇叭走：关了背景音乐就不响；提示音选了静音、手机在静音或震动模式时也不响。
 */
object TravelBell {
    private const val RATE = 44_100
    /** 频率、音量、多久消失（秒） */
    private val TONES = arrayOf(floatArrayOf(2093f, .055f, .9f), floatArrayOf(3136f, .03f, .6f), floatArrayOf(5274f, .012f, .35f))
    private const val LOUD = 3.2f
    private const val ATTACK = .004f

    /** 一声铃铛的采样（单声道 16 位） */
    internal fun samples(): ShortArray {
        val out = FloatArray((RATE * TONES.maxOf { it[2] }).toInt())
        for ((hz, vol, last) in TONES.map { Triple(it[0], it[1], it[2]) }) {
            val n = (RATE * last).toInt()
            for (i in 0 until n) {
                val t = i / RATE.toFloat()
                val a = if (t < ATTACK) vol * t / ATTACK else vol * (1e-4f / vol).pow((t - ATTACK) / (last - ATTACK))
                out[i] += a * sin(2 * PI * hz * t).toFloat()
            }
        }
        return ShortArray(out.size) { (out[it] * LOUD * Short.MAX_VALUE).toInt().coerceIn(-32768, 32767).toShort() }
    }

    @Volatile private var track: AudioTrack? = null

    /** 先算好放着（在后台线程调），第一次走光圈时不耽误 */
    @Synchronized fun prepare() {
        if (track != null) return
        runCatching {
            val pcm = samples()
            val t = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.size * 2).build()
            if (t.write(pcm, 0, pcm.size) == pcm.size) track = t else t.release()
        }
    }

    /** 响一声；k = 比第一声轻多少（等得久时后面几声只有一半响） */
    fun ring(ctx: Context, k: Float = 1f) {
        if (!Store.cfg.settings.homeMusic || Ding.muted(ctx)) return
        runCatching { track?.run { setVolume(k * .7f); stop(); reloadStaticData(); play() } }
    }
}
