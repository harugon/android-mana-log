package com.harugon.manalog.launcher

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import com.harugon.manalog.R

/**
 * 選べるアプリアイコン。追加のアイコンは実績バッジ（最長連続達成日数）で解放される。
 * Android にはアプリアイコンを自由に描き換える公開APIがないため、
 * マニフェストに用意した activity-alias のうち1つだけを有効にして切り替える。
 */
enum class AppIconVariant(
    val aliasSimpleName: String,
    val label: String,
    val requiredStreak: Int,
    @DrawableRes val foreground: Int,
    @ColorRes val background: Int,
) {
    DEFAULT("IconDefault", "標準", 0, R.drawable.ic_launcher_foreground, R.color.ic_launcher_background),
    NIGHT("IconNight", "ナイト", 0, R.drawable.ic_launcher_foreground_night, R.color.ic_launcher_background_night),
    SUNRISE("IconSunrise", "サンライズ", 7, R.drawable.ic_launcher_foreground_sunrise, R.color.ic_launcher_background_sunrise),
    GOLD("IconGold", "ゴールド", 30, R.drawable.ic_launcher_foreground_gold, R.color.ic_launcher_background_gold),
    LEGEND("IconLegend", "レジェンド", 100, R.drawable.ic_launcher_foreground_legend, R.color.ic_launcher_background_legend),
    ;

    fun isUnlocked(longestStreak: Int) = longestStreak >= requiredStreak

    companion object {
        /** activity-alias はマニフェストの namespace 基準で解決される */
        const val ALIAS_PACKAGE = "com.harugon.manalog.launcher"
    }
}

class AppIconManager(private val context: Context) {

    private val pm: PackageManager get() = context.packageManager

    private fun component(v: AppIconVariant) = ComponentName(context.packageName, "${AppIconVariant.ALIAS_PACKAGE}.${v.aliasSimpleName}")

    /** 現在ランチャーに表示されているアイコン */
    fun current(): AppIconVariant = AppIconVariant.entries.firstOrNull { v ->
        when (pm.getComponentEnabledSetting(component(v))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> v == AppIconVariant.DEFAULT // マニフェストの初期値
            else -> false
        }
    } ?: AppIconVariant.DEFAULT

    /**
     * アイコンを切り替える。使用中の入口を無効にすると画面が閉じることがあるため、
     * アプリが裏に回ったとき（ManaLogApp の ON_STOP）に呼ぶ。
     * 入口が1つもない瞬間を作らないよう、先に新しいものを有効にしてから他を無効にする。
     */
    fun apply(target: AppIconVariant) {
        if (current() == target) return
        pm.setComponentEnabledSetting(component(target), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        AppIconVariant.entries.filter { it != target }.forEach {
            pm.setComponentEnabledSetting(component(it), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
    }
}
