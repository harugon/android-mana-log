package com.harugon.manalog.haptics

import android.content.Context
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibrationEffect.Composition
import android.os.VibratorManager

/**
 * [HapticScore] を端末で鳴らす。
 * 触覚部品（コツッ・ドン・ふわっ）を組み合わせられる端末ではその組み合わせで、それ以外では強弱のある振動で表す。
 * 用途を「タッチ操作」にしているので、端末の設定で触覚をオフにしていれば鳴らない。
 */
class HapticPlayer(context: Context) {
    private val vibrator = context.getSystemService(VibratorManager::class.java).defaultVibrator
    private val rich by lazy { vibrator.areAllPrimitivesSupported(*HapticScore.Kind.entries.map(::primitive).toIntArray()) }

    /** 前の触覚が残っていれば止めて、新しく鳴らす */
    fun play(score: HapticScore) {
        if (!vibrator.hasVibrator()) return
        vibrator.vibrate(if (rich) compose(score) else wave(score), VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
    }

    private fun compose(score: HapticScore): VibrationEffect {
        val c = VibrationEffect.startComposition()
        var previous = 0L
        score.notes.forEach { n ->
            // 前の部品の長さは端末ごとに違うので、「前の始まりから何ミリ秒後」で置く
            c.addPrimitive(primitive(n.kind), n.strength, (n.at - previous).toInt(), Composition.DELAY_TYPE_RELATIVE_START_OFFSET)
            previous = n.at
        }
        return c.compose()
    }

    private fun wave(score: HapticScore): VibrationEffect =
        score.toWave().let { VibrationEffect.createWaveform(it.timings, it.amplitudes, -1) }

    private fun primitive(kind: HapticScore.Kind): Int = when (kind) {
        HapticScore.Kind.TICK -> Composition.PRIMITIVE_TICK
        HapticScore.Kind.CLICK -> Composition.PRIMITIVE_CLICK
        HapticScore.Kind.THUD -> Composition.PRIMITIVE_THUD
        HapticScore.Kind.RISE -> Composition.PRIMITIVE_QUICK_RISE
    }

    companion object {
        /** 通知チャンネルに設定する、終わり・達成の振動 */
        fun notice(): VibrationEffect = VibrationEffect.createWaveform(HapticScore.NOTICE_TIMINGS, HapticScore.NOTICE_AMPLITUDES, -1)
    }
}
