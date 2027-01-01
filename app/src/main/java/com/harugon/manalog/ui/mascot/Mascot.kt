package com.harugon.manalog.ui.mascot

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.harugon.manalog.domain.logic.Bond
import com.harugon.manalog.domain.logic.Idleness
import com.harugon.manalog.domain.logic.MascotHabit
import com.harugon.manalog.domain.logic.MascotMood
import com.harugon.manalog.domain.logic.MascotReactions
import com.harugon.manalog.domain.logic.MascotTouch
import com.harugon.manalog.haptics.HapticScore
import com.harugon.manalog.ui.common.Haptics
import com.harugon.manalog.ui.common.rememberHaptics
import com.harugon.manalog.ui.common.rememberReducedMotion
import com.harugon.manalog.ui.theme.LocalAccentColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * 応援キャラクター「ともしび」。アプリアイコンの炎をもとにしたオリジナルキャラクター。
 * 息をする・まばたきする・よそ見をするほか、ときどき手をふったり、のびをしたりする（[TomoshibiMotion]）。
 * 描き直す間隔は動きの速さで変える（[Tempo]）。画面の外にスクロールしたときや、アプリが裏にあるときは止まる。
 *
 * @param celebrateKey 値が変わるたびに、跳んで一回転する
 * @param habit 続ける過ごし方（本を読む・お茶を飲むなど）
 * @param radiance 今日のがんばりで増える炎の輝き（0..1）
 * @param roam 自分で歩き回る範囲（ともしびの座標。0=その場にいる）
 * @param onLand 持ち上げられたあと、地面に落ちたとき
 * @param seat true のとき、この画面のともしびの居場所として扱う。画面を切り替えると、前の画面の居場所から移ってくる（[TravelLayer]）
 * @param guest 同じ画面の中で、案内のために出向いている居場所（[seat] と合わせて使う）。なくなると、もとの居場所へ跳んで戻る
 * @param point 指さす方向（右・上が正）。null のときは指ささない
 * @param pace しばらく画面にさわられないとき、どのくらいでまわりを眺めたり、うとうとしたりするか
 * @param speech 話しているひとこと。変わると口を動かす
 * @param animate false のときは静止画として描く（設定・アニメーション削減時）
 * @param calm true のときは、息とまばたきだけにする（集中しているときに気が散らないように）
 * @param walk 歩く速さと向き（-1=左, 1=右, 0=止まる）。描画のたびに読むので、変わっても再コンポーズしない
 * @param look 視線の向き（-1..1）
 * @param previewPose プレビュー・テスト用：姿勢を固定して描画する
 */
@Composable
fun Tomoshibi(
    mood: MascotMood,
    celebrateKey: Int,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    level: Int = 4,
    animate: Boolean = true,
    calm: Boolean = false,
    walk: () -> Float = { 0f },
    look: () -> Float = { 0f },
    habit: MascotHabit? = null,
    radiance: Float = 0f,
    roam: Float = 0f,
    speech: String? = null,
    onLand: () -> Unit = {},
    seat: Boolean = false,
    guest: Boolean = false,
    point: Offset? = null,
    pace: Idleness.Pace = Idleness.Pace.HOME,
    controller: TomoshibiController = rememberTomoshibiController(mood, level),
    previewPose: TomoshibiPose? = null,
) {
    val still = rememberReducedMotion() || !animate || previewPose != null
    val motion = controller.motion
    val sketch = remember { TomoshibiSketch() }
    var inView by remember { mutableStateOf(true) }
    val finger = LocalFinger.current
    val traveler = LocalTraveler.current.takeIf { seat && !still }
    val screen = LocalLifecycleOwner.current
    val place = remember(traveler, screen, controller) { traveler?.let { Seat(controller, screen, guest) } }
    val windowWidth = LocalWindowInfo.current.containerSize.width.toFloat()
    if (traveler != null && place != null) {
        DisposableEffect(traveler, place) { onDispose { traveler.leave(place) } }
        LaunchedEffect(traveler, place) { traveler.watch(place, screen.lifecycle, windowWidth) }
    }
    val currentWalk by rememberUpdatedState(walk)
    val currentLook by rememberUpdatedState(look)
    val currentRadiance by rememberUpdatedState(radiance)
    val currentLand by rememberUpdatedState(onLand)

    val bond = LocalTomoshibiDay.current?.bond ?: Bond.FRIEND
    LaunchedEffect(still, inView, mood, level, calm, habit, roam, point, pace, bond, if (still) radiance else 0f) {
        motion.mood = mood
        motion.level = level
        motion.calm = calm
        motion.habit = habit
        motion.roam = roam
        motion.bond = bond
        if (point != null) motion.point(point.x, point.y) else motion.unpoint()
        controller.brisk = false
        if (still || !motion.started) {
            controller.pose = TomoshibiPose.still(mood, level, habit = habit.takeIf { mood != MascotMood.SLEEPY }, radiance = currentRadiance)
                .let { if (point != null) it.pointing(point.x, point.y) else it }
        }
        if (still || !inView) return@LaunchedEffect
        var last = -1L
        while (true) {
            // 終わりのない動きなので、テストでは自動で止まるほうの関数を使う
            withInfiniteAnimationFrameNanos { now ->
                if (last < 0) last = now
                val elapsed = now - last
                if (elapsed >= controller.tempo(size.value, now).minNanos) {
                    motion.walk = currentWalk() + if (traveler != null && place != null) traveler.walkOf(place) else 0f
                    motion.look = currentLook()
                    motion.radiance = currentRadiance
                    motion.idleness = finger?.idleness(pace) ?: Idleness.AWAKE
                    controller.follow(finger)
                    val landings = motion.landings
                    motion.advance(elapsed / 1e9f)
                    controller.pose = motion.pose
                    // 弾んで2回つくので、強く落ちた1回目だけ知らせる
                    if (motion.landings != landings && motion.firstLanding) currentLand()
                    last = now
                }
            }
        }
    }
    LaunchedEffect(speech) {
        if (speech != null && !still) motion.talk(speech.length)
    }
    LaunchedEffect(celebrateKey) {
        if (celebrateKey != 0 && !still) motion.celebrate()
    }

    val measurer = rememberTextMeasurer()
    val zColor = MaterialTheme.colorScheme.onSurfaceVariant
    val zs = remember(measurer) {
        listOf(10, 13, 16).map { measurer.measure("z", TextStyle(fontSize = it.sp, fontWeight = FontWeight.Bold)) }
    }
    Canvas(
        modifier
            .size(size)
            // 更新の速さの希望は、専用のレイヤーがあるときだけ画面に伝わる
            .preferredFrameRate(if (controller.brisk) FrameRateCategory.High else FrameRateCategory.Default)
            .graphicsLayer()
            .onGloballyPositioned {
                inView = !it.boundsInWindow().isEmpty
                controller.origin = it.positionInWindow()
                controller.side = it.size.width.toFloat()
                if (traveler != null && place != null) {
                    place.inView = inView
                    if (!place.placed) {
                        place.placed = true
                        traveler.settle(place, windowWidth)
                    }
                }
            },
    ) {
        // 別の画面から移ってくるあいだは、TravelLayer が描く
        if (place?.empty == true) return@Canvas
        val shown = previewPose ?: controller.pose
        drawTomoshibi(shown, sketch) { t ->
            // 寝息：ゆらゆら昇りながら、ふわっと出てふわっと消える
            zs.forEachIndexed { i, z ->
                val p = (t + i * 0.33f) % 1f
                val x = 0.78f + p * 0.1f + 0.025f * sin(p * 9f)
                drawText(
                    z, color = zColor, alpha = shown.snooze * sin(p * PI.toFloat()),
                    topLeft = Offset(this.size.width * x, this.size.height * (0.3f - p * 0.3f)),
                )
            }
        }
    }
}

/** 紙吹雪（お祝い）。trigger が変わるたびに再生 */
@Composable
fun ConfettiOverlay(
    trigger: Int,
    modifier: Modifier = Modifier,
    /** プレビュー・テスト用：経過時間を固定して描画する */
    previewElapsedMillis: Long? = null,
) {
    val reduced = rememberReducedMotion()
    val colors = listOf(Color(0xFF7CC795), FlameOrange, FlameCore, Color(0xFFBFE6C6), Color(0xFFFF9A8B), Color(0xFF8CCBEB))
    fun spawn(seed: Int): List<Particle> {
        val rnd = Random(seed)
        return List(90) {
            Particle(
                x = 0.5f + (rnd.nextFloat() - 0.5f) * 0.2f,
                vx = (rnd.nextFloat() - 0.5f) * 1.4f,
                vy = -(0.9f + rnd.nextFloat() * 0.9f),
                rot = rnd.nextFloat() * 360f,
                vr = (rnd.nextFloat() - 0.5f) * 720f,
                color = colors[it % colors.size],
                w = 6f + rnd.nextFloat() * 6f,
                h = 3f + rnd.nextFloat() * 4f,
            )
        }
    }
    var particles by remember { mutableStateOf<List<Particle>>(emptyList()) }
    var elapsed by remember { mutableLongStateOf(0L) }
    if (previewElapsedMillis != null) {
        particles = remember(trigger) { spawn(trigger) }
        elapsed = previewElapsedMillis
    }
    LaunchedEffect(trigger) {
        if (trigger == 0 || reduced || previewElapsedMillis != null) return@LaunchedEffect
        particles = spawn(trigger)
        val start = androidx.compose.runtime.withFrameNanos { it }
        while (isActive) {
            val now = androidx.compose.runtime.withFrameNanos { it }
            elapsed = (now - start) / 1_000_000
            if (elapsed > 2600) break
        }
        particles = emptyList()
    }
    if (particles.isEmpty()) return
    Canvas(modifier.fillMaxSize().clearAndSetSemantics { }) {
        val sec = elapsed / 1000f
        val d = density
        particles.forEach { p ->
            val px = (p.x + p.vx * sec * 0.5f) * size.width
            val py = size.height * 0.28f + (p.vy * sec + 1.1f * sec * sec) * size.height * 0.5f
            val alpha = (1f - (sec - 1.8f).coerceAtLeast(0f) / 0.8f).coerceIn(0f, 1f)
            rotate(p.rot + p.vr * sec, pivot = Offset(px, py)) {
                drawRect(p.color.copy(alpha = alpha), Offset(px, py), Size(p.w * d, p.h * d))
            }
        }
    }
}

private data class Particle(
    val x: Float, val vx: Float, val vy: Float, val rot: Float, val vr: Float,
    val color: Color, val w: Float, val h: Float,
)

/** ふれられたときのひとことを表示しておく時間 */
private const val REACTION_MILLIS = 3_500L

/** ともしびとのふれあいの状態：続けてタップした回数と、ふれられたときのひとこと */
@Stable
internal class MascotChat(private val controller: TomoshibiController, private val haptics: Haptics) {
    /** ふれられたときのひとこと（null のときは、いつものひとこと） */
    var reaction by mutableStateOf<String?>(null)
        internal set
    internal var mood = MascotMood.IDLE
    internal var still = false
    internal var onTap: () -> Unit = {}
    private var combo = 0
    private var lastTapAt: Long? = null
    private var touches = Random.nextInt(100)

    fun tap() {
        // ハイタッチを待っているときは、どこにふれても手を合わせる
        if (!still && controller.motion.habit == MascotHabit.OFFER) {
            controller.motion.highFive(1f)
            return touch(MascotTouch.HIGH_FIVE)
        }
        val now = SystemClock.uptimeMillis()
        combo = MascotReactions.nextCombo(combo, lastTapAt, now)
        lastTapAt = now
        if (MascotReactions.shouldSpin(combo, mood)) {
            if (!still) controller.motion.celebrate()
            haptics.celebrate(still = still)
        } else {
            if (!still) if (combo >= MascotReactions.TICKLE_FROM) controller.motion.tickle() else controller.motion.poke()
            haptics.tap()
        }
        val line = MascotReactions.line(combo, mood)
        reaction = line
        if (line == null) onTap()
    }

    fun touch(kind: MascotTouch) {
        when (kind) {
            MascotTouch.PET -> haptics.play(HapticScore.PURR)
            MascotTouch.SQUISH, MascotTouch.LIFT -> haptics.tap()
            MascotTouch.LAND -> haptics.play(HapticScore.DROP)
            MascotTouch.ROLL -> haptics.play(HapticScore.ROLL)
            MascotTouch.HIGH_FIVE -> haptics.play(HapticScore.HIGH_FIVE)
        }
        reaction = MascotReactions.touched(kind, mood, touches++)
    }

    /** 画面にさわらずに、ともしびとふれあう操作（読み上げのメニューから選ぶ） */
    fun actions(): List<CustomAccessibilityAction> = if (still) emptyList() else listOf(
        CustomAccessibilityAction("なでる") {
            controller.motion.pet(0f, seconds = 2f)
            touch(MascotTouch.PET)
            true
        },
        CustomAccessibilityAction("ハイタッチする") {
            controller.motion.highFive(1f)
            touch(MascotTouch.HIGH_FIVE)
            true
        },
    )
}

@Composable
internal fun rememberMascotChat(controller: TomoshibiController, mood: MascotMood, animate: Boolean, onTap: () -> Unit): MascotChat {
    val haptics = rememberHaptics()
    val chat = remember(controller, haptics) { MascotChat(controller, haptics) }
    chat.mood = mood
    chat.still = rememberReducedMotion() || !animate
    chat.onTap = onTap
    LaunchedEffect(chat.reaction) {
        if (chat.reaction != null) {
            delay(REACTION_MILLIS)
            chat.reaction = null
        }
    }
    return chat
}

/** ともしびと吹き出しの読み上げ：ひとことを読み、押すと別のひとことになる */
internal fun Modifier.mascotSemantics(line: String, tapLabel: String, chat: MascotChat): Modifier = clearAndSetSemantics {
    contentDescription = "ともしび：$line"
    role = Role.Button
    liveRegion = LiveRegionMode.Polite
    onClick(label = tapLabel) { chat.tap(); true }
    customActions = chat.actions()
}

/**
 * 「ともしび」と吹き出し（初期設定・勉強タイマー・各画面）。
 * タップすると小さく跳ねて [onTap] を呼ぶ（別のひとことを聞く）。続けてタップすると、くすぐったがって
 * 専用のひとことを返し、[MascotReactions.SPIN_AT] 回でくるっと回る。
 * なでる・押さえる・持ち上げる・転がす・ハイタッチにも応える（[tomoshibiTouch]）。
 * @param calm 自分からは大きく動かない（[Tomoshibi] の calm）
 * @param away ほかの場所へ出向いていて、ここにはいない（吹き出しだけを残す）
 * @param asks 何かを聞いていて、返事のボタンがそばにある
 */
@Composable
fun MascotCard(
    message: String,
    mood: MascotMood,
    aiGenerated: Boolean,
    celebrateKey: Int,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    level: Int = 4,
    animate: Boolean = true,
    size: Dp = 92.dp,
    tapLabel: String = "別のひとことを聞く",
    calm: Boolean = false,
    habit: MascotHabit? = null,
    pace: Idleness.Pace = Idleness.Pace.HOME,
    away: Boolean = false,
    asks: Boolean = false,
) {
    val controller = rememberTomoshibiController(mood, level)
    val chat = rememberMascotChat(controller, mood, animate, onTap)
    val shown = chat.reaction ?: message
    val telling = rememberTelling(controller, shown, chat.still, asks && chat.reaction == null, quick = chat.reaction != null || away, calm)
    Row(
        modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = chat::tap,
            )
            .mascotSemantics(shown, tapLabel, chat),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tomoshibi(
            mood = mood,
            celebrateKey = celebrateKey,
            // 持ち上げたり転がしたりすると、吹き出しの前へ出る
            modifier = Modifier.zIndex(1f).alpha(if (away && chat.still) 0f else 1f).tomoshibiTouch(controller, lively = !chat.still, onTap = chat::tap, onTouch = chat::touch),
            size = size,
            level = level,
            animate = animate,
            calm = calm,
            habit = habit,
            pace = pace,
            onLand = { chat.touch(MascotTouch.LAND) },
            seat = true,
            controller = controller,
        )
        Spacer(Modifier.width(4.dp))
        SpeechBubble(telling.text, aiGenerated && chat.reaction == null, Modifier.weight(1f), room = shown, voice = telling.voice)
    }
}

/** 吹き出しの改行：小さい「ょ」や「。」を行の先頭に置かず、端末が対応していれば文節で折り返す */
internal val PhraseLineBreak = LineBreak(LineBreak.Strategy.Simple, LineBreak.Strictness.Strict, LineBreak.WordBreak.Phrase)

/**
 * @param below true のとき、しっぽを下に付ける（ともしびの頭の上に出す吹き出し）
 * @param tail [below] のときの、しっぽの横の位置（-1=左端、0=真ん中、1=右端）
 * @param room これから話す文。「…」と考えているあいだも、この文のぶんの広さを空けておく（下のカードが動かないように）
 * @param voice 大きさ（0=出ていない、1=ふつう）。しっぽの先からふくらむ
 */
@Composable
fun SpeechBubble(
    message: String,
    aiGenerated: Boolean,
    modifier: Modifier = Modifier,
    below: Boolean = false,
    tail: Float = 0f,
    room: String = message,
    voice: () -> Float = { 1f },
) {
    val accents = LocalAccentColors.current
    val bubble = accents.bubble
    Box(
        modifier.graphicsLayer {
            val v = voice()
            alpha = (v * 2f).coerceIn(0f, 1f)
            scaleX = 0.6f + 0.4f * v
            scaleY = 0.6f + 0.4f * v
            transformOrigin = if (below) TransformOrigin((tail + 1) / 2, 1f) else TransformOrigin(0f, 0.5f)
        },
    ) {
        // しっぽ：先が丸く、ともしびのほうへふわっと曲がる形
        if (below) {
            Canvas(Modifier.size(24.dp, 14.dp).align(BiasAlignment(tail, 1f))) {
                val w = size.width
                val h = size.height
                val p = Path().apply {
                    moveTo(0f, 0f)
                    quadraticTo(w * 0.36f, h * 0.3f, w * 0.44f, h * 0.88f)
                    quadraticTo(w * 0.5f, h * 1.06f, w * 0.56f, h * 0.88f)
                    quadraticTo(w * 0.76f, h * 0.36f, w, 0f)
                    close()
                }
                drawPath(p, bubble)
            }
        } else Canvas(Modifier.size(16.dp, 22.dp).align(Alignment.CenterStart)) {
            val w = size.width
            val h = size.height
            val p = Path().apply {
                moveTo(w, 0f)
                quadraticTo(w * 0.72f, h * 0.42f, w * 0.12f, h * 0.5f)
                quadraticTo(0f, h * 0.54f, w * 0.12f, h * 0.62f)
                quadraticTo(w * 0.6f, h * 0.8f, w, h)
                close()
            }
            drawPath(p, bubble)
        }
        Surface(
            color = bubble,
            contentColor = accents.onBubble,
            shape = RoundedCornerShape(24.dp),
            modifier = if (below) Modifier.padding(bottom = 11.dp) else Modifier.padding(start = 12.dp).fillMaxWidth(),
        ) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = if (below) 10.dp else 14.dp)) {
                val style = MaterialTheme.typography.bodyLarge.copy(lineBreak = PhraseLineBreak)
                Box {
                    Text(room, Modifier.alpha(0f).clearAndSetSemantics { }, style = style)
                    AnimatedContent(
                        targetState = message,
                        transitionSpec = { (fadeIn() + slideInVertically { it / 3 }) togetherWith fadeOut() },
                        label = "cheer",
                    ) { text ->
                        Text(text, style = style)
                    }
                }
                if (aiGenerated) {
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.alpha(if (message == room) 1f else 0f), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(4.dp))
                        Text("Gemini Nano（端末内）が作ったひとこと", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
