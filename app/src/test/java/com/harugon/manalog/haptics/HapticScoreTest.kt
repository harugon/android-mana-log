package com.harugon.manalog.haptics

import com.harugon.manalog.haptics.HapticScore.Kind
import com.harugon.manalog.haptics.HapticScore.Note
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HapticScoreTest {

    @Test
    fun notesDoNotOverlap() {
        // 前の音が鳴り終わる前に次を置くと、端末によって抜ける
        HapticScore.ALL.forEach { score ->
            score.notes.zipWithNext { a, b -> assertTrue("$a と $b が近すぎる", b.at - a.at >= a.kind.roomMillis) }
            score.notes.forEach { assertTrue("$it", it.strength in 0.05f..1f) }
        }
    }

    @Test
    fun waveKeepsTheTiming() {
        val wave = HapticScore(listOf(Note(100, Kind.CLICK, 1f), Note(200, Kind.THUD, 0.5f))).toWave()
        assertArrayEquals(longArrayOf(100, 18, 82, 55), wave.timings)
        assertArrayEquals(intArrayOf(0, 255, 0, 127), wave.amplitudes)
    }

    @Test
    fun wavesAreValidForTheVibrator() {
        HapticScore.ALL.forEach { score ->
            val wave = score.toWave()
            assertEquals(wave.timings.size, wave.amplitudes.size)
            assertTrue(wave.timings.all { it > 0 })
            assertTrue(wave.amplitudes.all { it in 0..255 })
            assertEquals(score.notes.last().let { it.at + it.kind.waveMillis }, wave.timings.sum())
        }
        assertEquals(HapticScore.NOTICE_TIMINGS.size, HapticScore.NOTICE_AMPLITUDES.size)
    }

    @Test
    fun risingGetsStronger() {
        val rise = HapticScore(listOf(Note(0, Kind.RISE, 1f))).toWave().amplitudes.toList()
        assertEquals(rise.sorted(), rise)
        assertEquals(255, rise.last())
    }
}
