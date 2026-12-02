package com.harugon.manalog.ui.common

import com.harugon.manalog.domain.logic.StudyRhythm
import com.harugon.manalog.domain.model.DayStatus
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

object Format {
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
    private val dateTimeFmt = DateTimeFormatter.ofPattern("M/d HH:mm")

    /** 表示は分・秒（1時間以上は時間・分） */
    fun duration(seconds: Long): String {
        val s = seconds.coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return when {
            h > 0 -> if (m > 0) "${h}時間${m}分" else "${h}時間"
            m > 0 -> if (sec > 0) "${m}分${sec}秒" else "${m}分"
            else -> "${sec}秒"
        }
    }

    /** 分単位の短い表示（グラフ等） */
    fun minutesShort(seconds: Long): String {
        val m = seconds / 60
        return if (m >= 60) "${m / 60}h${if (m % 60 > 0) "${m % 60}m" else ""}" else "${m}分"
    }

    fun time(epochMillis: Long, zone: ZoneId): String = Instant.ofEpochMilli(epochMillis).atZone(zone).format(timeFmt)

    fun dateTime(epochMillis: Long, zone: ZoneId): String = Instant.ofEpochMilli(epochMillis).atZone(zone).format(dateTimeFmt)

    fun minuteOfDay(minute: Int): String = "%02d:%02d".format(minute / 60 % 24, minute % 60)

    /**
     * 時計の表示（25:00 / 1:05:09）。
     * 残り時間は切り上げ（[roundUp]。「00:00」になるのは終わったとき）、経過時間は切り捨てる。
     */
    fun clock(millis: Long, roundUp: Boolean = false): String {
        val ms = millis.coerceAtLeast(0)
        val total = if (roundUp) (ms + 999) / 1000 else ms / 1000
        val h = total / 3600
        val m = total % 3600 / 60
        val sec = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
    }

    /** 学習リズムの説明（「平日は20:10ごろ、休日は9:30ごろ」「毎日20:10ごろ」）。わからなければ null */
    fun rhythm(r: StudyRhythm): String? {
        fun t(m: Int) = "%d:%02d".format(m / 60 % 24, m % 60)
        val wd = r.weekdayStart
        val we = r.weekendStart
        return when {
            wd != null && we != null && wd == we -> "毎日${t(wd)}ごろ"
            wd != null && we != null -> "平日は${t(wd)}ごろ、休日は${t(we)}ごろ"
            wd != null -> "平日は${t(wd)}ごろ"
            we != null -> "休日は${t(we)}ごろ"
            else -> null
        }
    }

    fun dayOfWeekShort(d: DayOfWeek): String = d.getDisplayName(TextStyle.SHORT, Locale.JAPANESE)

    fun dateLong(date: LocalDate): String = "${date.year}年${date.monthValue}月${date.dayOfMonth}日(${dayOfWeekShort(date.dayOfWeek)})"

    fun dateShort(date: LocalDate): String = "${date.monthValue}月${date.dayOfMonth}日"

    fun statusLabel(status: DayStatus): String = when (status) {
        DayStatus.FUTURE -> "未来"
        DayStatus.BEFORE_START -> "対象外"
        DayStatus.TODAY -> "今日・学習中"
        DayStatus.ACHIEVED -> "達成"
        DayStatus.PARTIAL -> "学習あり・未達"
        DayStatus.MISSED -> "未学習"
        DayStatus.UNMEASURED -> "未計測"
        DayStatus.REST -> "休息日"
    }

    /** 色だけに依存しないための記号 */
    fun statusSymbol(status: DayStatus): String = when (status) {
        DayStatus.ACHIEVED -> "✓"
        DayStatus.PARTIAL -> "△"
        DayStatus.MISSED -> "−"
        DayStatus.UNMEASURED -> "?"
        DayStatus.REST -> "休"
        else -> ""
    }
}
