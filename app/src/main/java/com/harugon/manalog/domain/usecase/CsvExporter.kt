package com.harugon.manalog.domain.usecase

import com.harugon.manalog.data.repository.DataSnapshot
import com.harugon.manalog.domain.logic.StatsCalculator
import java.time.Instant
import java.time.format.DateTimeFormatter

/**
 * 学習履歴のCSV出力（P1 / F15）。日別集計（record_type=day）と区間（record_type=session）を1ファイルに出力する。
 */
object CsvExporter {
    private const val HEADER = "record_type,date,start,end,seconds,goal_seconds,status,source,app_package,app_name,memo,group"

    fun export(snapshot: DataSnapshot, calc: StatsCalculator): String {
        val zone = snapshot.settings.zone
        val fmt = DateTimeFormatter.ISO_OFFSET_DATE_TIME
        fun ts(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).format(fmt)
        val names = snapshot.apps.associate { it.packageName to it.displayName }
        val sb = StringBuilder()
        sb.append('\uFEFF') // Excelで文字化けしないようBOMを付与
        sb.append(HEADER).append("\r\n")
        val start = calc.setupDate
        if (start != null && start <= calc.today) {
            calc.days(start, calc.today).forEach { d ->
                sb.row("day", d.date.toString(), "", "", d.totalSeconds.toString(), d.goalSeconds.toString(), d.status.name, "", "", "", "", "")
                d.groups.forEach { g ->
                    sb.row("group_day", d.date.toString(), "", "", g.seconds.toString(), g.goalSeconds.toString(), if (g.achieved) "ACHIEVED" else "", "", "", "", "", g.name)
                }
            }
        }
        snapshot.usage.sortedBy { it.start }.forEach { s ->
            sb.row(
                "session", calc.dateOf(s.start).toString(), ts(s.start), ts(s.end), ((s.end - s.start) / 1000).toString(),
                "", s.quality.name, "auto", s.packageName, names[s.packageName].orEmpty(), "",
                snapshot.groups.firstOrNull { s.packageName in it.packages }?.name.orEmpty(),
            )
        }
        snapshot.manual.sortedBy { it.start }.forEach { m ->
            sb.row(
                "session", calc.dateOf(m.start).toString(), ts(m.start), ts(m.end), ((m.end - m.start) / 1000).toString(),
                "", "", if (m.fromTimer) "timer" else "manual", "", "", m.memo.orEmpty(),
                snapshot.groups.firstOrNull { it.id == m.groupId }?.name.orEmpty(),
            )
        }
        return sb.toString()
    }

    private fun StringBuilder.row(vararg cols: String) {
        append(cols.joinToString(",") { escape(it) }).append("\r\n")
    }

    fun escape(value: String): String {
        val needsQuote = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        // 表計算ソフトでの数式実行を防ぐ
        val safe = if (value.isNotEmpty() && value[0] in "=+-@" && value.toDoubleOrNull() == null) "'$value" else value
        return if (needsQuote || safe != value) "\"" + safe.replace("\"", "\"\"") + "\"" else value
    }
}
