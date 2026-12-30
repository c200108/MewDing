package com.mengding.app.pet

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.mengding.app.logic.SootheSound
import java.nio.ByteOrder

/**
 * 一段录音没有停顿地循环：边解码边往外给，内存里只留几十毫秒，不把 90 秒整段展开。
 * 每遍只取正好 [SootheSound.LOOP] 个采样点（编码器在末尾补的零头不要），下一遍重新开解码器：
 * 只跳回开头的话，Opus 解码器会按「中途跳转」丢掉前 80 毫秒，接头就对不上了。只在播放线程里用
 */
class SootheLoop(private val ctx: Context, private val kind: SootheSound.Kind) : AutoCloseable {
    private var ex: MediaExtractor? = null
    private var codec: MediaCodec? = null
    private val info = MediaCodec.BufferInfo()
    private var fed = false
    private var left = 0
    private var got = 0
    private var buf = ShortArray(0); private var at = 0; private var end = 0

    fun fill(out: ShortArray) {
        var n = 0
        while (n < out.size) {
            if (at == end) more()
            val k = minOf(out.size - n, end - at)
            if (kind.gain == 1f) System.arraycopy(buf, at, out, n, k)
            else for (i in 0 until k) out[n + i] = (buf[at + i] * kind.gain).toInt().coerceIn(-32768, 32767).toShort()
            at += k; n += k
        }
    }

    private fun open() {
        close()
        val e = MediaExtractor().also { ex = it }
        ctx.resources.openRawResourceFd(kind.res).use { e.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
        val f = e.getTrackFormat(0); e.selectTrack(0)
        codec = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!).also { it.configure(f, null, null, 0); it.start() }
        fed = false; got = 0; left = SootheSound.LOOP * SootheSound.CHANNELS
    }

    /** 再解一小段到 [buf]；这一遍完了就接着开下一遍 */
    private fun more() {
        at = 0; end = 0
        if (codec == null || left == 0) open()
        val c = codec!!; val e = ex!!
        if (!fed) {
            val i = c.dequeueInputBuffer(10_000)
            if (i >= 0) {
                val size = e.readSampleData(c.getInputBuffer(i)!!, 0)
                if (size < 0) { c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true }
                else { c.queueInputBuffer(i, 0, size, e.sampleTime, 0); e.advance() }
            }
        }
        val o = c.dequeueOutputBuffer(info, 10_000)
        if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) c.outputFormat.let { f ->
            check(f.getInteger(MediaFormat.KEY_CHANNEL_COUNT) == SootheSound.CHANNELS && f.getInteger(MediaFormat.KEY_SAMPLE_RATE) == SootheSound.RATE)
        }
        if (o < 0) return
        val s = c.getOutputBuffer(o)!!.apply { position(info.offset); limit(info.offset + info.size) }.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val k = minOf(s.remaining(), left)
        if (buf.size < k) buf = ShortArray(k)
        s.get(buf, 0, k); end = k; left -= k; got += k
        c.releaseOutputBuffer(o, false)
        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) { check(got > 0) { "一点声音都没解出来" }; left = 0 }
    }

    override fun close() {
        runCatching { codec?.stop() }; runCatching { codec?.release() }; codec = null
        runCatching { ex?.release() }; ex = null
    }
}
