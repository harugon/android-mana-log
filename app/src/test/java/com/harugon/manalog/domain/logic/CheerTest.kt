package com.harugon.manalog.domain.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CheerTest {
    private val date = LocalDate.of(2026, 11, 28)

    @Test
    fun parseAcceptsGoodLinesAndRejectsBadOnes() {
        val raw = """
            朝：おはよう！今日もちょっとだけ進もうね。
            未学習: 「まだ間に合うよ、のぞいてみよう！」
            あと少し：あと5分でゴールだよ！
            連続：今日もサボらないでね
            再開：🔥おかえり！
            達成：やったね！最高の一日だよ。
            ホーム開始：きょうも一緒にがんばろう！
            関係ない行
            夜：Good night
        """.trimIndent()
        val parsed = CheerPrompt.parse(raw)
        assertEquals("おはよう！今日もちょっとだけ進もうね。", parsed[CheerSituation.MORNING])
        assertEquals("まだ間に合うよ、のぞいてみよう！", parsed[CheerSituation.NOT_STARTED]) // 括弧を除去
        assertFalse("数字を含む文は使わない", parsed.containsKey(CheerSituation.GOAL_REMAINING))
        assertFalse("責める言葉は使わない", parsed.containsKey(CheerSituation.STREAK_KEEP))
        assertFalse("絵文字は使わない", parsed.containsKey(CheerSituation.RESUME))
        assertFalse("日本語を含まない文は使わない", parsed.containsKey(CheerSituation.HOME_NIGHT))
        assertTrue(parsed.containsKey(CheerSituation.ACHIEVEMENT))
        assertTrue(parsed.containsKey(CheerSituation.HOME_START))
    }

    @Test
    fun parseToleratesNumbersBulletsAndBrackets() {
        val raw = """
            1. 朝：おはよう、今日もいっしょにいこう！
            (2) 未学習：まだ間に合うよ、のぞいてみよう！
            ③ あと少し：もうすぐゴールだよ、その調子！
            - **連続**：今日も続けられたらすてきだね。
            **達成：**やったね、今日のゴールに届いたよ！
            【夜】：今日もおつかれさま、ゆっくり休もうね。
        """.trimIndent()
        val parsed = CheerPrompt.parse(raw)
        assertEquals("おはよう、今日もいっしょにいこう！", parsed[CheerSituation.MORNING])
        assertEquals("まだ間に合うよ、のぞいてみよう！", parsed[CheerSituation.NOT_STARTED])
        assertEquals("もうすぐゴールだよ、その調子！", parsed[CheerSituation.GOAL_REMAINING])
        assertEquals("今日も続けられたらすてきだね。", parsed[CheerSituation.STREAK_KEEP])
        assertEquals("やったね、今日のゴールに届いたよ！", parsed[CheerSituation.ACHIEVEMENT])
        assertEquals("今日もおつかれさま、ゆっくり休もうね。", parsed[CheerSituation.HOME_NIGHT])
    }

    @Test
    fun lengthLimit() {
        assertFalse(CheerPrompt.isAcceptable("あ".repeat(CheerPrompt.MAX_LENGTH + 1)))
        assertFalse(CheerPrompt.isAcceptable("やあ"))
        assertTrue(CheerPrompt.isAcceptable("今日もいっしょに進もう！"))
    }

    @Test
    fun encodeDecodeRoundTrip() {
        val map = mapOf(CheerSituation.MORNING to "おはよう、今日もいこう！", CheerSituation.ACHIEVEMENT to "やったね！")
        assertEquals(map, CheerPrompt.decode(CheerPrompt.encode(map)))
    }

    @Test
    fun promptListsEverySituation() {
        val ctx = CheerContext(date, 9 * 60, 5, 10, 0, false, 0, true)
        val prompt = CheerPrompt.build(ctx)
        CheerSituation.entries.forEach { assertTrue(prompt.contains("${it.label}：")) }
        assertTrue(prompt.contains("土曜日"))
    }

    @Test
    fun bankIsDeterministicAndValid() {
        CheerSituation.entries.forEach { s ->
            assertEquals(CheerBank.pick(s, date), CheerBank.pick(s, date))
            CheerBank.all(s).forEach { line -> assertTrue("テンプレートも同じ基準を満たす: $line", CheerPrompt.isAcceptable(line)) }
        }
    }

    @Test
    fun moodAndHomeSituation() {
        fun ctx(minute: Int, sec: Long, achieved: Boolean) = CheerContext(date, minute, 0, 10, sec, achieved, 0, false)
        assertEquals(MascotMood.CELEBRATE, ctx(12 * 60, 600, true).mood())
        assertEquals(CheerSituation.HOME_DONE, ctx(23 * 60, 600, true).homeSituation())
        assertEquals(MascotMood.SLEEPY, ctx(23 * 60, 0, false).mood())
        assertEquals(MascotMood.CHEER, ctx(12 * 60, 120, false).mood())
        assertEquals(CheerSituation.HOME_START, ctx(9 * 60, 0, false).homeSituation())
    }

    @Test
    fun notificationMapping() {
        assertEquals(CheerSituation.NOT_STARTED, CheerSituation.forNotification(NotificationType.SNOOZE))
        assertEquals(CheerSituation.ACHIEVEMENT, CheerSituation.forNotification(NotificationType.ACHIEVEMENT))
    }
}
