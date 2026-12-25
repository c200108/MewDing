package com.mengding.app.logic

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import com.mengding.app.BuildConfig
import java.io.File

/**
 * 本机崩溃记录：闪退时把出错位置写到 App 私有目录，只留最近 [KEEP] 份，不联网、不自动发送。
 * 用户在「联系作者」里点导出，看过内容后自己选发给谁。
 */
object CrashLog {
    const val KEEP = 5
    private const val MAX_CHARS = 20_000

    private fun dir(ctx: Context) = File(ctx.filesDir, "crash")

    fun install(ctx: Context) {
        val d = dir(ctx.applicationContext)
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { save(d, System.currentTimeMillis(), t.name, e) }
            before?.uncaughtException(t, e)
        }
    }

    /** 只记异常类型和代码位置，不记异常里的文字（文字里可能带便签或文件名） */
    fun trace(e: Throwable): String = buildString {
        var x: Throwable? = e
        var depth = 0
        while (x != null && depth < 6) {
            append(if (depth == 0) "" else tr("原因：")).append(x.javaClass.name).append('\n')
            x.stackTrace.take(60).forEach { append("  at ").append(it).append('\n') }
            x = x.cause.takeIf { it !== x }
            depth++
        }
    }.take(MAX_CHARS)

    fun save(dir: File, now: Long, thread: String, e: Throwable) {
        dir.mkdirs()
        File(dir, "$now.txt").writeText(tr("{0} 线程 {1}\n{2}", Time.dateTimeOf(now), thread, trace(e)))
        files(dir).dropLast(KEEP).forEach { it.delete() }
    }

    /** 从旧到新 */
    fun files(dir: File): List<File> =
        dir.listFiles { f -> f.name.endsWith(".txt") }.orEmpty().sortedBy { it.name }

    /** 导出的全文；一条都没有返回 null */
    fun report(ctx: Context): String? {
        val logs = files(dir(ctx)).asReversed().mapNotNull { runCatching { it.readText() }.getOrNull() }
        val exits = exits(ctx)
        if (logs.isEmpty() && exits.isEmpty()) return null
        return buildString {
            append(tr("萌叮 {0}（{1}）\n", BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE))
            append(tr("手机：{0} {1}，安卓 {2}\n", Build.MANUFACTURER, Build.MODEL, Build.VERSION.RELEASE))
            if (exits.isNotEmpty()) append(tr("\n系统记下的异常退出：\n")).append(exits.joinToString("\n")).append('\n')
            logs.forEach { append("\n----\n").append(it) }
        }
    }

    /** 场景引擎崩溃、卡死不会走上面的处理，要问系统（安卓 11 起） */
    private fun exits(ctx: Context): List<String> {
        if (Build.VERSION.SDK_INT < 30) return emptyList()
        return runCatching {
            ctx.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(ctx.packageName, 0, 20).mapNotNull { x ->
                val why = when (x.reason) {
                    ApplicationExitInfo.REASON_CRASH -> tr("闪退")
                    ApplicationExitInfo.REASON_CRASH_NATIVE -> tr("底层闪退")
                    ApplicationExitInfo.REASON_ANR -> tr("卡死无响应")
                    ApplicationExitInfo.REASON_LOW_MEMORY -> tr("内存不足被系统关掉")
                    else -> return@mapNotNull null
                }
                tr("{0} {1}，占用内存 {2}MB", Time.dateTimeOf(x.timestamp), why, x.pss / 1024)
            }
        }.getOrDefault(emptyList())
    }
}
