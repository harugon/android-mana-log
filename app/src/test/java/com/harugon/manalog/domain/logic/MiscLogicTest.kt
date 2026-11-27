package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.model.UsageSessionData
import com.harugon.manalog.domain.usecase.CsvExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class MiscLogicTest {

    @Test
    fun csvEscape() {
        assertEquals("abc", CsvExporter.escape("abc"))
        assertEquals("\"a,b\"", CsvExporter.escape("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", CsvExporter.escape("say \"hi\""))
        assertEquals("\"'=SUM(A1)\"", CsvExporter.escape("=SUM(A1)"))
        assertEquals("-5", CsvExporter.escape("-5"))
    }

    @Test
    fun patternSuggestsMedianStart() {
        val zone = ZoneId.of("Asia/Tokyo")
        val today = LocalDate.of(2026, 11, 14)
        fun at(d: LocalDate, h: Int, m: Int) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
        val starts = listOf(20 to 0, 20 to 30, 21 to 0, 20 to 10, 19 to 50)
        val sessions = starts.mapIndexed { i, (h, m) ->
            val d = today.minusDays(i.toLong())
            UsageSessionData(0, "a", at(d, h, m), at(d, h, m) + 10 * 60_000L, SessionQuality.CLOSED)
        }
        val p = PatternAnalyzer.analyze(today, zone, sessions, emptyList())
        assertEquals(5, p.learningDays)
        assertEquals(20 * 60 + 0, p.suggestedStartMinute) // 中央値 20:10 → 15分単位 20:00

        val few = PatternAnalyzer.analyze(today, zone, sessions.take(2), emptyList())
        assertNull(few.suggestedStartMinute)
    }
}
