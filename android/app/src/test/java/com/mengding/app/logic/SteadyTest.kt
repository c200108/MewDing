package com.mengding.app.logic

import com.mengding.app.data.Block
import com.mengding.app.data.ConfigState
import com.mengding.app.data.CustomReminder
import com.mengding.app.data.Economy as Eco
import com.mengding.app.data.Note
import com.mengding.app.data.NoteReminder
import com.mengding.app.data.NotesState
import com.mengding.app.data.Pet
import com.mengding.app.data.PrivateState
import com.mengding.app.data.Repeat
import com.mengding.app.data.Snooze
import com.mengding.app.data.WaterLog
import com.mengding.app.notify.Reminders
import com.mengding.app.notify.Reminders.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.time.LocalDate

/** 5.0.1 修稳：调休、稍后提醒、撤销、改记录、回收站、备份提示、闪退记录 */
class SteadyTest {
    private fun d(s: String) = LocalDate.parse(s)
    private val day = 86_400_000L

    // ---------- 调休 ----------

    @Test fun workdaysFollowThe2027Notice() {
        listOf("2027-01-31", "2027-02-14", "2027-05-08", "2027-09-26", "2027-10-09").forEach {
            assertTrue("$it 是周末", d(it).dayOfWeek.value >= 6); assertTrue(it, Workdays.isWorkday(d(it)))
        }
        listOf("2027-01-01", "2027-02-05", "2027-02-12", "2027-04-05", "2027-05-05", "2027-06-09", "2027-09-15", "2027-10-07").forEach {
            assertTrue("$it 是周一到周五", d(it).dayOfWeek.value <= 5); assertFalse(it, Workdays.isWorkday(d(it)))
        }
        assertTrue(Workdays.isWorkday(d("2027-01-04"))); assertFalse(Workdays.isWorkday(d("2027-01-09")))
    }

    @Test fun yearsWithoutATableUseMondayToFriday() {
        assertFalse(2029 in Workdays.years)
        assertTrue(Workdays.isWorkday(d("2029-10-01"))); assertFalse(Workdays.isWorkday(d("2029-10-06")))
    }

    @Test fun notesAndCustomRemindersUseTheSameWorkdays() {
        val makeUp = d("2027-01-31"); val holiday = d("2027-02-08")
        assertTrue(Reminders.noteOn(NoteReminder(repeat = Repeat.WORKDAYS), makeUp))
        assertFalse(Reminders.noteOn(NoteReminder(repeat = Repeat.WEEKENDS), makeUp))
        assertTrue(Reminders.noteOn(NoteReminder(repeat = Repeat.WEEKENDS), holiday))
        val r = CustomReminder("a", "吃药", repeat = "workdays")
        assertTrue(Customs.activeOn(r, makeUp)); assertFalse(Customs.activeOn(r, holiday))
        // 自选周几不受调休影响
        assertTrue(Customs.activeOn(r.copy(repeat = "weekdays", weekdays = listOf(1)), holiday))
    }

    // ---------- 稍后提醒 ----------

    @Test fun checkingInDropsOnlyItsOwnSnooze() {
        val all = listOf(Snooze(Kind.WATER.name, 1), Snooze(Kind.MEAL.name, 1, "午餐"), Snooze(Kind.MEAL.name, 1, "晚餐"), Snooze(Kind.CUSTOM.name, 1, "a|08:00"))
        assertEquals(all.drop(1), Reminders.withoutSnooze(all, setOf(Kind.WATER)))
        assertEquals(listOf("", "晚餐", "a|08:00"), Reminders.withoutSnooze(all, setOf(Kind.MEAL)) { it == "午餐" }.map { it.extra })
    }

    // ---------- 撤销 ----------

    @Test fun undoTakesBackExactlyThisCheckIn() {
        val before = Economy.freshDaily(ConfigState(economy = Eco(points = 100, waterStreak = 3, lastWaterGoalDay = Time.today().minusDays(1).toString())))
        val after = Economy.waterGoal(Economy.reminderDone(before).first).first
        assertEquals(112, after.economy.points)
        assertEquals(before, Economy.revert(after, before, after))
        // 打卡之后又领了 20，撤销只退 12
        val later = after.copy(economy = after.economy.copy(points = after.economy.points + 20))
        assertEquals(120, Economy.revert(later, before, after).economy.points)
    }

    @Test fun undoNeverGoesNegativeAndNeverGivesASecondFreePet() {
        val before = Economy.freshDaily(ConfigState(economy = Eco(waterStreak = 6, lastWaterGoalDay = Time.today().minusDays(1).toString())))
        val after = Economy.waterGoal(before).first
        assertEquals(1, after.economy.freeAdopts)
        assertEquals(before, Economy.revert(after, before, after))
        val used = after.copy(economy = after.economy.copy(points = 0, freeAdopts = 0))
        val back = Economy.revert(used, before, after)
        assertEquals(0, back.economy.points); assertEquals(0, back.economy.freeAdopts)
        assertTrue("已经用掉的不能再送", back.economy.waterAdoptClaimed)
        assertEquals(0, Economy.waterGoal(back).first.economy.freeAdopts)
    }

    @Test fun undoWorksWhenItWasTheFirstActionOfTheDay() {
        val before = ConfigState()                      // daily 还是空日期
        val after = Economy.reminderDone(before).first
        val back = Economy.revert(after, before, after)
        assertEquals(0, back.daily.reminderPts); assertEquals(0, back.economy.points)
    }

    // 撤销连徽章一起退：下面按 App 里的顺序走一遍（打卡 → 徽章结算 → 撤销 → 再结算）
    private val cup = WaterLog(Time.now(), 2000)
    private val dry = PrivateState()
    private val full = PrivateState(water = listOf(cup))
    private fun start(points: Int) = Badges.seed(Economy.freshDaily(ConfigState(economy = Eco(points = points))))
    private fun undo(st: ConfigState, before: ConfigState, after: ConfigState, with: PrivateState = full, without: PrivateState = dry) =
        Badges.revert(Economy.revert(st, before, after), before, with, without)

    @Test fun undoBeforeTheBadgeIsSettledGivesNoBadge() {
        val before = start(20); val after = Economy.waterGoal(before).first
        val back = undo(after, before, after)
        assertEquals(before, back)
        assertTrue(Badges.settle(back, dry, 0).second.isEmpty())
    }

    @Test fun undoTakesTheBadgeBackAndItCanBeEarnedOnceAgain() {
        val before = start(20); var st = before
        repeat(5) {
            val b = st; val after = Economy.waterGoal(b).first
            val (settled, got) = Badges.settle(after, full, 0)        // 弹窗已经看过
            assertEquals(listOf("water"), got.map { it.def.key }); assertEquals(40, settled.economy.points)
            st = undo(settled, b, after)
            assertEquals(before, st)
        }
        val again = Badges.settle(Economy.waterGoal(st).first, full, 0).first
        assertEquals(40, again.economy.points); assertEquals(1, again.economy.badges["water"])
        assertTrue(Badges.settle(again, full, 0).second.isEmpty())
    }

    @Test fun undoLeavesOtherBadgesAlone() {
        val before = start(20); val after = Economy.waterGoal(before).first
        // 打卡之后、撤销之前，又因为写便签、摸摸得了徽章
        val touched = after.copy(economy = after.economy.copy(petCount = 10))
        val settled = Badges.settle(touched, full, notes = 1).first
        assertEquals(setOf("water", "notes", "love"), settled.economy.badges.keys)
        val back = undo(settled, before, after)
        assertEquals(mapOf("notes" to 1, "love" to 1), back.economy.badges); assertEquals(30, back.economy.points)
        // 打卡前就有的水杯徽章不收（比如以前达标过、记录后来删掉了）
        val had = before.copy(economy = before.economy.copy(badges = mapOf("water" to 1)))
        val hadAfter = Economy.waterGoal(had).first
        assertEquals(had, undo(Badges.settle(hadAfter, full, 0).first, had, hadAfter))
        // 达标后多喝一杯再撤销：达标还在，徽章也还在
        val more = PrivateState(water = listOf(cup, WaterLog(Time.now(), 250)))
        val s1 = Badges.settle(after, full, 0).first
        assertEquals(s1, undo(s1, s1, s1, more, full))
    }

    @Test fun spendingThenUndoingNeverMakesPoints() {
        for (spend in 0..20) {
            var st = start(0); var spent = 0
            repeat(4) {
                val b = st; val after = Economy.waterGoal(b).first
                val settled = Badges.settle(after, full, 0).first
                val pay = minOf(spend, settled.economy.points); spent += pay
                val paid = settled.copy(economy = settled.economy.copy(points = settled.economy.points - pay))
                st = undo(paid, b, after)
                st = Records.settleWater(Records.settleWater(st, 0), 0)
                assertTrue("花 $spend 第 $it 轮", st.economy.points >= 0 && st.economy.points + spent <= 20)
            }
            val end = Badges.settle(Records.settleWater(st, 2000), full, 0).first
            assertEquals("花 $spend", 20, end.economy.points + spent)
        }
    }

    @Test fun nightIsTheSameEverywhere() {
        assertEquals((0..5).toList() + (19..23), (0..23).filter { Time.isNight(it) })
        (0..23).forEach { h ->
            val e = com.mengding.app.unity.DevScene.apply(com.mengding.app.unity.DevScene.Env(12, 0, false, "晴", false, false), h to 0, null)
            assertEquals(Time.isNight(h), e.night)
        }
    }

    // ---------- 改记录 ----------

    @Test fun removingWaterRemovesOneCup() {
        val w = WaterLog(Time.now(), 200)
        val p = PrivateState(water = listOf(w, w))
        assertEquals(1, Records.removeWater(p, w).water.size)
        assertEquals(p, Records.removeWater(p, WaterLog(1, 1)))
    }

    @Test fun mealAndSleepEdits() {
        val today = Time.today(); val night = d("2027-03-01")
        val p = Records.setMeal(PrivateState(), today, "午餐", 5L)
        assertEquals(9L, Records.setMeal(p, today, "午餐", 9L).meals.single().t)
        assertTrue(Records.setMeal(p, today, "午餐", null).meals.isEmpty())
        assertEquals(d("2027-03-01"), Time.dateOf(Records.bedAt(night, "23:10")))
        assertEquals(d("2027-03-02"), Time.dateOf(Records.bedAt(night, "00:40")))
        assertEquals(d("2027-03-02"), Time.dateOf(Records.wakeAt(night, "07:30")))
        val s = Records.setSleep(PrivateState(), night) { it.copy(bedAt = 1) }
        assertEquals("2027-03-01", s.sleeps.single().day)
        assertTrue(Records.setSleep(s, night) { it.copy(bedAt = null) }.sleeps.isEmpty())
    }

    @Test fun waterRewardFollowsTheEditedTotal() {
        val st = Economy.freshDaily(ConfigState(economy = Eco(points = 50, waterStreak = 2, lastWaterGoalDay = Time.today().minusDays(1).toString())))
        val met = Records.settleWater(st, 2000)
        assertEquals(60, met.economy.points); assertEquals(3, met.economy.waterStreak)
        assertEquals(met, Records.settleWater(met, 2300))
        assertEquals(st, Records.settleWater(met, 1800))
    }

    // ---------- 回收站 ----------

    @Test fun trashKeepsTheNoteForThirtyDays() {
        val n = Note("1", "标题", listOf(Block("b", file = "x.jpg")))
        val s = NoteTrash.put(NotesState(listOf(n.copy(title = "旧标题"), Note("2"))), n, 1000)
        assertEquals(listOf("2"), s.notes.map { it.id }); assertEquals("标题", s.trash.single().note.title)
        assertTrue(NoteTrash.expired(s, 1000 + 30 * day - 1).isEmpty())
        assertEquals(1, NoteTrash.expired(s, 1000 + 30 * day).size)
        assertEquals(30, NoteTrash.daysLeft(s.trash[0], 1000)); assertEquals(1, NoteTrash.daysLeft(s.trash[0], 1000 + 30 * day - 1))
        val back = NoteTrash.restored(s, "1")
        assertTrue(back.trash.isEmpty()); assertEquals(setOf("1", "2"), back.notes.map { it.id }.toSet())
    }

    // ---------- 备份 ----------

    @Test fun importTakesTheNoteOutOfTheTrash() {
        val s = NoteTrash.put(NotesState(listOf(Note("1"), Note("2", "手机里的"))), Note("1"), 0)
        val m = Backup.merge(s, listOf(Note("1", "备份里的"), Note("2", "备份里的")))
        assertTrue(m.trash.isEmpty())
        assertEquals("备份里的", m.notes.first { it.id == "1" }.title); assertEquals("手机里的", m.notes.first { it.id == "2" }.title)
    }

    @Test fun backupReminderIsNotNagging() {
        val now = 100 * day
        val st = ConfigState(pets = listOf(Pet("p", "cat", "咪", adoptedAt = 80 * day))).let { it.copy(profile = it.profile.copy(onboarded = true)) }
        assertTrue(Backup.shouldAsk(st, now))
        assertFalse("刚用没多久", Backup.shouldAsk(st, 90 * day))
        assertFalse("最近备份过", Backup.shouldAsk(st.copy(lastBackupAt = 75 * day), now))
        assertFalse("刚点掉", Backup.shouldAsk(st.copy(backupAskAt = 95 * day), now))
        assertFalse(Backup.shouldAsk(ConfigState(), now))
    }

    @Test fun wrongFileIsRejected() {
        val r = Backup.open(ByteArray(100), "1234")
        assertNull(r.payload); assertTrue(r.error!!.isNotBlank())
    }

    // ---------- 闪退记录 ----------

    @Test fun crashLogKeepsPlacesNotWords() {
        val dir = Files.createTempDirectory("md_crash").toFile()
        val e = IllegalStateException("便签里的私事", RuntimeException("另一句私事"))
        repeat(CrashLog.KEEP + 3) { CrashLog.save(dir, 1000L + it, "main", e) }
        assertEquals(CrashLog.KEEP, CrashLog.files(dir).size)
        val t = CrashLog.files(dir).last().readText()
        assertTrue("IllegalStateException" in t && "RuntimeException" in t && "SteadyTest" in t)
        assertFalse("私事" in t)
        dir.deleteRecursively()
    }
}
