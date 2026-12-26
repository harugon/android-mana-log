package com.harugon.manalog.domain.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** ともしびウィジェットの、一日の中での変わり方 */
class WidgetLookTest {

    private fun look(hour: Int, minutes: Int = 0, goal: Int = 10, rest: Boolean = false) =
        WidgetLook.of(hour, achieved = minutes >= goal, isRestDay = rest, todaySeconds = minutes * 60L, remainingSeconds = (goal - minutes).coerceAtLeast(0) * 60L)

    @Test
    fun changesThroughTheDayBeforeStudying() {
        assertTrue("朝は手をふる", look(7).waving)
        assertEquals(MascotMood.IDLE, look(13).mood)
        assertEquals("夕方は応援", MascotMood.CHEER, look(19).mood)
        assertEquals("夜は眠る", MascotMood.SLEEPY, look(23).mood)
        assertEquals(MascotMood.SLEEPY, look(3).mood)
        assertEquals("時間帯ごとにひとことも変わる", 4, listOf(7, 13, 19, 23).map { look(it).line }.toSet().size)
    }

    @Test
    fun showsWhatIsLeftOnceStarted() {
        assertEquals("今日 6分・あと4分", look(8, minutes = 6).line)
        assertEquals(MascotMood.CHEER, look(13, minutes = 6).mood)
        assertEquals("夜は急かさない", "今日 6分・おつかれさま", look(23, minutes = 6).line)
    }

    @Test
    fun celebratesAllDayAfterTheGoal() {
        (0..23).forEach { assertEquals(MascotMood.CELEBRATE, look(it, minutes = 12).mood) }
        assertEquals("今日 12分・達成！", look(23, minutes = 12).line)
    }

    @Test
    fun restsOnRestDaysUnlessStarted() {
        assertEquals("今日はお休み", look(19, rest = true).line)
        assertEquals(MascotMood.SLEEPY, look(8, rest = true).mood)
        assertEquals(MascotMood.CHEER, look(19, minutes = 3, rest = true).mood)
    }

    @Test
    fun neverBlames() {
        for (h in 0..23) for (m in listOf(0, 3, 12)) {
            val line = look(h, minutes = m).line
            assertFalse(line, listOf("まだ", "のに", "切れ", "急い", "危な").any { it in line })
        }
    }
}
