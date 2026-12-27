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
        assertEquals("絵文字だけを外して使う", "おかえり！", parsed[CheerSituation.RESUME])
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

    /** 頼んだ形から崩れた返事も読み取る */
    @Test
    fun readsRepliesInOtherShapes() {
        val expected = mapOf(
            CheerSituation.MORNING to "おはよう、今日もいこう！",
            CheerSituation.ACHIEVEMENT to "やったね、すごいよ！",
            CheerSituation.LEVEL_UP to "森が大きくなったよ！",
        )
        val shapes = mapOf(
            "次の行に文" to "はい、作りました。\n\n**朝**\nおはよう、今日もいこう！\n\n### 達成：\n- やったね、すごいよ！\n\n成長\n森が大きくなったよ！",
            "表" to "| 場面 | ひとこと |\n|---|---|\n| 朝 | おはよう、今日もいこう！ |\n| 達成 | やったね、すごいよ！ |\n| 成長 | 森が大きくなったよ！ |",
            "JSON" to "```json\n{\n  \"朝\": \"おはよう、今日もいこう！\",\n  \"達成\": \"やったね、すごいよ！\",\n  \"成長\": \"森が大きくなったよ！\"\n}\n```",
            "1行の JSON" to "{\"朝\":\"おはよう、今日もいこう！\",\"達成\":\"やったね、すごいよ！\",\"成長\":\"森が大きくなったよ！\"}",
            "1行に続けて" to "朝：おはよう、今日もいこう！ 達成：やったね、すごいよ！ 成長：森が大きくなったよ！",
            "説明付きの名前" to "朝（朝のあいさつと、軽いさそい）：おはよう、今日もいこう！\n達成（お祝い）：やったね、すごいよ！\n成長（成長した）：森が大きくなったよ！",
            "かっこだけ" to "【朝】おはよう、今日もいこう！\n【達成】やったね、すごいよ！\n【成長】森が大きくなったよ！",
            "太字と番号" to "1. **朝** おはよう、今日もいこう！\n2. **達成** やったね、すごいよ！\n3. **成長** 森が大きくなったよ！",
            "絵文字と文字数" to "朝：☀️おはよう、今日もいこう！✨\n達成：やったね、すごいよ！🎉（10文字）\n成長：「森が大きくなったよ！」🌳",
        )
        shapes.forEach { (name, raw) -> assertEquals(name, expected, CheerPrompt.parse(raw)) }
    }

    /** 場面の名前で始まるだけの文や、書き方の例は、場面の文として読まない */
    @Test
    fun ignoresLinesThatAreNotForASituation() {
        assertTrue(CheerPrompt.parse("朝の空気は気持ちいいね。\n連続で続いているのがすてき！\n雨の日：雨の音を聞きながら、のんびり進もうね。").isEmpty())
        // 「成長間近」を「成長」と取り違えない
        assertEquals(setOf(CheerSituation.NEAR_LEVEL_UP), CheerPrompt.parse("成長間近：もうすぐ何かが起きそうだよ！").keys)
        assertEquals(setOf(CheerSituation.HOME_DONE), CheerPrompt.parse("ホーム達成：今日もやりきったね！").keys)
    }

    @Test
    fun longTextIsCutAtASentenceAndRejectionsAreCounted() {
        val first = "今日も少しずつ進んでいるね。"
        val reading = CheerPrompt.read("朝：$first${"とても長い文が".repeat(8)}続くよ。\n達成：あと5分だよ！\n夜：${"あ".repeat(60)}\n連続：サボらないでね")
        assertEquals(mapOf(CheerSituation.MORNING to first), reading.lines)
        assertEquals(
            mapOf(CheerPrompt.Reject.DIGIT to 1, CheerPrompt.Reject.LENGTH to 1, CheerPrompt.Reject.BANNED to 1),
            reading.rejected,
        )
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
        val batches = CheerPrompt.batches(ctx)
        assertEquals("いまホームに出る場面から頼む", ctx.homeSituation(), batches.first().first())
        assertEquals(CheerSituation.entries.toSet(), batches.flatten().toSet())
        assertEquals(CheerSituation.entries.size, batches.flatten().size)
        batches.forEach { batch ->
            val prompt = CheerPrompt.build(ctx, batch)
            CheerSituation.entries.forEach { assertEquals(it in batch, prompt.contains("\n${it.label}（")) }
            assertTrue(prompt.contains("土曜日"))
            // 頼む文をそのまま返されても、ひとこととして使わない
            assertTrue(CheerPrompt.parse(prompt).isEmpty())
        }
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
