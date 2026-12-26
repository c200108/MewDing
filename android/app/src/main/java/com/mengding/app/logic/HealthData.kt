package com.mengding.app.logic

import android.content.Context
import android.content.pm.PackageManager
import android.health.connect.AggregateRecordsRequest
import android.health.connect.AggregateRecordsResponse
import android.health.connect.HealthConnectException
import android.health.connect.HealthConnectManager
import android.health.connect.ReadRecordsRequestUsingFilters
import android.health.connect.ReadRecordsResponse
import android.health.connect.TimeInstantRangeFilter
import android.health.connect.datatypes.SleepSessionRecord
import android.health.connect.datatypes.StepsRecord
import android.os.Build
import android.os.OutcomeReceiver
import androidx.annotation.RequiresApi
import com.mengding.app.data.PrivateState
import com.mengding.app.data.SleepLog
import kotlinx.coroutines.suspendCancellableCoroutine
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.Executor
import kotlin.coroutines.resume

/**
 * 系统「健康数据共享」（Health Connect）：只读睡眠和步数，不写、不上传。
 * 直接用安卓 14 起系统自带的接口，不加任何库；更早的系统不支持，页面上说明原因。
 */
object HealthData {
    const val SLEEP = "android.permission.health.READ_SLEEP"
    const val STEPS = "android.permission.health.READ_STEPS"

    val supported get() = Build.VERSION.SDK_INT >= 34

    fun granted(ctx: Context, p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    /** 一段睡眠，毫秒 */
    data class Span(val from: Long, val to: Long)

    /**
     * 每晚挑一段：晚上 6 点到次日中午前睡下、睡满 3 小时的算夜里睡觉（午睡不算），同一晚有好几段时用最长的。
     * 键是「哪一晚」，和手动记录一样是睡下那天的日期。
     */
    fun nights(list: List<Span>): Map<LocalDate, Span> = list.filter { it.to - it.from in 3 * 3_600_000L..16 * 3_600_000L }.mapNotNull { s ->
        val t = Time.dateTimeOf(s.from)
        when (t.hour) { in 18..23 -> t.toLocalDate() to s; in 0..11 -> t.toLocalDate().minusDays(1) to s; else -> null }
    }.groupBy({ it.first }, { it.second }).mapValues { (_, v) -> v.maxBy { it.to - it.from } }

    /** 能拿来填的：手动记过的晚上（哪怕只记了一半）一律不动 */
    fun fillable(p: PrivateState, nights: Map<LocalDate, Span>): List<Pair<LocalDate, Span>> {
        val have = p.sleeps.map { it.day }.toSet()
        return nights.filterKeys { it.toString() !in have }.toList().sortedByDescending { it.first }
    }

    /** 用户点了确认才写；写之前再看一眼有没有手动记录 */
    fun accept(p: PrivateState, night: LocalDate, s: Span): PrivateState =
        if (p.sleeps.any { it.day == night.toString() }) p
        else p.copy(sleeps = (p.sleeps + SleepLog(night.toString(), s.from, s.to)).sortedBy { it.day }.takeLast(1000))

    private val direct = Executor { it.run() }

    /** 最近 7 晚；没授权或读不到返回 null */
    suspend fun sleeps(ctx: Context): Map<LocalDate, Span>? {
        if (Build.VERSION.SDK_INT < 34 || !granted(ctx, SLEEP)) return null
        return runCatching { readSleeps(ctx) }.getOrNull()?.let { nights(it) }
    }

    /** 今天走了多少步；没授权或读不到返回 null */
    suspend fun stepsToday(ctx: Context): Long? {
        if (Build.VERSION.SDK_INT < 34 || !granted(ctx, STEPS)) return null
        return runCatching { readSteps(ctx) }.getOrNull()
    }

    @RequiresApi(34)
    private suspend fun readSleeps(ctx: Context): List<Span>? = suspendCancellableCoroutine { c ->
        val hc = ctx.getSystemService(HealthConnectManager::class.java)
        if (hc == null) { c.resume(null); return@suspendCancellableCoroutine }
        val range = TimeInstantRangeFilter.Builder().setStartTime(Instant.now().minusSeconds(8 * 86_400L)).setEndTime(Instant.now()).build()
        hc.readRecords(ReadRecordsRequestUsingFilters.Builder(SleepSessionRecord::class.java).setTimeRangeFilter(range).build(), direct,
            object : OutcomeReceiver<ReadRecordsResponse<SleepSessionRecord>, HealthConnectException> {
                override fun onResult(r: ReadRecordsResponse<SleepSessionRecord>) { if (c.isActive) c.resume(r.records.map { Span(it.startTime.toEpochMilli(), it.endTime.toEpochMilli()) }) }
                override fun onError(e: HealthConnectException) { if (c.isActive) c.resume(null) }
            })
    }

    @RequiresApi(34)
    private suspend fun readSteps(ctx: Context): Long? = suspendCancellableCoroutine { c ->
        val hc = ctx.getSystemService(HealthConnectManager::class.java)
        if (hc == null) { c.resume(null); return@suspendCancellableCoroutine }
        val range = TimeInstantRangeFilter.Builder().setStartTime(Time.today().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()).setEndTime(Instant.now()).build()
        hc.aggregate(AggregateRecordsRequest.Builder<Long>(range).addAggregationType(StepsRecord.STEPS_COUNT_TOTAL).build(), direct,
            object : OutcomeReceiver<AggregateRecordsResponse<Long>, HealthConnectException> {
                override fun onResult(r: AggregateRecordsResponse<Long>) { if (c.isActive) c.resume(r.get(StepsRecord.STEPS_COUNT_TOTAL) ?: 0L) }
                override fun onError(e: HealthConnectException) { if (c.isActive) c.resume(null) }
            })
    }
}
