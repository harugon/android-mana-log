package com.harugon.manalog.ui.forest

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.FileProvider
import com.harugon.manalog.data.prefs.GrowthPrefs
import com.harugon.manalog.domain.logic.MascotMood
import com.harugon.manalog.domain.model.GrowthState
import com.harugon.manalog.ui.mascot.TomoshibiPose
import com.harugon.manalog.ui.mascot.drawTomoshibi
import com.harugon.manalog.ui.mascot.TOMOSHIBI_GROUND
import com.harugon.manalog.ui.mascot.still
import com.harugon.manalog.ui.mascot.tomoshibiScale
import java.io.File
import java.time.Instant
import java.time.ZoneId

object ForestScenes {
    /** 育成状態と設定から森の描画状態を作る。時間帯・季節は端末の現地時刻で決める */
    fun of(growth: GrowthState, prefs: GrowthPrefs, now: Long, zone: ZoneId = ZoneId.systemDefault()): ForestScene {
        val z = Instant.ofEpochMilli(now).atZone(zone)
        return ForestScene(
            stage = growth.stage.level,
            items = growth.unlockedIds,
            timeOfDay = if (prefs.timeOfDay) TimeOfDay.of(z.hour) else TimeOfDay.DAY,
            season = if (prefs.season) Season.of(z.monthValue) else null,
        )
    }
}

/** Compose の画面を使わずに森・ともしびを画像にする（ウィジェット・画像保存用） */
object ForestRenderer {

    fun render(
        scene: ForestScene,
        level: Int,
        mood: MascotMood = MascotMood.IDLE,
        width: Int,
        height: Int,
        mascotX: Float = 0.5f,
        withMascot: Boolean = true,
        pose: TomoshibiPose = TomoshibiPose.still(mood, level),
    ): Bitmap {
        val img = ImageBitmap(width, height)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(img), Size(width.toFloat(), height.toFloat())) {
            drawForestSky(scene)
            drawForestSkyAmbient(scene, FOREST_STILL_T)
            drawForestLand(scene)
            drawForestGroundAmbient(scene, FOREST_STILL_T)
            if (withMascot) inRect(mascotRect(mascotX)) { drawTomoshibi(pose) }
        }
        return img.asAndroidBitmap()
    }

    /** 小さいレベルのともしびも、ウィジェットや通知では枠いっぱいに見せるための倍率 */
    fun fillZoom(level: Int): Float = 1f / tomoshibiScale(level)

    /** @param zoom 足もとを中心にした拡大率 */
    fun renderMascot(
        level: Int,
        mood: MascotMood,
        sizePx: Int,
        pose: TomoshibiPose = TomoshibiPose.still(mood, level),
        zoom: Float = 1f,
    ): Bitmap {
        val img = ImageBitmap(sizePx, sizePx)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(img), Size(sizePx.toFloat(), sizePx.toFloat())) {
            scale(zoom, pivot = Offset(size.width / 2, size.height * TOMOSHIBI_GROUND)) { drawTomoshibi(pose) }
        }
        return img.asAndroidBitmap()
    }
}

/** 森の画像の保存・共有（P1）。端末内で作成し、共有先はユーザーが選ぶ */
object ForestImage {
    private const val WIDTH = 1600
    private const val HEIGHT = 1000

    /** 共有用の画像：森とともしびに、レベルと称号のラベルを添える */
    fun compose(scene: ForestScene, growth: GrowthState, mood: MascotMood = MascotMood.CHEER): Bitmap {
        val bmp = ForestRenderer.render(scene, growth.level.level, mood, WIDTH, HEIGHT, mascotX = 0.5f)
        val canvas = android.graphics.Canvas(bmp)
        val title = "Lv.${growth.level.level} ${growth.level.title}"
        val sub = "${growth.stage.name}｜ともしびログ"
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF3A2410.toInt(); textSize = 54f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF6B4E33.toInt(); textSize = 36f }
        val w = maxOf(titlePaint.measureText(title), subPaint.measureText(sub)) + 72f
        val rect = RectF(36f, 36f, 36f + w, 36f + 150f)
        canvas.drawRoundRect(rect, 32f, 32f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE6FFFBF2.toInt() })
        canvas.drawText(title, rect.left + 36f, rect.top + 70f, titlePaint)
        canvas.drawText(sub, rect.left + 36f, rect.top + 122f, subPaint)
        return bmp
    }

    /** 端末の「ピクチャ/ともしびログ」に保存（API 29 以降は権限不要） */
    fun saveToGallery(context: Context, bitmap: Bitmap): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "tomoshibilog_forest_${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ともしびログ")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("insert failed")
        try {
            resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: error("open failed")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return uri
    }

    /** 共有シートを開く Intent を作る（画像はアプリのキャッシュに置き、FileProvider で渡す） */
    fun share(context: Context, bitmap: Bitmap): Intent {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "tomoshibilog_forest.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(send, "学習の森を共有")
    }
}
