package com.harugon.manalog.ui

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * 画面テスト用の時間帯。アプリは実際の現在時刻で表示を決める（22時〜6時は「ともしび」が眠そうになり、
 * タップしてもくすぐったがらない、日付の変わり目では「今日」の記録がずれる、など）。
 * いつテストを動かしても同じ流れになるよう、今がその地域で 12 時台になる時差を使う。
 */
internal fun daytimeZone(now: Instant = Instant.now()): ZoneId {
    val utcHour = now.atOffset(ZoneOffset.UTC).hour
    return ZoneOffset.ofHours(12 - utcHour)
}
