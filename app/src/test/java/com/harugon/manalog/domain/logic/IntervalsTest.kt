package com.harugon.manalog.domain.logic

import org.junit.Assert.assertEquals
import org.junit.Test

class IntervalsTest {

    @Test
    fun union_mergesOverlapsAndKeepsGaps() {
        val result = Intervals.union(
            listOf(TimeInterval(0, 10), TimeInterval(5, 20), TimeInterval(30, 40), TimeInterval(40, 45)),
        )
        assertEquals(listOf(TimeInterval(0, 20), TimeInterval(30, 45)), result)
    }

    @Test
    fun union_withGapTolerance() {
        val result = Intervals.union(listOf(TimeInterval(0, 10), TimeInterval(13, 20)), gapMillis = 3)
        assertEquals(listOf(TimeInterval(0, 20)), result)
    }

    @Test
    fun totalMillis_doesNotDoubleCount() {
        assertEquals(20, Intervals.totalMillis(listOf(TimeInterval(0, 10), TimeInterval(0, 10), TimeInterval(5, 20))))
    }

    @Test
    fun clip_trimsToRange() {
        val result = Intervals.clip(listOf(TimeInterval(0, 10), TimeInterval(15, 30), TimeInterval(40, 50)), TimeInterval(5, 20))
        assertEquals(listOf(TimeInterval(5, 10), TimeInterval(15, 20)), result)
    }

    @Test
    fun uncovered_reportsMissingPart() {
        val covered = listOf(TimeInterval(0, 40), TimeInterval(60, 100))
        assertEquals(20, Intervals.uncoveredMillis(covered, TimeInterval(0, 100)))
        assertEquals(0, Intervals.uncoveredMillis(covered, TimeInterval(10, 30)))
    }
}
