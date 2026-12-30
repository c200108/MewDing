package com.mengding.app.pet

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mengding.app.R
import com.mengding.app.logic.SootheSound
import com.mengding.app.logic.Time
import com.mengding.app.logic.tr
import com.mengding.app.notify.Notifier
import kotlinx.coroutines.flow.MutableStateFlow

/** 睡前声音：关屏也接着放，到时间慢慢变轻后自己停。声音在安装包里，不联网、不录音 */
class SootheService : Service() {
    class Playing(val kind: SootheSound.Kind, val minutes: Int, val endAt: Long)

    companion object {
        private const val NID = 43
        private const val STOP = "com.mengding.app.SOOTHE_STOP"

        /** 正在放什么；endAt 用开机时长算，改手机时间不影响 */
        val playing = MutableStateFlow<Playing?>(null)

        fun play(ctx: Context, kind: SootheSound.Kind, minutes: Int) =
            ContextCompat.startForegroundService(ctx, Intent(ctx, SootheService::class.java).putExtra("kind", kind.name).putExtra("min", minutes))

        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, SootheService::class.java)) }
        fun nameOf(k: SootheSound.Kind) = when (k) {
            SootheSound.Kind.RAIN -> tr("雨声"); SootheSound.Kind.WAVES -> tr("海浪"); SootheSound.Kind.FIRE -> tr("篝火"); SootheSound.Kind.WIND -> tr("风声")
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private var worker: Worker? = null
    private var focus: AudioFocusRequest? = null
    private var lock: PowerManager.WakeLock? = null

    /** 拔了耳机就停，别突然外放 */
    private val unplug = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = stopSelf() }

    override fun onBind(intent: Intent?): IBinder? = null
    override fun attachBaseContext(base: Context) = super.attachBaseContext(com.mengding.app.AppLang.wrap(base))

    override fun onCreate() {
        super.onCreate()
        ContextCompat.registerReceiver(this, unplug, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val kind = runCatching { SootheSound.Kind.valueOf(intent?.getStringExtra("kind") ?: "") }.getOrNull()
        if (intent?.action == STOP || kind == null) { stopSelf(); return START_NOT_STICKY }
        val min = intent!!.getIntExtra("min", 20)
        val now = SystemClock.elapsedRealtime()
        startForeground(NID, notice(kind, min), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        if (!askFocus()) { stopSelf(); return START_NOT_STICKY }
        lock?.let { if (it.isHeld) it.release() }
        lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mengding:soothe").apply { setReferenceCounted(false); acquire(min * 60_000L + 5_000L) }
        val p = Playing(kind, min, now + min * 60_000L)
        playing.value = p
        worker?.quit = true
        worker = Worker(p).also { it.start() }
        return START_NOT_STICKY
    }

    private val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()

    /** 来电、别的 App 开始放音乐时停下，不抢 */
    private fun askFocus(): Boolean {
        if (focus != null) return true
        val r = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener({ if (it == AudioManager.AUDIOFOCUS_LOSS || it == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) stopSelf() }, main).build()
        val ok = getSystemService(AudioManager::class.java).requestAudioFocus(r) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (ok) focus = r
        return ok
    }

    private inner class Worker(val p: Playing) : Thread("soothe") {
        @Volatile var quit = false
        override fun run() {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO)
            val rate = SootheSound.RATE
            val chunk = ShortArray(rate / 5 * SootheSound.CHANNELS)
            val sound = SootheLoop(this@SootheService, p.kind)
            val track = runCatching {
                AudioTrack.Builder().setAudioAttributes(attrs)
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(maxOf(rate * 4, AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT))).build()
            }.getOrNull()
            if (track != null) runCatching {
                val begin = SystemClock.elapsedRealtime()
                track.setVolume(0f)
                track.play()
                while (!quit) {
                    val now = SystemClock.elapsedRealtime()
                    if (now >= p.endAt) break
                    // 开头 2 秒轻轻进来，最后 1 分钟慢慢出去
                    track.setVolume(SootheSound.volume(p.endAt - now) * ((now - begin) / 2000f).coerceIn(0f, 1f))
                    sound.fill(chunk)
                    if (track.write(chunk, 0, chunk.size) < 0) break
                }
                track.pause(); track.flush()
            }
            track?.release(); sound.close()
            if (!quit) main.post { if (worker === this) stopSelf() }
        }
    }

    private fun notice(k: SootheSound.Kind, min: Int) = NotificationCompat.Builder(this, Notifier.CH_SOOTHE)
        .setSmallIcon(R.drawable.ic_stat_pet).setColor(0xFF2FB38C.toInt()).setOngoing(true).setOnlyAlertOnce(true)
        .setContentTitle(tr("睡前陪伴 · {0}", nameOf(k))).setContentText(tr("到时间会慢慢变轻，然后自己停"))
        .setWhen(Time.now() + min * 60_000L).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
        .setContentIntent(Notifier.openApp(this, "soothe"))
        .addAction(0, tr("停止"), android.app.PendingIntent.getService(this, 43, Intent(this, SootheService::class.java).setAction(STOP),
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE))
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE).build()

    override fun onDestroy() {
        worker?.quit = true; worker = null
        playing.value = null
        focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        lock?.let { if (it.isHeld) it.release() }
        runCatching { unregisterReceiver(unplug) }
        super.onDestroy()
    }
}
