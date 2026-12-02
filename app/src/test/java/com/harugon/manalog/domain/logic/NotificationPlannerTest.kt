package com.harugon.manalog.domain.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class NotificationPlannerTest {

    private val today = LocalDate.of(2026, 11, 10)
    private val hour = 60 * 60_000L

    private fun input(
        minute: Int,
        todaySeconds: Long = 0,
        goal: Int = 600,
        measurable: Boolean = true,
        streak: Int = 0,
        missed: Int = 0,
        log: List<NotificationLogEntry> = emptyList(),
        permission: Boolean = true,
        foreground: Boolean = false,
        snooze: String? = null,
        config: NotificationConfig = NotificationConfig(),
        milestone: Int? = null,
        usual: Int? = null,
        idle: Int = 0,
        date: LocalDate = today,
    ) = PlannerInput(
        today = date,
        nowMillis = minute * 60_000L,
        minuteOfDay = minute,
        config = config,
        notificationPermission = permission,
        appInForeground = foreground,
        todaySeconds = todaySeconds,
        goalSeconds = goal,
        todayMeasurable = measurable,
        streakBeforeToday = streak,
        consecutiveMissedDays = missed,
        milestone = milestone,
        todayLog = log,
        snoozeRequestId = snooze,
        usualStartMinute = usual,
        idleDays = idle,
    )

    private fun types(i: PlannerInput) = NotificationPlanner.plan(i).map { it.type }

    @Test
    fun morningPromptWhenNothingStudied() {
        assertEquals(listOf(NotificationType.MORNING), types(input(minute = 9 * 60)))
    }

    @Test
    fun morningSkippedWhenStreakToKeepEveningSlots() {
        assertTrue(types(input(minute = 9 * 60, streak = 3)).isEmpty())
    }

    @Test
    fun eveningNotStartedAndGoalRemaining() {
        assertEquals(listOf(NotificationType.NOT_STARTED), types(input(minute = 19 * 60)))
        val p = NotificationPlanner.plan(input(minute = 19 * 60, todaySeconds = 420))
        assertEquals(NotificationType.GOAL_REMAINING, p.single().type)
        assertTrue(p.single().text.contains("あと3分"))
    }

    @Test
    fun t07_unmeasurableDoesNotClaimNoStudy() {
        assertTrue(types(input(minute = 9 * 60, measurable = false)).isEmpty())
        assertTrue(types(input(minute = 19 * 60, measurable = false)).isEmpty())
    }

    @Test
    fun streakKeepHasPriority() {
        val cfg = NotificationConfig(streakKeep = ReminderRule(true, MinuteWindow(18 * 60, 22 * 60)))
        assertEquals(listOf(NotificationType.STREAK_KEEP), types(input(minute = 19 * 60, streak = 5, config = cfg)))
    }

    @Test
    fun resumeAfterThreeMissedDays() {
        assertEquals(listOf(NotificationType.RESUME), types(input(minute = 9 * 60, missed = 3)))
    }

    @Test
    fun t09_noRemindersAfterAchievementAndAchievementOnce() {
        val first = NotificationPlanner.plan(input(minute = 19 * 60, todaySeconds = 600))
        assertEquals(listOf(NotificationType.ACHIEVEMENT), first.map { it.type })
        assertTrue(first.single().deliver)
        val again = types(
            input(minute = 19 * 60 + 15, todaySeconds = 900, log = listOf(NotificationLogEntry(NotificationType.ACHIEVEMENT, 0, LogStatus.SENT)))
        )
        assertTrue(again.isEmpty())
    }

    @Test
    fun t10_quietHoursAndPermission() {
        assertTrue(types(input(minute = 23 * 60)).isEmpty())
        val quietAchieve = NotificationPlanner.plan(input(minute = 23 * 60, todaySeconds = 700))
        assertEquals(LogStatus.SUPPRESSED_QUIET, quietAchieve.single().status)
        assertFalse(quietAchieve.single().deliver)
        assertTrue(types(input(minute = 19 * 60, permission = false)).isEmpty())
        assertTrue(types(input(minute = 19 * 60, config = NotificationConfig(enabled = false))).isEmpty())
    }

    @Test
    fun windowPassedNoNotification() {
        assertTrue(types(input(minute = 13 * 60)).isEmpty())
        assertTrue(types(input(minute = 20 * 60 + 1)).isEmpty())
    }

    @Test
    fun dailyCapAndInterval() {
        val sentMorning = NotificationLogEntry(NotificationType.MORNING, 9 * hour, LogStatus.SENT)
        // 3時間未満
        assertTrue(types(input(minute = 11 * 60, log = listOf(sentMorning))).isEmpty())
        // 夕方は送れる
        assertEquals(listOf(NotificationType.NOT_STARTED), types(input(minute = 18 * 60 + 30, log = listOf(sentMorning))))
        // 上限（ここでは2回に設定）
        val two = listOf(sentMorning, NotificationLogEntry(NotificationType.NOT_STARTED, 18 * hour, LogStatus.SENT))
        val cfg = NotificationConfig(streakKeep = ReminderRule(true, MinuteWindow(21 * 60, 22 * 60)), maxRemindersPerDay = 2)
        assertTrue(types(input(minute = 21 * 60 + 30, streak = 2, log = two, config = cfg)).isEmpty())
        // 初期値は3回：同じ状況でも夜の継続維持は届く
        assertEquals(listOf(NotificationType.STREAK_KEEP), types(input(minute = 21 * 60 + 30, streak = 2, log = two)))
    }

    // ---- 学習リズム（いつもの時間）----

    private val usual = 20 * 60 + 10

    @Test
    fun usualTimeNotifiesJustBeforeHabit() {
        // 20:05〜20:55 の間に「いつもの時間」
        assertEquals(listOf(NotificationType.USUAL_TIME), types(input(minute = 20 * 60 + 5, usual = usual)))
        val p = NotificationPlanner.plan(input(minute = 20 * 60 + 30, usual = usual)).single()
        assertEquals(NotificationType.USUAL_TIME, p.type)
        assertTrue(p.text.contains("20:10"))
        assertTrue(types(input(minute = 20 * 60 + 4, usual = usual)).isEmpty())
        assertTrue(types(input(minute = 20 * 60 + 55, usual = usual)).isEmpty())
        // もう勉強した日は出さない（目標未達の通知に任せる）
        assertFalse(NotificationType.USUAL_TIME in types(input(minute = 20 * 60 + 10, usual = usual, todaySeconds = 120)))
        // 1日1回まで
        val sent = NotificationLogEntry(NotificationType.USUAL_TIME, 0, LogStatus.SENT)
        assertTrue(types(input(minute = 20 * 60 + 40, usual = usual, log = listOf(sent))).isEmpty())
    }

    @Test
    fun noNagBeforeUsualTime() {
        // 夜型（いつもは20:10）の人には、夕方18時台に「まだ学習していない」と言わない
        assertTrue(types(input(minute = 18 * 60 + 30, usual = usual)).isEmpty())
        // 朝の決まった時間の促進も「いつもの時間」に置き換える
        assertTrue(types(input(minute = 9 * 60, usual = usual)).isEmpty())
        // 朝型（いつもは9:00）の人には、いつもの時刻を過ぎた夕方の「未学習」は届く
        assertEquals(listOf(NotificationType.NOT_STARTED), types(input(minute = 19 * 60, usual = 9 * 60)))
        // 学習を始めた後の「目標まであと少し」は、いつもの時刻より前でも届く
        assertEquals(listOf(NotificationType.GOAL_REMAINING), types(input(minute = 19 * 60, usual = usual, todaySeconds = 300)))
    }

    @Test
    fun usualTimeWorksForTimerOnlyLearners() {
        // 学習アプリを登録せずタイマーだけで使う人（計測不能）にも、断定しない「いつもの時間」は届く
        assertEquals(listOf(NotificationType.USUAL_TIME), types(input(minute = 20 * 60 + 10, usual = usual, measurable = false)))
    }

    @Test
    fun usualTimeFallsBackToFixedWindows() {
        // 設定でオフ：従来の決まった時間帯
        val off = NotificationConfig(smartTiming = false)
        assertEquals(listOf(NotificationType.MORNING), types(input(minute = 9 * 60, usual = usual, config = off)))
        assertEquals(listOf(NotificationType.NOT_STARTED), types(input(minute = 18 * 60 + 30, usual = usual, config = off)))
        // いつもの時刻が静音時間（〜8:00）に入る朝型の人：朝の促進で知らせる
        assertEquals(listOf(NotificationType.MORNING), types(input(minute = 9 * 60, usual = 7 * 60)))
        assertEquals(null, NotificationPlanner.usableUsualStart(NotificationConfig(), 7 * 60))
    }

    @Test
    fun streakKeepNeedsOnlyOneHourGap() {
        val usualSent = NotificationLogEntry(NotificationType.USUAL_TIME, (20 * 60 + 5) * 60_000L, LogStatus.SENT)
        // 夜のラストチャンス：前の通知から1時間たてば、3時間の間隔ルールより優先して届く
        assertEquals(listOf(NotificationType.STREAK_KEEP), types(input(minute = 21 * 60 + 5, streak = 4, usual = usual, log = listOf(usualSent))))
        assertTrue(types(input(minute = 21 * 60, streak = 4, usual = usual, log = listOf(usualSent))).isEmpty())
        // ほかの種類は従来どおり3時間あける
        assertTrue(types(input(minute = 21 * 60 + 5, streak = 0, usual = usual, todaySeconds = 60, log = listOf(usualSent))).isEmpty())
    }

    @Test
    fun backOffWhenNotificationsAreIgnored() {
        val one = listOf(NotificationLogEntry(NotificationType.MORNING, 9 * hour, LogStatus.SENT))
        // 3日続けて勉強していない：1日1回まで
        assertTrue(types(input(minute = 19 * 60, idle = 3, missed = 3, log = one)).isEmpty())
        assertEquals(listOf(NotificationType.RESUME), types(input(minute = 9 * 60, idle = 3, missed = 3)))
        // 7日続いた：3日に1回だけ
        val days = (0L..5L).map { today.plusDays(it) }
        val sentDays = days.filter { types(input(minute = 9 * 60, idle = 7, missed = 7, date = it)).isNotEmpty() }
        assertEquals(2, sentDays.size)
        assertEquals(3L, sentDays[1].toEpochDay() - sentDays[0].toEpochDay())
        assertEquals(0, NotificationPlanner.effectiveMaxReminders(NotificationConfig(maxRemindersPerDay = 0), today, idleDays = 0))
    }

    @Test
    fun sameTypeNotRepeatedSameDay() {
        val sent = NotificationLogEntry(NotificationType.NOT_STARTED, 0, LogStatus.SENT)
        assertTrue(types(input(minute = 19 * 60 + 59, log = listOf(sent))).isEmpty())
    }

    @Test
    fun snoozeIgnoresIntervalButRespectsCapAndQuiet() {
        val sent = NotificationLogEntry(NotificationType.NOT_STARTED, 19 * hour, LogStatus.SENT)
        val p = NotificationPlanner.plan(input(minute = 20 * 60, log = listOf(sent), snooze = "abc"))
        assertEquals(NotificationType.SNOOZE, p.single().type)
        assertEquals("2026-11-10:SNOOZE:abc", p.single().dedupeKey)
        val two = listOf(sent, NotificationLogEntry(NotificationType.SNOOZE, 20 * hour, LogStatus.SENT))
        assertTrue(types(input(minute = 21 * 60, log = two, snooze = "def", config = NotificationConfig(maxRemindersPerDay = 2))).isEmpty())
        assertTrue(types(input(minute = 23 * 60, snooze = "ghi")).isEmpty())
    }

    @Test
    fun foregroundSuppressesReminders() {
        assertTrue(types(input(minute = 19 * 60, foreground = true)).isEmpty())
        assertEquals(LogStatus.SHOWN_IN_APP, NotificationPlanner.plan(input(minute = 19 * 60, todaySeconds = 600, foreground = true)).single().status)
    }

    @Test
    fun milestoneMergedIntoAchievement() {
        val p = NotificationPlanner.plan(input(minute = 19 * 60, todaySeconds = 600, milestone = 7)).single()
        assertEquals(NotificationType.ACHIEVEMENT, p.type)
        assertTrue(p.title.contains("7日"))
    }

    @Test
    fun quietWindowWrapsMidnight() {
        val w = MinuteWindow(22 * 60, 8 * 60)
        assertTrue(w.contains(23 * 60))
        assertTrue(w.contains(7 * 60))
        assertFalse(w.contains(8 * 60))
        assertFalse(w.contains(12 * 60))
    }
}
