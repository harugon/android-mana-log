package com.harugon.manalog.ui.forest

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import com.harugon.manalog.ui.mascot.drawSparkle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** 時間帯による演出（仕様 5.2）。経験値や報酬には影響しない */
enum class TimeOfDay(val label: String) {
    MORNING("朝"), DAY("昼"), EVENING("夕方"), NIGHT("夜");

    companion object {
        fun of(hour: Int): TimeOfDay = when (hour) {
            in 5..8 -> MORNING
            in 9..16 -> DAY
            in 17..18 -> EVENING
            else -> NIGHT
        }
    }
}

/** 季節の演出（仕様 5.3、日本の季節区分） */
enum class Season(val label: String) {
    SPRING("春"), SUMMER("夏"), AUTUMN("秋"), WINTER("冬");

    companion object {
        fun of(month: Int): Season = when (month) {
            3, 4, 5 -> SPRING
            6, 7, 8 -> SUMMER
            9, 10, 11 -> AUTUMN
            else -> WINTER
        }
    }
}

/** 描画する森の状態 */
data class ForestScene(
    /** 森の発展段階（1〜10） */
    val stage: Int,
    /** 解放済みアイテムID（連続達成記念の表示に使う） */
    val items: Set<String> = emptySet(),
    val timeOfDay: TimeOfDay = TimeOfDay.DAY,
    /** null のときは季節演出なし */
    val season: Season? = null,
) {
    fun has(id: String) = id in items
    val night get() = timeOfDay == TimeOfDay.NIGHT
}

/** 動きの周期（秒）。すべての周期がこの長さを割り切るようにして、継ぎ目なくループさせる */
const val FOREST_LOOP_SECONDS = 60f
/** アニメーションしないときに使う時刻 */
const val FOREST_STILL_T = 7.5f

private const val TWO_PI = (2 * PI).toFloat()
private fun wave(t: Float, period: Float, phase: Float = 0f) = sin(t / period * TWO_PI + phase)

// ---------- 色 ----------

private val Trunk = Color(0xFF8A5A35)
private val TrunkDark = Color(0xFF6B4226)
private val Wood = Color(0xFFB98451)
private val WoodDark = Color(0xFF8C5E33)
private val Stone = Color(0xFFA7A9AE)
private val StoneDark = Color(0xFF85878D)
private val Water = Color(0xFF7EC8E8)
private val WaterLight = Color(0xFFBDE6F6)
private val Ice = Color(0xFFD5ECF6)
private val PathColor = Color(0xFFEBD7A8)
private val PathEdge = Color(0xFFD3B983)
private val Gold = Color(0xFFFFC93C)
private val GoldLight = Color(0xFFFFF0A8)
private val LanternGlow = Color(0xFFFFD27A)
private val RainbowColors = listOf(
    Color(0xFFFF6B6B), Color(0xFFFFB24D), Color(0xFFFFE45C), Color(0xFF7BDB7B), Color(0xFF5EC8F2), Color(0xFF8C7BFF), Color(0xFFE77BE0),
)

private class Palette(scene: ForestScene) {
    val skyTop: Color
    val skyBottom: Color
    val hillFar: Color
    val hillNear: Color
    val groundTop: Color
    val groundBottom: Color
    val canopy: Color
    val canopyDark: Color
    val canopyLight: Color

    init {
        when (scene.timeOfDay) {
            TimeOfDay.MORNING -> { skyTop = Color(0xFF8EC5EA); skyBottom = Color(0xFFFFE2BF) }
            TimeOfDay.DAY -> { skyTop = Color(0xFF5DB2E8); skyBottom = Color(0xFFD3EEFB) }
            TimeOfDay.EVENING -> { skyTop = Color(0xFF5B5A9C); skyBottom = Color(0xFFFFA36B) }
            TimeOfDay.NIGHT -> { skyTop = Color(0xFF0D1838); skyBottom = Color(0xFF2E4377) }
        }
        when (scene.season) {
            Season.AUTUMN -> {
                hillFar = Color(0xFFE3BE78); hillNear = Color(0xFFD6A65C)
                groundTop = Color(0xFFC8C46C); groundBottom = Color(0xFFA6A24E)
                canopy = Color(0xFFE38A3E); canopyDark = Color(0xFFC75A2C); canopyLight = Color(0xFFF2B860)
            }
            Season.WINTER -> {
                hillFar = Color(0xFFF4F8FB); hillNear = Color(0xFFE4EDF3)
                groundTop = Color(0xFFF3F7FA); groundBottom = Color(0xFFDCE7EE)
                canopy = Color(0xFF3F8A5A); canopyDark = Color(0xFF2F6E47); canopyLight = Color(0xFF5DA374)
            }
            Season.SUMMER -> {
                hillFar = Color(0xFFA6D98C); hillNear = Color(0xFF7DC566)
                groundTop = Color(0xFF8ED166); groundBottom = Color(0xFF5DAE47)
                canopy = Color(0xFF3F9A4C); canopyDark = Color(0xFF2F7C3D); canopyLight = Color(0xFF63B868)
            }
            Season.SPRING, null -> {
                hillFar = Color(0xFFBCE2A6); hillNear = Color(0xFF93CF7C)
                groundTop = Color(0xFFA2D982); groundBottom = Color(0xFF6FBB5B)
                canopy = Color(0xFF4FA25A); canopyDark = Color(0xFF3B8047); canopyLight = Color(0xFF73BD72)
            }
        }
    }
}

// ---------- 配置（幅・高さに対する割合） ----------

private data class Spot(val x: Float, val y: Float, val s: Float = 0f)

private val BACK_TREES = listOf(Spot(0.05f, 0.6f, 0.17f), Spot(0.15f, 0.585f, 0.21f), Spot(0.26f, 0.595f, 0.15f), Spot(0.75f, 0.585f, 0.19f), Spot(0.88f, 0.6f, 0.21f), Spot(0.98f, 0.59f, 0.15f))
private val PEBBLES = listOf(Spot(0.1f, 0.9f), Spot(0.9f, 0.965f), Spot(0.34f, 0.71f))
private val SPROUTS = listOf(Spot(0.235f, 0.8f), Spot(0.7f, 0.765f), Spot(0.36f, 0.94f), Spot(0.93f, 0.72f))
private val FLOWERS = listOf(
    Spot(0.06f, 0.75f, 0f), Spot(0.12f, 0.87f, 1f), Spot(0.2f, 0.935f, 2f), Spot(0.3f, 0.845f, 3f),
    Spot(0.665f, 0.905f, 1f), Spot(0.77f, 0.95f, 0f), Spot(0.955f, 0.8f, 2f), Spot(0.47f, 0.625f, 1f),
)
private val FLOWER_COLORS = listOf(Color(0xFFFF8FB1), Color(0xFFFFD84D), Color(0xFFFFFFFF), Color(0xFFB18CFF))
private val SAPLINGS = listOf(Spot(0.385f, 0.615f, 0.12f), Spot(0.8f, 0.625f, 0.13f))
private val LANTERNS = listOf(Spot(0.44f, 0.9f, 0.14f), Spot(0.665f, 0.86f, 0.13f), Spot(0.5f, 0.64f, 0.09f))
private val GRASS = listOf(Spot(0.04f, 0.97f), Spot(0.18f, 0.78f), Spot(0.28f, 0.98f), Spot(0.52f, 0.97f), Spot(0.62f, 0.78f), Spot(0.73f, 0.9f), Spot(0.86f, 0.88f), Spot(0.97f, 0.96f), Spot(0.42f, 0.7f), Spot(0.08f, 0.66f))
private val BIRD_TREE = BACK_TREES[4]
private const val GREAT_TREE_X = 0.6f
private const val BRIDGE_X = 0.565f
private val POND = Spot(0.845f, 0.8f)
private val RABBIT = Spot(0.71f, 0.835f)

/** 小川の中心線（x の割合 → y の割合） */
private val STREAM_POINTS = listOf(0f to 0.675f, 0.25f to 0.655f, 0.45f to 0.705f, 0.7f to 0.675f, 0.85f to 0.655f, 1f to 0.67f)
private fun streamY(xf: Float): Float {
    for (i in 1 until STREAM_POINTS.size) {
        val (x1, y1) = STREAM_POINTS[i]
        val (x0, y0) = STREAM_POINTS[i - 1]
        if (xf <= x1) return y0 + (y1 - y0) * ((xf - x0) / (x1 - x0))
    }
    return STREAM_POINTS.last().second
}

// ---------- 静止レイヤー ----------

/**
 * 森の静止部分（空・丘・地面・植物・建物）。時刻 t に依存しないため、アニメーション中も再描画しない。
 * 以前の段階の風景は残したまま、段階が上がるごとに要素を足していく。
 */
fun DrawScope.drawForestBase(scene: ForestScene) {
    drawForestSky(scene)
    drawForestLand(scene)
}

/** 空（グラデーション・天の川・太陽・虹）。雲や星はこの上、地上の景色の下に描く */
fun DrawScope.drawForestSky(scene: ForestScene) {
    val pal = Palette(scene)
    val w = size.width
    val h = size.height
    val st = scene.stage

    // 空
    drawRect(Brush.verticalGradient(listOf(pal.skyTop, pal.skyBottom), startY = 0f, endY = h * 0.6f))
    // 星降る森の天の川（夜）
    if (st >= 9 && scene.night) {
        rotate(-18f, pivot = Offset(w * 0.45f, h * 0.2f)) {
            drawOval(
                Brush.radialGradient(listOf(Color.White.copy(alpha = 0.22f), Color(0xFFB8C4FF).copy(alpha = 0.08f), Color.Transparent), center = Offset(w * 0.45f, h * 0.2f), radius = w * 0.5f),
                topLeft = Offset(-w * 0.05f, h * 0.08f), size = Size(w * 1.0f, h * 0.24f),
            )
        }
    }
    // 太陽・夕日
    when (scene.timeOfDay) {
        TimeOfDay.MORNING -> drawSun(Offset(w * 0.18f, h * 0.37f), h * 0.07f, Color(0xFFFFD27A))
        TimeOfDay.DAY -> drawSun(Offset(w * 0.85f, h * 0.14f), h * 0.06f, Color(0xFFFFF3B0))
        TimeOfDay.EVENING -> drawSun(Offset(w * 0.8f, h * 0.43f), h * 0.09f, Color(0xFFFF9A5A))
        TimeOfDay.NIGHT -> Unit
    }
    // 知恵の楽園の虹（夜以外）
    if (st >= 10 && !scene.night) {
        val c = Offset(w * GREAT_TREE_X, h * 0.62f)
        RainbowColors.forEachIndexed { i, col ->
            val r = h * (0.62f - i * 0.025f)
            drawArc(col.copy(alpha = 0.28f), 180f, 180f, false, Offset(c.x - r * 1.25f, c.y - r), Size(r * 2.5f, r * 2f), style = Stroke(h * 0.022f))
        }
    }

}

/** 地上の景色（丘・地面・植物・建物）と時間帯の色調 */
fun DrawScope.drawForestLand(scene: ForestScene) {
    val pal = Palette(scene)
    val w = size.width
    val h = size.height
    val st = scene.stage

    // 丘
    val far = Path().apply {
        moveTo(0f, h * 0.52f)
        cubicTo(w * 0.15f, h * 0.37f, w * 0.3f, h * 0.41f, w * 0.42f, h * 0.47f)
        cubicTo(w * 0.55f, h * 0.38f, w * 0.75f, h * 0.35f, w, h * 0.46f)
        lineTo(w, h * 0.64f); lineTo(0f, h * 0.64f); close()
    }
    drawPath(far, pal.hillFar)
    val near = Path().apply {
        moveTo(0f, h * 0.56f)
        cubicTo(w * 0.2f, h * 0.47f, w * 0.4f, h * 0.51f, w * 0.6f, h * 0.555f)
        cubicTo(w * 0.75f, h * 0.505f, w * 0.9f, h * 0.495f, w, h * 0.535f)
        lineTo(w, h * 0.66f); lineTo(0f, h * 0.66f); close()
    }
    drawPath(near, pal.hillNear)
    if (scene.season == Season.SPRING) {
        // 丘に咲く桜
        listOf(0.08f to 0.5f, 0.33f to 0.47f, 0.68f to 0.43f, 0.9f to 0.47f).forEach { (x, y) ->
            drawCircle(Color(0xFFF8C3D3), h * 0.035f, Offset(w * x, h * y))
            drawCircle(Color(0xFFF2A7BF), h * 0.022f, Offset(w * x + h * 0.02f, h * y + h * 0.008f))
        }
    }

    // 地面
    val ground = Path().apply {
        moveTo(0f, h * 0.6f)
        quadraticTo(w * 0.5f, h * 0.55f, w, h * 0.6f)
        lineTo(w, h); lineTo(0f, h); close()
    }
    drawPath(ground, Brush.verticalGradient(listOf(pal.groundTop, pal.groundBottom), startY = h * 0.56f, endY = h))

    // Lv.5〜 奥の木々
    if (st >= 5) BACK_TREES.forEach { t -> drawRoundTree(Offset(w * t.x, h * t.y), h * t.s, pal, scene.season) }
    // Lv.9〜 大樹（Lv.10 は黄金の大樹）
    if (st >= 9) drawGreatTree(Offset(w * GREAT_TREE_X, h * 0.615f), h * 0.46f, golden = st >= 10, pal = pal, season = scene.season)
    // Lv.9〜 クリスタル
    if (st >= 9) drawCrystal(Offset(w * 0.31f, h * 0.635f), h * 0.1f)
    // 記念：伝説の石碑
    if (scene.has("streak_monument")) drawMonument(Offset(w * 0.94f, h * 0.645f), h * 0.13f)
    // Lv.4〜 小道
    if (st >= 4) {
        val path = Path().apply {
            moveTo(w * 0.40f, h)
            cubicTo(w * 0.44f, h * 0.82f, w * 0.6f, h * 0.73f, w * 0.535f, h * 0.6f)
            lineTo(w * 0.56f, h * 0.6f)
            cubicTo(w * 0.665f, h * 0.73f, w * 0.565f, h * 0.84f, w * 0.63f, h)
            close()
        }
        drawPath(path, if (scene.season == Season.WINTER) Color(0xFFE9E4D8) else PathColor)
        drawPath(path, PathEdge, style = Stroke(h * 0.006f))
    }
    // Lv.6〜 小川と橋
    if (st >= 6) {
        val top = Path().apply {
            moveTo(0f, h * 0.655f)
            cubicTo(w * 0.25f, h * 0.632f, w * 0.45f, h * 0.692f, w * 0.7f, h * 0.657f)
            cubicTo(w * 0.85f, h * 0.636f, w * 0.95f, h * 0.66f, w, h * 0.652f)
            lineTo(w, h * 0.69f)
            cubicTo(w * 0.95f, h * 0.7f, w * 0.85f, h * 0.676f, w * 0.7f, h * 0.697f)
            cubicTo(w * 0.45f, h * 0.73f, w * 0.25f, h * 0.676f, 0f, h * 0.697f)
            close()
        }
        val frozen = scene.season == Season.WINTER
        drawPath(top, if (frozen) Ice else Water)
        drawPath(top, (if (frozen) Color.White else WaterLight).copy(alpha = 0.8f), style = Stroke(h * 0.006f))
        drawBridge(Offset(w * BRIDGE_X, h * 0.69f), max(w * 0.095f, h * 0.2f), h * 0.06f)
    }
    // Lv.7〜 池
    if (st >= 7) drawPond(Offset(w * POND.x, h * POND.y), w * 0.095f, h * 0.055f, frozen = scene.season == Season.WINTER)
    // Lv.4〜 若木と看板
    if (st >= 4) {
        SAPLINGS.forEach { s -> drawSapling(Offset(w * s.x, h * s.y), h * s.s, pal, scene.season) }
        drawSignpost(Offset(w * 0.415f, h * 0.8f), h * 0.12f)
    }
    // 記念：木製のベンチ
    if (scene.has("streak_bench")) drawBench(Offset(w * 0.12f, h * 0.68f), h * 0.09f)
    // Lv.5〜 切り株ときのこ
    if (st >= 5) {
        drawStump(Offset(w * 0.2f, h * 0.725f), h * 0.07f)
        drawMushroom(Offset(w * 0.255f, h * 0.74f), h * 0.05f)
        drawMushroom(Offset(w * 0.278f, h * 0.75f), h * 0.035f)
    }
    // 記念：金色のランタン（本体。光は動くレイヤー）
    if (scene.has("streak_lantern")) drawLantern(Offset(w * 0.035f, h * 0.8f), h * 0.15f, golden = true)
    // Lv.1〜 小石
    PEBBLES.forEach { p -> drawPebbles(Offset(w * p.x, h * p.y), h * 0.05f) }
    // Lv.2〜 芽
    if (st >= 2) SPROUTS.forEach { p -> drawSprout(Offset(w * p.x, h * p.y), h * 0.06f, pal) }
    // Lv.3〜 草花
    if (st >= 3) FLOWERS.forEach { p -> drawFlower(Offset(w * p.x, h * p.y), h * 0.07f, FLOWER_COLORS[p.s.toInt()]) }
    // 記念：小さな花・四つ葉のクローバー
    if (scene.has("streak_flower")) drawFlower(Offset(w * 0.16f, h * 0.8f), h * 0.1f, Color(0xFFFF6FA5), special = true)
    if (scene.has("streak_clover")) drawClover(Offset(w * 0.935f, h * 0.905f), h * 0.07f)
    // Lv.8〜 ランタン（本体）
    if (st >= 8) LANTERNS.forEach { l -> drawLantern(Offset(w * l.x, h * l.y), h * l.s, golden = false) }
    // 記念：永遠の炎（台座）
    if (scene.has("streak_eternal_flame")) drawBrazier(Offset(w * 0.25f, h * 0.985f), h * 0.07f)
    // 季節
    when (scene.season) {
        Season.SUMMER -> {
            drawSunflower(Offset(w * 0.02f, h * 0.72f), h * 0.17f)
            drawSunflower(Offset(w * 0.065f, h * 0.705f), h * 0.13f)
        }
        Season.WINTER -> drawSnowman(Offset(w * 0.69f, h * 0.955f), h * 0.14f)
        else -> Unit
    }

    // 時間帯の色調
    when (scene.timeOfDay) {
        TimeOfDay.MORNING -> drawRect(Color(0xFFFFC8A0).copy(alpha = 0.08f))
        TimeOfDay.EVENING -> drawRect(Color(0xFFFF8A4C).copy(alpha = 0.14f))
        TimeOfDay.NIGHT -> drawRect(Color(0xFF0B1636).copy(alpha = 0.42f))
        TimeOfDay.DAY -> Unit
    }
    if (scene.night) drawMoon(Offset(w * 0.84f, h * 0.15f), h * 0.055f, pal.skyTop)
}

// ---------- 動くレイヤー ----------

/**
 * 森の動く部分。t は秒（0..60 でループ）。
 * 雲・星・蝶・水の流れ・蛍・ランタンの光・花びら/落ち葉/雪など。
 */
fun DrawScope.drawForestAmbient(scene: ForestScene, t: Float) {
    drawForestSkyAmbient(scene, t)
    drawForestGroundAmbient(scene, t)
}

/** 空の動き（雲・星・流れ星）。地上の景色より奥に描く */
fun DrawScope.drawForestSkyAmbient(scene: ForestScene, t: Float) {
    val w = size.width
    val h = size.height
    val st = scene.stage
    val night = scene.night

    // 雲（夜以外）
    if (!night) {
        val cloud = if (scene.timeOfDay == TimeOfDay.EVENING) Color(0xFFFFD9C7) else Color.White
        listOf(Triple(0.1f, 0.12f, 1), Triple(0.55f, 0.2f, 2), Triple(0.8f, 0.07f, 1)).forEach { (x0, y, k) ->
            val x = ((x0 + t / FOREST_LOOP_SECONDS * k / 1f) % 1.3f) - 0.15f
            drawCloud(Offset(w * x, h * y), h * 0.05f, cloud.copy(alpha = 0.85f))
        }
    }
    // 星（夜）
    if (night) {
        val rnd = Random(7)
        val count = if (st >= 9) 46 else 26
        repeat(count) { i ->
            val x = rnd.nextFloat()
            val y = rnd.nextFloat() * 0.45f
            val period = listOf(3f, 4f, 5f, 6f)[i % 4]
            val a = 0.6f + 0.4f * (0.5f + 0.5f * wave(t, period, i * 1.3f))
            val r = h * (0.005f + rnd.nextFloat() * 0.005f)
            if (i % 7 == 0) drawSparkle(Offset(w * x, h * y), r * 2.4f, Color.White.copy(alpha = a))
            else drawCircle(Color.White.copy(alpha = a), r, Offset(w * x, h * y))
        }
        // 流れ星（星降る森）
        if (st >= 9) {
            val p = (t % 10f) / 1.2f
            if (p < 1f) {
                val start = Offset(w * (0.2f + (t / 10f).toInt() % 3 * 0.2f), h * 0.06f)
                val head = start + Offset(w * 0.18f * p, h * 0.12f * p)
                drawLine(
                    Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 1f - p)), start = start + Offset(w * 0.18f * max(0f, p - 0.35f), h * 0.12f * max(0f, p - 0.35f)), end = head),
                    start = start + Offset(w * 0.18f * max(0f, p - 0.35f), h * 0.12f * max(0f, p - 0.35f)), end = head,
                    strokeWidth = h * 0.006f, cap = StrokeCap.Round,
                )
            }
        }
    }
}

/** 地上の動き（草・水・生き物・光・舞うもの） */
fun DrawScope.drawForestGroundAmbient(scene: ForestScene, t: Float) {
    val w = size.width
    val h = size.height
    val st = scene.stage
    val night = scene.night

    // 朝露
    if (scene.timeOfDay == TimeOfDay.MORNING) {
        GRASS.forEachIndexed { i, g ->
            val a = 0.5f + 0.5f * wave(t, 3f, i * 0.9f)
            drawSparkle(Offset(w * g.x + h * 0.015f, h * g.y - h * 0.035f), h * 0.012f * (0.6f + a), Color.White.copy(alpha = 0.35f + 0.6f * a))
        }
    }
    // 草（風にそよぐ）
    val grass = Palette(scene).canopyLight
    GRASS.forEachIndexed { i, g ->
        val sway = wave(t, 4f, g.x * 9f) * 7f + wave(t, 2.5f, i.toFloat()) * 2f
        drawGrassTuft(Offset(w * g.x, h * g.y), h * 0.045f, sway, if (scene.season == Season.WINTER) Color(0xFF9DB8A5) else grass)
    }
    // Lv.6〜 小川の流れ
    if (st >= 6 && scene.season != Season.WINTER) {
        repeat(9) { i ->
            val xf = ((i / 9f) + t / FOREST_LOOP_SECONDS * 4f) % 1f
            if (xf in 0.5f..0.635f) return@repeat
            val y = h * streamY(xf)
            drawLine(Color.White.copy(alpha = 0.7f), Offset(w * xf, y), Offset(w * xf + h * 0.04f, y + h * 0.002f), strokeWidth = h * 0.006f, cap = StrokeCap.Round)
        }
    }
    // Lv.7〜 池の波紋・うさぎ
    if (st >= 7) {
        if (scene.season != Season.WINTER) {
            listOf(0f, 2f).forEach { off ->
                val p = ((t + off) % 4f) / 4f
                val c = Offset(w * (POND.x + 0.02f), h * (POND.y + 0.005f))
                drawOval(Color.White.copy(alpha = 0.6f * (1f - p)), Offset(c.x - h * 0.08f * p, c.y - h * 0.025f * p), Size(h * 0.16f * p, h * 0.05f * p), style = Stroke(h * 0.004f))
            }
        }
        val hop = (t % 6f).let { if (it < 0.6f) -abs(sin(it / 0.6f * PI.toFloat())) * h * 0.04f else 0f }
        val ear = if ((t % 3f) in 1.2f..1.5f) 1f else 0f
        drawRabbit(Offset(w * RABBIT.x, h * RABBIT.y + hop), h * 0.1f, ear)
    }
    // Lv.6〜 小鳥（Lv.5 の木にとまる）
    if (st >= 6) {
        val hop = (t % 6f).let { if (it < 1.5f) -abs(sin(it / 0.75f * PI.toFloat())) * h * 0.015f else 0f }
        drawBird(Offset(w * BIRD_TREE.x - h * 0.02f, h * BIRD_TREE.y - h * BIRD_TREE.s * 1.02f + hop), h * 0.05f, sing = (t % 6f) in 2f..3.5f)
    }
    // Lv.3〜 蝶
    if (st >= 3) {
        listOf(Triple(0.28f, 0.74f, 0f), Triple(0.72f, 0.8f, 2.1f)).forEachIndexed { i, (cx, cy, ph) ->
            val p = Offset(w * cx + w * 0.07f * wave(t, 20f, ph), h * cy + h * 0.06f * wave(t, 12f, ph * 1.7f))
            val flap = abs(wave(t, 0.4f, ph))
            drawButterfly(p, h * 0.045f, flap, if (i == 0) Color(0xFFFFB0CF) else Color(0xFFFFE07A))
        }
    }
    // 記念：虹色の蝶
    if (scene.has("streak_rainbow_butterfly")) {
        val p = Offset(w * 0.5f + w * 0.2f * wave(t, 30f, 0.5f), h * 0.55f + h * 0.1f * wave(t, 15f, 1.1f))
        drawButterfly(p, h * 0.06f, abs(wave(t, 0.5f)), Color(0xFFFF8FB1), rainbow = true)
    }
    // Lv.8〜 ランタンの光と蛍
    val glowBoost = when (scene.timeOfDay) { TimeOfDay.NIGHT -> 1f; TimeOfDay.EVENING -> 0.75f; else -> 0.35f }
    if (st >= 8) {
        LANTERNS.forEachIndexed { i, l ->
            val pulse = 0.85f + 0.15f * wave(t, 2f, i.toFloat())
            drawLanternGlow(Offset(w * l.x, h * l.y - h * l.s * 0.62f), h * l.s * 0.9f * pulse, glowBoost)
        }
        val rnd = Random(11)
        val n = if (night) 14 else 6
        repeat(n) { i ->
            val bx = rnd.nextFloat()
            val by = 0.58f + rnd.nextFloat() * 0.35f
            val p = Offset(w * bx + w * 0.03f * wave(t, 10f, i * 1.1f), h * by + h * 0.03f * wave(t, 6f, i * 0.7f))
            val a = (0.5f + 0.5f * wave(t, 2f, i * 1.9f)) * (if (night) 1f else 0.55f)
            drawCircle(Color(0xFFE8FF8A).copy(alpha = 0.25f * a), h * 0.018f, p)
            drawCircle(Color(0xFFF4FFB8).copy(alpha = a), h * 0.006f, p)
        }
    }
    if (scene.has("streak_lantern")) {
        drawLanternGlow(Offset(w * 0.035f, h * 0.8f - h * 0.15f * 0.62f), h * 0.15f * (0.95f + 0.1f * wave(t, 3f)), max(glowBoost, 0.6f), Gold)
    }
    // Lv.9〜 クリスタルのきらめき・大樹の光
    if (st >= 9) {
        val a = 0.5f + 0.5f * wave(t, 2.5f)
        drawSparkle(Offset(w * 0.31f + h * 0.02f, h * 0.635f - h * 0.08f), h * 0.02f * (0.6f + a), Color.White.copy(alpha = 0.4f + 0.6f * a))
        drawCircle(Color(0xFF8FD8FF).copy(alpha = 0.18f * (0.6f + a) * (if (night) 1.5f else 1f)), h * 0.07f, Offset(w * 0.31f, h * 0.6f))
        val treeTop = Offset(w * GREAT_TREE_X, h * 0.615f - h * 0.46f * 0.72f)
        repeat(6) { i ->
            val ang = i / 6f * TWO_PI + t / 15f * TWO_PI
            val p = treeTop + Offset(cos(ang) * h * 0.2f, sin(ang) * h * 0.12f)
            val tw = 0.5f + 0.5f * wave(t, 3f, i * 1.4f)
            drawSparkle(p, h * 0.014f * (0.5f + tw), (if (st >= 10) GoldLight else Color.White).copy(alpha = 0.3f + 0.6f * tw))
        }
    }
    // Lv.10 黄金の大樹の光
    if (st >= 10) {
        val c = Offset(w * GREAT_TREE_X, h * 0.615f - h * 0.46f * 0.72f)
        rotate(t / FOREST_LOOP_SECONDS * 360f, pivot = c) {
            repeat(8) { i ->
                val ang = i / 8f * TWO_PI
                val end = c + Offset(cos(ang) * h * 0.42f, sin(ang) * h * 0.42f)
                drawLine(
                    Brush.linearGradient(listOf(GoldLight.copy(alpha = 0.35f), Color.Transparent), start = c, end = end),
                    start = c, end = end, strokeWidth = h * 0.05f, cap = StrokeCap.Round,
                )
            }
        }
        repeat(8) { i ->
            val p = ((t / 6f) + i / 8f) % 1f
            val x = w * GREAT_TREE_X + h * 0.25f * sin(i * 2.1f) + h * 0.02f * wave(t, 3f, i.toFloat())
            val y = h * 0.6f - h * 0.45f * p
            drawCircle(RainbowColors[i % RainbowColors.size].copy(alpha = 0.8f * (1f - p)), h * 0.008f, Offset(x, y))
        }
    }
    // 記念：永遠の炎
    if (scene.has("streak_eternal_flame")) {
        drawEternalFlame(Offset(w * 0.25f, h * 0.985f - h * 0.07f * 0.55f), h * 0.07f, 0.5f + 0.5f * wave(t, 0.5f), glowBoost)
    }
    // 季節の舞うもの
    when (scene.season) {
        Season.SPRING -> drawFalling(t, 14, 2, Color(0xFFF9C6D6), h * 0.012f) { c, r, rot, col -> drawPetal(c, r, rot, col) }
        Season.AUTUMN -> drawFalling(t, 10, 2, Color(0xFFE38A3E), h * 0.016f) { c, r, rot, col -> drawLeaf(c, r, rot, col) }
        Season.WINTER -> drawFalling(t, 36, 3, Color.White, h * 0.008f) { c, r, _, col -> drawCircle(col.copy(alpha = 0.9f), r, c) }
        else -> Unit
    }
}

private fun DrawScope.drawFalling(
    t: Float, count: Int, speed: Int, color: Color, r: Float,
    draw: DrawScope.(Offset, Float, Float, Color) -> Unit,
) {
    val rnd = Random(23)
    repeat(count) { i ->
        val x0 = rnd.nextFloat()
        val y0 = rnd.nextFloat()
        val k = speed + (i % 2)
        val y = ((y0 + t / FOREST_LOOP_SECONDS * k) % 1.1f) - 0.05f
        val x = x0 + 0.03f * wave(t, 5f, i * 1.3f)
        val shade = if (i % 3 == 0) color.copy(red = min(1f, color.red * 1.05f), green = color.green * 0.85f) else color
        draw(Offset(size.width * x, size.height * y), r * (0.7f + rnd.nextFloat() * 0.6f), t * 40f + i * 37f, shade)
    }
}

// ---------- 部品 ----------

private fun DrawScope.drawSun(c: Offset, r: Float, color: Color) {
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.55f), Color.Transparent), center = c, radius = r * 2.6f), r * 2.6f, c)
    drawCircle(color, r, c)
}

private fun DrawScope.drawMoon(c: Offset, r: Float, sky: Color) {
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF6D6).copy(alpha = 0.35f), Color.Transparent), center = c, radius = r * 3f), r * 3f, c)
    drawCircle(Color(0xFFFFF6D6), r, c)
    drawCircle(sky, r * 0.86f, c + Offset(r * 0.45f, -r * 0.25f))
}

private fun DrawScope.drawCloud(c: Offset, r: Float, color: Color) {
    drawCircle(color, r, c)
    drawCircle(color, r * 0.8f, c + Offset(-r * 1.0f, r * 0.25f))
    drawCircle(color, r * 0.9f, c + Offset(r * 1.05f, r * 0.2f))
    drawRoundRect(color, topLeft = Offset(c.x - r * 1.7f, c.y + r * 0.1f), size = Size(r * 3.5f, r * 0.9f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r * 0.45f))
}

private fun DrawScope.drawPebbles(c: Offset, s: Float) {
    drawOval(StoneDark, Offset(c.x - s * 0.5f, c.y - s * 0.32f), Size(s * 0.62f, s * 0.36f))
    drawOval(Stone, Offset(c.x - s * 0.5f, c.y - s * 0.36f), Size(s * 0.6f, s * 0.32f))
    drawOval(StoneDark, Offset(c.x + s * 0.08f, c.y - s * 0.2f), Size(s * 0.42f, s * 0.24f))
    drawOval(Color(0xFFC2C4C8), Offset(c.x + s * 0.08f, c.y - s * 0.23f), Size(s * 0.4f, s * 0.2f))
}

private fun DrawScope.drawSprout(c: Offset, s: Float, pal: Palette) {
    drawLine(Color(0xFF5E9E45), c, c + Offset(0f, -s * 0.6f), strokeWidth = s * 0.09f, cap = StrokeCap.Round)
    val leaf = Color(0xFF7CC95A)
    val l = Path().apply {
        moveTo(c.x, c.y - s * 0.55f)
        quadraticTo(c.x - s * 0.5f, c.y - s * 0.95f, c.x - s * 0.55f, c.y - s * 0.55f)
        quadraticTo(c.x - s * 0.25f, c.y - s * 0.45f, c.x, c.y - s * 0.55f)
    }
    val r = Path().apply {
        moveTo(c.x, c.y - s * 0.55f)
        quadraticTo(c.x + s * 0.5f, c.y - s * 1.0f, c.x + s * 0.6f, c.y - s * 0.62f)
        quadraticTo(c.x + s * 0.3f, c.y - s * 0.45f, c.x, c.y - s * 0.55f)
    }
    drawPath(l, leaf)
    drawPath(r, pal.canopyLight)
}

private fun DrawScope.drawFlower(c: Offset, s: Float, petal: Color, special: Boolean = false) {
    drawLine(Color(0xFF5E9E45), c, c + Offset(0f, -s * 0.7f), strokeWidth = s * 0.08f, cap = StrokeCap.Round)
    drawOval(Color(0xFF6DB352), Offset(c.x, c.y - s * 0.4f), Size(s * 0.32f, s * 0.14f))
    val head = c + Offset(0f, -s * 0.78f)
    val pr = s * (if (special) 0.2f else 0.16f)
    val n = if (special) 6 else 5
    repeat(n) { i ->
        val a = i / n.toFloat() * TWO_PI
        drawCircle(petal, pr, head + Offset(cos(a) * pr * 1.15f, sin(a) * pr * 1.15f))
    }
    drawCircle(if (special) Color(0xFFFFE45C) else Color(0xFFFFC23D), pr * 0.85f, head)
    if (special) drawSparkle(head + Offset(s * 0.35f, -s * 0.3f), s * 0.12f, Color.White)
}

private fun DrawScope.drawGrassTuft(c: Offset, s: Float, sway: Float, color: Color) {
    rotate(sway, pivot = c) {
        listOf(-0.35f to -12f, 0f to 0f, 0.35f to 12f).forEach { (dx, ang) ->
            val p = Path().apply {
                moveTo(c.x + dx * s * 0.6f - s * 0.08f, c.y)
                quadraticTo(c.x + dx * s + sin(ang / 57f) * s * 0.3f, c.y - s * 0.6f, c.x + dx * s * 1.4f, c.y - s * (if (dx == 0f) 1.05f else 0.8f))
                quadraticTo(c.x + dx * s * 0.8f, c.y - s * 0.4f, c.x + dx * s * 0.6f + s * 0.08f, c.y)
                close()
            }
            drawPath(p, color)
        }
    }
}

private fun DrawScope.drawRoundTree(c: Offset, s: Float, pal: Palette, season: Season?) {
    drawRect(Trunk, Offset(c.x - s * 0.08f, c.y - s * 0.45f), Size(s * 0.16f, s * 0.45f))
    drawCircle(pal.canopyDark, s * 0.36f, c + Offset(-s * 0.18f, -s * 0.55f))
    drawCircle(pal.canopyDark, s * 0.36f, c + Offset(s * 0.2f, -s * 0.55f))
    drawCircle(pal.canopy, s * 0.42f, c + Offset(0f, -s * 0.72f))
    drawCircle(pal.canopyLight, s * 0.16f, c + Offset(-s * 0.12f, -s * 0.84f))
    when (season) {
        Season.SPRING -> listOf(-0.25f to -0.7f, 0.1f to -0.95f, 0.25f to -0.6f, -0.05f to -0.55f, 0.3f to -0.82f, -0.3f to -0.5f).forEach { (dx, dy) ->
            drawCircle(Color(0xFFF7B8CB), s * 0.07f, c + Offset(dx * s, dy * s))
        }
        Season.WINTER -> {
            drawArc(Color.White, 190f, 160f, true, Offset(c.x - s * 0.38f, c.y - s * 1.12f), Size(s * 0.76f, s * 0.4f))
            drawCircle(Color.White, s * 0.1f, c + Offset(-s * 0.32f, -s * 0.58f))
            drawCircle(Color.White, s * 0.1f, c + Offset(s * 0.36f, -s * 0.6f))
        }
        else -> Unit
    }
}

private fun DrawScope.drawSapling(c: Offset, s: Float, pal: Palette, season: Season?) {
    drawLine(Trunk, c, c + Offset(0f, -s * 0.55f), strokeWidth = s * 0.08f, cap = StrokeCap.Round)
    drawLine(Trunk, c + Offset(0f, -s * 0.35f), c + Offset(s * 0.15f, -s * 0.5f), strokeWidth = s * 0.05f, cap = StrokeCap.Round)
    drawCircle(pal.canopy, s * 0.26f, c + Offset(0f, -s * 0.72f))
    drawCircle(pal.canopyLight, s * 0.17f, c + Offset(s * 0.17f, -s * 0.56f))
    drawCircle(pal.canopyLight, s * 0.08f, c + Offset(-s * 0.08f, -s * 0.8f))
    if (season == Season.SPRING) drawCircle(Color(0xFFF7B8CB), s * 0.06f, c + Offset(-s * 0.15f, -s * 0.65f))
    if (season == Season.WINTER) drawArc(Color.White, 190f, 160f, true, Offset(c.x - s * 0.24f, c.y - s * 1.0f), Size(s * 0.48f, s * 0.24f))
}

private fun DrawScope.drawSignpost(c: Offset, s: Float) {
    drawRect(WoodDark, Offset(c.x - s * 0.05f, c.y - s * 0.95f), Size(s * 0.1f, s * 0.95f))
    val board = Path().apply {
        moveTo(c.x - s * 0.42f, c.y - s * 0.92f)
        lineTo(c.x + s * 0.32f, c.y - s * 0.92f)
        lineTo(c.x + s * 0.48f, c.y - s * 0.76f)
        lineTo(c.x + s * 0.32f, c.y - s * 0.6f)
        lineTo(c.x - s * 0.42f, c.y - s * 0.6f)
        close()
    }
    drawPath(board, Wood)
    drawPath(board, WoodDark, style = Stroke(s * 0.03f))
    drawLine(WoodDark.copy(alpha = 0.7f), Offset(c.x - s * 0.3f, c.y - s * 0.8f), Offset(c.x + s * 0.25f, c.y - s * 0.8f), strokeWidth = s * 0.04f, cap = StrokeCap.Round)
    drawLine(WoodDark.copy(alpha = 0.5f), Offset(c.x - s * 0.3f, c.y - s * 0.71f), Offset(c.x + s * 0.1f, c.y - s * 0.71f), strokeWidth = s * 0.035f, cap = StrokeCap.Round)
}

private fun DrawScope.drawStump(c: Offset, s: Float) {
    drawRect(Trunk, Offset(c.x - s * 0.45f, c.y - s * 0.6f), Size(s * 0.9f, s * 0.6f))
    drawOval(TrunkDark, Offset(c.x - s * 0.55f, c.y - s * 0.12f), Size(s * 1.1f, s * 0.24f))
    drawOval(Color(0xFFD9A86C), Offset(c.x - s * 0.45f, c.y - s * 0.72f), Size(s * 0.9f, s * 0.26f))
    drawOval(Color(0xFFB98451), Offset(c.x - s * 0.28f, c.y - s * 0.66f), Size(s * 0.56f, s * 0.15f), style = Stroke(s * 0.04f))
}

private fun DrawScope.drawMushroom(c: Offset, s: Float) {
    drawRoundRect(Color(0xFFF5EBD7), Offset(c.x - s * 0.15f, c.y - s * 0.55f), Size(s * 0.3f, s * 0.55f), androidx.compose.ui.geometry.CornerRadius(s * 0.1f))
    drawArc(Color(0xFFE5483F), 180f, 180f, true, Offset(c.x - s * 0.5f, c.y - s * 0.95f), Size(s * 1.0f, s * 0.8f))
    drawCircle(Color.White, s * 0.08f, c + Offset(-s * 0.2f, -s * 0.72f))
    drawCircle(Color.White, s * 0.1f, c + Offset(s * 0.12f, -s * 0.8f))
    drawCircle(Color.White, s * 0.06f, c + Offset(s * 0.3f, -s * 0.62f))
}

private fun DrawScope.drawBridge(c: Offset, width: Float, height: Float) {
    // c は橋の下端中央
    val arch = Path().apply {
        moveTo(c.x - width / 2, c.y)
        quadraticTo(c.x, c.y - height * 1.6f, c.x + width / 2, c.y)
        lineTo(c.x + width / 2, c.y - height * 0.4f)
        quadraticTo(c.x, c.y - height * 2.0f, c.x - width / 2, c.y - height * 0.4f)
        close()
    }
    drawPath(arch, Wood)
    // 板の継ぎ目
    for (i in 1 until 7) {
        val f = i / 7f
        val x = c.x - width / 2 + width * f
        val yTop = c.y - height * 0.4f - height * 1.6f * 4 * f * (1 - f) * 0.5f
        drawLine(WoodDark.copy(alpha = 0.6f), Offset(x, yTop - height * 0.05f), Offset(x, yTop + height * 0.4f), strokeWidth = width * 0.012f)
    }
    // 手すり
    val rail = Path().apply {
        moveTo(c.x - width / 2, c.y - height * 0.95f)
        quadraticTo(c.x, c.y - height * 2.6f, c.x + width / 2, c.y - height * 0.95f)
    }
    drawPath(rail, WoodDark, style = Stroke(width * 0.025f, cap = StrokeCap.Round))
    listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { f ->
        val x = c.x - width / 2 + width * f
        val y = c.y - height * 0.4f - height * 1.6f * 4 * f * (1 - f) * 0.5f
        drawLine(WoodDark, Offset(x, y), Offset(x, y - height * 0.6f), strokeWidth = width * 0.02f)
    }
}

private fun DrawScope.drawPond(c: Offset, rx: Float, ry: Float, frozen: Boolean) {
    drawOval(Color(0xFF9E8F72), Offset(c.x - rx * 1.06f, c.y - ry * 1.12f), Size(rx * 2.12f, ry * 2.24f))
    drawOval(if (frozen) Ice else Water, Offset(c.x - rx, c.y - ry), Size(rx * 2, ry * 2))
    drawOval(Color.White.copy(alpha = 0.35f), Offset(c.x - rx * 0.6f, c.y - ry * 0.7f), Size(rx * 0.7f, ry * 0.35f))
    if (!frozen) {
        listOf(Offset(-0.45f, 0.2f), Offset(0.4f, -0.1f)).forEach { o ->
            val p = c + Offset(o.x * rx, o.y * ry)
            drawArc(Color(0xFF5FAE5A), 30f, 300f, true, Offset(p.x - ry * 0.35f, p.y - ry * 0.2f), Size(ry * 0.7f, ry * 0.4f))
        }
        drawCircle(Color(0xFFFFB3CF), ry * 0.12f, c + Offset(-0.45f * rx + ry * 0.1f, 0.2f * ry - ry * 0.05f))
    }
}

private fun DrawScope.drawRabbit(c: Offset, s: Float, ear: Float) {
    val body = Color(0xFFF7F3EE)
    val shade = Color(0xFFE3DCD2)
    drawOval(Color.Black.copy(alpha = 0.08f), Offset(c.x - s * 0.4f, c.y - s * 0.06f), Size(s * 0.8f, s * 0.12f))
    drawOval(body, Offset(c.x - s * 0.38f, c.y - s * 0.5f), Size(s * 0.62f, s * 0.5f))
    drawCircle(Color.White, s * 0.1f, c + Offset(-s * 0.38f, -s * 0.24f))
    val head = c + Offset(s * 0.22f, -s * 0.52f)
    // 耳（ear=1 でぴくっと傾く）
    rotate(-8f - ear * 18f, pivot = head + Offset(-s * 0.06f, -s * 0.1f)) {
        drawOval(body, Offset(head.x - s * 0.14f, head.y - s * 0.55f), Size(s * 0.12f, s * 0.42f))
        drawOval(Color(0xFFFFC6D3), Offset(head.x - s * 0.115f, head.y - s * 0.5f), Size(s * 0.06f, s * 0.3f))
    }
    rotate(10f, pivot = head + Offset(s * 0.04f, -s * 0.1f)) {
        drawOval(shade, Offset(head.x + s * 0.0f, head.y - s * 0.52f), Size(s * 0.12f, s * 0.4f))
    }
    drawCircle(body, s * 0.2f, head)
    drawCircle(Color(0xFF4A2C12), s * 0.03f, head + Offset(s * 0.08f, -s * 0.03f))
    drawCircle(Color(0xFFFF9BB0), s * 0.025f, head + Offset(s * 0.18f, s * 0.04f))
}

private fun DrawScope.drawBird(c: Offset, s: Float, sing: Boolean) {
    val body = Color(0xFF6FB7E9)
    drawOval(body, Offset(c.x - s * 0.5f, c.y - s * 0.55f), Size(s * 0.9f, s * 0.6f))
    drawCircle(body, s * 0.28f, c + Offset(s * 0.32f, -s * 0.6f))
    drawOval(Color(0xFFFFF1D6), Offset(c.x - s * 0.1f, c.y - s * 0.35f), Size(s * 0.45f, s * 0.3f))
    drawOval(Color(0xFF4F95C8), Offset(c.x - s * 0.45f, c.y - s * 0.5f), Size(s * 0.5f, s * 0.28f))
    val beak = Path().apply {
        moveTo(c.x + s * 0.56f, c.y - s * 0.66f)
        lineTo(c.x + s * 0.8f, c.y - (if (sing) s * 0.7f else s * 0.6f))
        lineTo(c.x + s * 0.56f, c.y - s * 0.54f)
        close()
    }
    drawPath(beak, Color(0xFFFFB24D))
    drawCircle(Color(0xFF2B2B2B), s * 0.05f, c + Offset(s * 0.38f, -s * 0.66f))
    if (sing) {
        drawSparkle(c + Offset(s * 1.0f, -s * 1.0f), s * 0.15f, Color.White)
        drawCircle(Color.White.copy(alpha = 0.9f), s * 0.06f, c + Offset(s * 1.2f, -s * 0.75f))
    }
}

private fun DrawScope.drawButterfly(c: Offset, s: Float, flap: Float, color: Color, rainbow: Boolean = false) {
    val wingW = s * (0.25f + 0.45f * flap)
    val brushA: Brush = if (rainbow) Brush.linearGradient(RainbowColors, start = c - Offset(s, s), end = c + Offset(s, s)) else androidx.compose.ui.graphics.SolidColor(color)
    drawOval(brushA, Offset(c.x - wingW, c.y - s * 0.55f), Size(wingW, s * 0.6f))
    drawOval(brushA, Offset(c.x, c.y - s * 0.55f), Size(wingW, s * 0.6f))
    drawOval(brushA, Offset(c.x - wingW * 0.8f, c.y - s * 0.05f), Size(wingW * 0.8f, s * 0.4f), alpha = 0.85f)
    drawOval(brushA, Offset(c.x, c.y - s * 0.05f), Size(wingW * 0.8f, s * 0.4f), alpha = 0.85f)
    drawLine(Color(0xFF4A2C12), c + Offset(0f, -s * 0.45f), c + Offset(0f, s * 0.3f), strokeWidth = s * 0.08f, cap = StrokeCap.Round)
    if (rainbow) drawSparkle(c + Offset(s * 0.7f, -s * 0.6f), s * 0.2f, Color.White)
}

internal fun DrawScope.drawLantern(c: Offset, s: Float, golden: Boolean) {
    val post = if (golden) Color(0xFFB8860B) else Color(0xFF5D4A3A)
    drawLine(post, c, c + Offset(0f, -s * 0.55f), strokeWidth = s * 0.07f)
    drawLine(post, c + Offset(-s * 0.15f, 0f), c + Offset(s * 0.15f, 0f), strokeWidth = s * 0.06f, cap = StrokeCap.Round)
    val body = if (golden) Gold else Color(0xFF6B5544)
    drawRoundRect(body, Offset(c.x - s * 0.17f, c.y - s * 0.82f), Size(s * 0.34f, s * 0.3f), androidx.compose.ui.geometry.CornerRadius(s * 0.05f))
    drawRoundRect(Color(0xFFFFE6A0), Offset(c.x - s * 0.12f, c.y - s * 0.78f), Size(s * 0.24f, s * 0.22f), androidx.compose.ui.geometry.CornerRadius(s * 0.04f))
    val roof = Path().apply {
        moveTo(c.x - s * 0.24f, c.y - s * 0.82f)
        lineTo(c.x, c.y - s * 0.98f)
        lineTo(c.x + s * 0.24f, c.y - s * 0.82f)
        close()
    }
    drawPath(roof, body)
    drawCircle(body, s * 0.04f, c + Offset(0f, -s * 1.0f))
}

internal fun DrawScope.drawLanternGlow(c: Offset, r: Float, strength: Float, color: Color = LanternGlow) {
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.55f * strength), color.copy(alpha = 0.15f * strength), Color.Transparent), center = c, radius = r), r, c)
}

private fun DrawScope.drawGreatTree(c: Offset, s: Float, golden: Boolean, pal: Palette, season: Season?) {
    val trunk = Path().apply {
        moveTo(c.x - s * 0.16f, c.y)
        quadraticTo(c.x - s * 0.08f, c.y - s * 0.3f, c.x - s * 0.07f, c.y - s * 0.55f)
        lineTo(c.x + s * 0.07f, c.y - s * 0.55f)
        quadraticTo(c.x + s * 0.08f, c.y - s * 0.3f, c.x + s * 0.18f, c.y)
        close()
    }
    drawPath(trunk, Trunk)
    drawLine(TrunkDark, c + Offset(s * 0.02f, -s * 0.05f), c + Offset(s * 0.01f, -s * 0.45f), strokeWidth = s * 0.02f)
    drawLine(Trunk, c + Offset(0f, -s * 0.45f), c + Offset(-s * 0.22f, -s * 0.62f), strokeWidth = s * 0.05f, cap = StrokeCap.Round)
    drawLine(Trunk, c + Offset(0f, -s * 0.45f), c + Offset(s * 0.24f, -s * 0.6f), strokeWidth = s * 0.05f, cap = StrokeCap.Round)
    val (base, dark, light) = if (golden) Triple(Color(0xFFF2C14E), Color(0xFFD99A2B), Color(0xFFFFE597)) else Triple(pal.canopy, pal.canopyDark, pal.canopyLight)
    if (golden) {
        val g = c + Offset(0f, -s * 0.72f)
        drawCircle(Brush.radialGradient(listOf(GoldLight.copy(alpha = 0.6f), Color.Transparent), center = g, radius = s * 0.6f), s * 0.6f, g)
    }
    listOf(Offset(-0.26f, -0.62f) to 0.22f, Offset(0.27f, -0.62f) to 0.22f, Offset(-0.15f, -0.82f) to 0.25f, Offset(0.16f, -0.84f) to 0.25f).forEach { (o, r) ->
        drawCircle(dark, s * r, c + Offset(o.x * s, o.y * s))
    }
    drawCircle(base, s * 0.3f, c + Offset(0f, -s * 0.9f))
    drawCircle(base, s * 0.2f, c + Offset(-s * 0.25f, -s * 0.72f))
    drawCircle(base, s * 0.2f, c + Offset(s * 0.26f, -s * 0.72f))
    drawCircle(light, s * 0.1f, c + Offset(-s * 0.1f, -s * 1.02f))
    drawCircle(light, s * 0.07f, c + Offset(s * 0.18f, -s * 0.86f))
    if (!golden && season == Season.SPRING) {
        listOf(-0.2f to -0.95f, 0.15f to -1.08f, 0.3f to -0.75f, -0.32f to -0.68f, 0f to -0.8f).forEach { (dx, dy) -> drawCircle(Color(0xFFF7B8CB), s * 0.045f, c + Offset(dx * s, dy * s)) }
    }
    if (season == Season.WINTER) drawArc(Color.White, 195f, 150f, true, Offset(c.x - s * 0.28f, c.y - s * 1.22f), Size(s * 0.56f, s * 0.26f))
}

private fun DrawScope.drawCrystal(c: Offset, s: Float) {
    fun shard(dx: Float, hgt: Float, wid: Float, col: Color) {
        val p = Path().apply {
            moveTo(c.x + dx - wid / 2, c.y)
            lineTo(c.x + dx - wid / 2, c.y - hgt * 0.7f)
            lineTo(c.x + dx, c.y - hgt)
            lineTo(c.x + dx + wid / 2, c.y - hgt * 0.7f)
            lineTo(c.x + dx + wid / 2, c.y)
            close()
        }
        drawPath(p, col)
        drawLine(Color.White.copy(alpha = 0.6f), Offset(c.x + dx, c.y - hgt), Offset(c.x + dx, c.y - hgt * 0.15f), strokeWidth = wid * 0.12f)
    }
    shard(-s * 0.28f, s * 0.6f, s * 0.24f, Color(0xFF7FC4F0))
    shard(s * 0.26f, s * 0.7f, s * 0.26f, Color(0xFF9B8CFF))
    shard(0f, s * 1.0f, s * 0.32f, Color(0xFF8FD8FF))
}

private fun DrawScope.drawClover(c: Offset, s: Float) {
    drawLine(Color(0xFF3E8A3A), c, c + Offset(s * 0.05f, -s * 0.55f), strokeWidth = s * 0.07f, cap = StrokeCap.Round)
    val center = c + Offset(s * 0.05f, -s * 0.7f)
    repeat(4) { i ->
        val a = i * PI.toFloat() / 2 + PI.toFloat() / 4
        val p = center + Offset(cos(a) * s * 0.17f, sin(a) * s * 0.17f)
        drawCircle(Color(0xFF4FB548), s * 0.16f, p)
    }
    drawCircle(Color(0xFF7DD86F), s * 0.06f, center)
    drawSparkle(center + Offset(s * 0.35f, -s * 0.3f), s * 0.12f, Color.White)
}

private fun DrawScope.drawBench(c: Offset, s: Float) {
    val w = s * 1.5f
    drawRect(WoodDark, Offset(c.x - w * 0.42f, c.y - s * 0.45f), Size(s * 0.08f, s * 0.45f))
    drawRect(WoodDark, Offset(c.x + w * 0.42f - s * 0.08f, c.y - s * 0.45f), Size(s * 0.08f, s * 0.45f))
    drawRoundRect(Wood, Offset(c.x - w / 2, c.y - s * 0.52f), Size(w, s * 0.12f), androidx.compose.ui.geometry.CornerRadius(s * 0.04f))
    drawRoundRect(Wood, Offset(c.x - w / 2, c.y - s * 0.95f), Size(w, s * 0.12f), androidx.compose.ui.geometry.CornerRadius(s * 0.04f))
    drawRoundRect(Wood, Offset(c.x - w / 2, c.y - s * 0.78f), Size(w, s * 0.1f), androidx.compose.ui.geometry.CornerRadius(s * 0.04f))
    drawRect(WoodDark, Offset(c.x - w * 0.4f, c.y - s * 0.95f), Size(s * 0.06f, s * 0.45f))
    drawRect(WoodDark, Offset(c.x + w * 0.4f - s * 0.06f, c.y - s * 0.95f), Size(s * 0.06f, s * 0.45f))
}

private fun DrawScope.drawMonument(c: Offset, s: Float) {
    drawRect(StoneDark, Offset(c.x - s * 0.42f, c.y - s * 0.15f), Size(s * 0.84f, s * 0.15f))
    val stone = Path().apply {
        moveTo(c.x - s * 0.3f, c.y - s * 0.15f)
        lineTo(c.x - s * 0.3f, c.y - s * 0.85f)
        quadraticTo(c.x, c.y - s * 1.05f, c.x + s * 0.3f, c.y - s * 0.85f)
        lineTo(c.x + s * 0.3f, c.y - s * 0.15f)
        close()
    }
    drawPath(stone, Stone)
    drawPath(stone, StoneDark, style = Stroke(s * 0.03f))
    // 刻まれた炎
    drawCircle(Gold.copy(alpha = 0.9f), s * 0.09f, c + Offset(0f, -s * 0.62f))
    drawLine(StoneDark, c + Offset(-s * 0.15f, -s * 0.42f), c + Offset(s * 0.15f, -s * 0.42f), strokeWidth = s * 0.03f, cap = StrokeCap.Round)
    drawLine(StoneDark, c + Offset(-s * 0.12f, -s * 0.32f), c + Offset(s * 0.12f, -s * 0.32f), strokeWidth = s * 0.03f, cap = StrokeCap.Round)
    drawSparkle(c + Offset(s * 0.3f, -s * 0.95f), s * 0.1f, Color.White)
}

private fun DrawScope.drawBrazier(c: Offset, s: Float) {
    drawRect(StoneDark, Offset(c.x - s * 0.12f, c.y - s * 0.4f), Size(s * 0.24f, s * 0.4f))
    drawArc(Stone, 0f, 180f, true, Offset(c.x - s * 0.4f, c.y - s * 0.75f), Size(s * 0.8f, s * 0.5f))
    drawRect(StoneDark, Offset(c.x - s * 0.45f, c.y - s * 0.55f), Size(s * 0.9f, s * 0.07f))
}

private fun DrawScope.drawEternalFlame(c: Offset, s: Float, flicker: Float, glow: Float) {
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFB24D).copy(alpha = 0.5f * max(glow, 0.5f)), Color.Transparent), center = c, radius = s * 1.6f), s * 1.6f, c)
    val hgt = s * (0.9f + 0.15f * flicker)
    val p = Path().apply {
        moveTo(c.x - s * 0.3f, c.y)
        quadraticTo(c.x - s * 0.35f, c.y - hgt * 0.5f, c.x + s * 0.05f * (flicker - 0.5f), c.y - hgt)
        quadraticTo(c.x + s * 0.35f, c.y - hgt * 0.5f, c.x + s * 0.3f, c.y)
        close()
    }
    drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFF6B9B), Color(0xFFFFB24D), Color(0xFFFFE45C)), startY = c.y - hgt, endY = c.y))
    drawOval(Color.White.copy(alpha = 0.8f), Offset(c.x - s * 0.08f, c.y - hgt * 0.45f), Size(s * 0.16f, hgt * 0.35f))
}

private fun DrawScope.drawSunflower(c: Offset, s: Float) {
    drawLine(Color(0xFF4E8F3A), c, c + Offset(0f, -s * 0.75f), strokeWidth = s * 0.06f)
    drawOval(Color(0xFF5FA845), Offset(c.x, c.y - s * 0.45f), Size(s * 0.25f, s * 0.1f))
    val head = c + Offset(0f, -s * 0.82f)
    repeat(12) { i ->
        val a = i / 12f * TWO_PI
        drawCircle(Color(0xFFFFD02E), s * 0.07f, head + Offset(cos(a) * s * 0.13f, sin(a) * s * 0.13f))
    }
    drawCircle(Color(0xFF7A4B1E), s * 0.1f, head)
}

private fun DrawScope.drawSnowman(c: Offset, s: Float) {
    drawCircle(Color.White, s * 0.3f, c + Offset(0f, -s * 0.3f))
    drawCircle(Color(0xFFDCE7EE), s * 0.3f, c + Offset(0f, -s * 0.3f), style = Stroke(s * 0.02f))
    drawCircle(Color.White, s * 0.2f, c + Offset(0f, -s * 0.72f))
    drawCircle(Color(0xFF333333), s * 0.025f, c + Offset(-s * 0.07f, -s * 0.76f))
    drawCircle(Color(0xFF333333), s * 0.025f, c + Offset(s * 0.07f, -s * 0.76f))
    drawLine(Color(0xFFFF8A3D), c + Offset(0f, -s * 0.7f), c + Offset(s * 0.14f, -s * 0.68f), strokeWidth = s * 0.04f, cap = StrokeCap.Round)
    drawRect(Color(0xFFE5483F), Offset(c.x - s * 0.2f, c.y - s * 0.58f), Size(s * 0.4f, s * 0.07f))
}

private fun DrawScope.drawPetal(c: Offset, r: Float, rot: Float, col: Color) {
    rotate(rot, pivot = c) { drawOval(col, Offset(c.x - r, c.y - r * 0.6f), Size(r * 2f, r * 1.2f)) }
}

private fun DrawScope.drawLeaf(c: Offset, r: Float, rot: Float, col: Color) {
    rotate(rot, pivot = c) {
        val p = Path().apply {
            moveTo(c.x - r, c.y)
            quadraticTo(c.x, c.y - r * 0.9f, c.x + r, c.y)
            quadraticTo(c.x, c.y + r * 0.9f, c.x - r, c.y)
            close()
        }
        drawPath(p, col)
    }
}

// ---------- 図鑑のアイコン ----------

/**
 * アイテムのアイコンを DrawScope の範囲に描く（図鑑・解放演出）。
 * @param silhouette 未解放のとき、この色の影として描く
 */
fun DrawScope.drawItemIcon(id: String, silhouette: Color? = null, t: Float = FOREST_STILL_T) {
    if (silhouette != null) {
        val paint = Paint().apply { colorFilter = ColorFilter.tint(silhouette, BlendMode.SrcIn) }
        drawIntoCanvas { canvas ->
            canvas.saveLayer(Rect(Offset.Zero, size), paint)
            drawItemIconContent(id, t)
            canvas.restore()
        }
    } else {
        drawItemIconContent(id, t)
    }
}

private fun DrawScope.drawItemIconContent(id: String, t: Float) {
    val w = size.width
    val h = size.height
    val s = min(w, h)
    val c = Offset(w / 2, h * 0.88f)
    val pal = Palette(ForestScene(stage = 10))
    when (id) {
        "pebble" -> drawPebbles(c + Offset(-s * 0.05f, 0f), s * 0.7f)
        "sprout" -> drawSprout(c, s * 0.75f, pal)
        "butterfly" -> drawButterfly(Offset(w / 2, h * 0.55f), s * 0.5f, 0.9f, Color(0xFFFFB0CF))
        "sapling" -> drawSapling(c, s * 0.8f, pal, null)
        "signpost" -> drawSignpost(c, s * 0.75f)
        "stump" -> drawStump(c, s * 0.6f)
        "mushroom" -> drawMushroom(c, s * 0.75f)
        "bridge" -> {
            drawRoundRect(Water, Offset(w * 0.04f, c.y - s * 0.14f), Size(w * 0.92f, s * 0.16f), androidx.compose.ui.geometry.CornerRadius(s * 0.08f))
            drawBridge(Offset(w / 2, c.y - s * 0.02f), s * 0.8f, s * 0.2f)
        }
        "bird" -> drawBird(Offset(w * 0.42f, h * 0.75f), s * 0.55f, sing = true)
        "rabbit" -> drawRabbit(Offset(w * 0.45f, c.y), s * 0.75f, 0f)
        "firefly" -> {
            drawLanternGlow(Offset(w / 2, c.y - s * 0.5f), s * 0.45f, 1f)
            drawLantern(c, s * 0.75f, golden = false)
            drawCircle(Color(0xFFF4FFB8), s * 0.03f, Offset(w * 0.2f, h * 0.3f))
            drawCircle(Color(0xFFF4FFB8), s * 0.025f, Offset(w * 0.8f, h * 0.45f))
        }
        "great_tree" -> drawGreatTree(c, s * 0.78f, golden = false, pal = pal, season = null)
        "crystal" -> drawCrystal(c, s * 0.75f)
        "golden_tree" -> drawGreatTree(c, s * 0.78f, golden = true, pal = pal, season = null)
        "streak_flower" -> drawFlower(c, s * 0.8f, Color(0xFFFF6FA5), special = true)
        "streak_clover" -> drawClover(c, s * 0.85f)
        "streak_bench" -> drawBench(c, s * 0.55f)
        "streak_lantern" -> {
            drawLanternGlow(Offset(w / 2, c.y - s * 0.5f), s * 0.45f, 1f, Gold)
            drawLantern(c, s * 0.75f, golden = true)
        }
        "streak_rainbow_butterfly" -> drawButterfly(Offset(w / 2, h * 0.55f), s * 0.55f, 0.9f, Color(0xFFFF8FB1), rainbow = true)
        "streak_monument" -> drawMonument(c, s * 0.8f)
        "streak_eternal_flame" -> {
            drawBrazier(c, s * 0.5f)
            drawEternalFlame(c + Offset(0f, -s * 0.5f * 0.55f), s * 0.5f, 0.5f + 0.5f * sin(t * 4f), 1f)
        }
        else -> drawSparkle(Offset(w / 2, h / 2), s * 0.3f, Color.Gray)
    }
}

/** 森の上でともしびを描く位置（幅・高さに対する割合、足元の中心） */
object ForestLayout {
    const val GROUND_Y = 0.955f
    /** ともしびの描画範囲の高さ（森の高さに対する割合） */
    const val MASCOT_HEIGHT = 0.34f
}

/** 静止画（ウィジェット・画像保存）用に、森の上にともしびを描く範囲を求める */
fun DrawScope.mascotRect(xFraction: Float): Rect {
    val side = size.height * ForestLayout.MASCOT_HEIGHT
    val bottom = size.height * ForestLayout.GROUND_Y + side * 0.03f
    val left = size.width * xFraction - side / 2
    return Rect(left, bottom - side, left + side, bottom)
}

/** 指定の範囲に平行移動して描く */
fun DrawScope.inRect(r: Rect, block: DrawScope.() -> Unit) {
    translate(r.left, r.top) {
        val w = size.width
        val h = size.height
        inset(0f, 0f, w - r.width, h - r.height) { block() }
    }
}
