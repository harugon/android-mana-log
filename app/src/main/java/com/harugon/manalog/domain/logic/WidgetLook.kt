package com.harugon.manalog.domain.logic

import java.time.Instant
import java.time.ZoneId

/**
 * ともしびウィジェットの表情としぐさ、ひとこと。一日の中で変わるので、ホーム画面で見るたびに少し違う。
 * 時間がたっても、慌てたり悲しんだりはしない（待つか、眠るだけ）。
 */
data class WidgetLook(
    val mood: MascotMood,
    /** 手をふる */
    val waving: Boolean,
    /** 今日の学習時間に添える、または時間の代わりに出すひとこと */
    val line: String,
) {
    enum class DayPart {
        MORNING, DAYTIME, EVENING, NIGHT;

        companion object {
            fun of(hour: Int): DayPart = when (hour) {
                in 5..10 -> MORNING
                in 11..16 -> DAYTIME
                in 17..21 -> EVENING
                else -> NIGHT
            }
        }
    }

    companion object {
        /** 端末の現地時刻の「時」（森の時間帯と同じ決め方） */
        fun hourOf(now: Long): Int = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).hour

        /** @param hour 端末の現在時刻の「時」 */
        fun of(hour: Int, achieved: Boolean, isRestDay: Boolean, todaySeconds: Long, remainingSeconds: Long): WidgetLook {
            val part = DayPart.of(hour)
            val started = todaySeconds >= 60
            val today = "今日 ${todaySeconds / 60}分"
            val left = "$today・あと${(remainingSeconds + 59) / 60}分"
            return when {
                achieved -> WidgetLook(MascotMood.CELEBRATE, waving = false, "$today・達成！")
                isRestDay && !started -> WidgetLook(MascotMood.SLEEPY, waving = false, "今日はお休み")
                part == DayPart.NIGHT -> WidgetLook(MascotMood.SLEEPY, waving = false, if (started) "$today・おつかれさま" else "またあした")
                started -> WidgetLook(MascotMood.CHEER, waving = false, left)
                part == DayPart.MORNING -> WidgetLook(MascotMood.IDLE, waving = true, "おはよう！")
                part == DayPart.DAYTIME -> WidgetLook(MascotMood.IDLE, waving = false, "いつでも待ってるよ")
                else -> WidgetLook(MascotMood.CHEER, waving = false, "5分だけ、どう？")
            }
        }
    }
}
