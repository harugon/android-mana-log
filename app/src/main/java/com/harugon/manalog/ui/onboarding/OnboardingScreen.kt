package com.harugon.manalog.ui.onboarding

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import com.harugon.manalog.R
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.harugon.manalog.AppContainer
import com.harugon.manalog.data.repository.ManaLogRepository
import com.harugon.manalog.domain.logic.GoalAdvice
import com.harugon.manalog.domain.logic.MascotMood
import com.harugon.manalog.domain.logic.NotificationConfig
import com.harugon.manalog.ui.apps.AppSelectList
import com.harugon.manalog.ui.apps.AppSelectViewModel
import com.harugon.manalog.ui.common.Format
import com.harugon.manalog.ui.common.WavyProgressBar
import com.harugon.manalog.ui.common.animateProgress
import com.harugon.manalog.ui.common.tryStart
import com.harugon.manalog.ui.mascot.MascotCard
import com.harugon.manalog.ui.settings.GoalPicker
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

private const val STEPS = 5

@Composable
fun OnboardingScreen(container: AppContainer, onFinished: () -> Unit) {
    val appVm: AppSelectViewModel = viewModel(factory = viewModelFactory { initializer { AppSelectViewModel(container) } })
    val selected by appVm.selected.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var step by rememberSaveable { mutableIntStateOf(0) }
    var consent by rememberSaveable { mutableStateOf(false) }
    var usageGranted by rememberSaveable { mutableStateOf(container.usageAccess.hasPermission()) }
    var goal by rememberSaveable { mutableIntStateOf(ManaLogRepository.DEFAULT_GOAL_MIN) }
    var notify by rememberSaveable { mutableStateOf(true) }
    var finishing by rememberSaveable { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        usageGranted = container.usageAccess.hasPermission()
        onPauseOrDispose { }
    }
    BackHandler(enabled = step > 0) { step-- }

    fun finish() {
        if (finishing) return
        finishing = true
        scope.launch {
            val now = System.currentTimeMillis()
            container.settingsRepository.setNotificationsEnabled(notify)
            container.repository.setTrackedApps(selected, now)
            container.repository.setGoal(goal, LocalDate.now(ZoneId.systemDefault()), now)
            container.settingsRepository.completeOnboarding(now)
            container.workScheduler.schedulePeriodic()
            onFinished()
        }
    }

    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { finish() }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()) {
        // ステップが進むと、波打つバーがバネのように伸びる（Material 3 Expressive）
        val stepProgress by animateProgress((step + 1f) / STEPS, label = "onboardingStep")
        WavyProgressBar(progress = { stepProgress }, modifier = Modifier.padding(16.dp))
        Text(
            "ステップ ${step + 1} / $STEPS",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Box(Modifier.weight(1f)) {
            when (step) {
                0 -> WelcomeStep(consent) { consent = it }
                1 -> UsageStep(usageGranted) { context.tryStart(container.usageAccess.settingsIntent()) }
                2 -> Column(Modifier.fillMaxSize()) {
                    GuideBubble("いつも使っている勉強アプリを教えてね。あとから変えられるよ。", MascotMood.CHEER, size = 56.dp)
                    StepTitle("学習アプリを選ぶ", "利用時間を記録したいアプリを1つ以上選んでください。ブラウザはアプリ全体の時間しか区別できません。")
                    AppSelectList(appVm, Modifier.weight(1f))
                }
                3 -> ScrollStep {
                    // 選んだ時間に合わせて、ともしびがひとこと
                    GuideBubble(GoalAdvice.comment(goal), MascotMood.CHEER)
                    StepTitle("1日の目標", "毎日の学習時間の目標です。あとから変更できます。まずは無理のない時間から始めましょう。")
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.padding(horizontal = 24.dp)) { GoalPicker(goal, onChange = { goal = it }) }
                }
                else -> NotificationStep(notify) { notify = it }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) {
                    TextButton(onClick = { step-- }) { Text("戻る") }
                }
                Spacer(Modifier.weight(1f))
                when (step) {
                    0 -> Button(onClick = {
                        scope.launch { container.settingsRepository.setConsent(System.currentTimeMillis()) }
                        step++
                    }, enabled = consent) { Text("同意して次へ") }

                    1 -> if (usageGranted) {
                        Button(onClick = { step++ }) { Text("次へ") }
                    } else {
                        OutlinedButton(onClick = { step++ }) { Text("許可せずに続ける") }
                    }

                    2 -> if (selected.isNotEmpty()) {
                        Button(onClick = { step++ }) { Text("次へ（${selected.size}件）") }
                    } else if (!usageGranted) {
                        OutlinedButton(onClick = { step++ }) { Text("あとで選ぶ") }
                    } else {
                        Button(onClick = {}, enabled = false) { Text("1件以上選択") }
                    }

                    3 -> Button(onClick = { step++ }) { Text("次へ") }
                    else -> Button(onClick = {
                        if (notify && !container.notificationHelper.hasPermission()) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            finish()
                        }
                    }, enabled = !finishing) { Text("はじめる") }
                }
            }
        }
    }
}

/** ともしびの案内（タップすると跳ねる。続けてタップするとくすぐったがる） */
@Composable
private fun GuideBubble(text: String, mood: MascotMood, size: Dp = 104.dp, onTap: () -> Unit = {}) {
    MascotCard(
        message = text,
        mood = mood,
        aiGenerated = false,
        celebrateKey = 0,
        onTap = onTap,
        modifier = Modifier.padding(start = 16.dp, end = 24.dp, top = 8.dp),
        // 使い始めのともしびは Lv.1（ホームの育成カードと同じ姿）
        level = 1,
        size = size,
        tapLabel = "ともしびに話しかける",
    )
}

/** 最初のあいさつ（タップするたびに自己紹介が続く） */
private val GREETINGS = listOf(
    "はじめまして！ぼくは「ともしび」。きみの毎日の学びを、となりで応援するよ。",
    "ぼくは小さな炎の妖精。きみが勉強するほど、大きく育つんだ！",
    "勉強した時間で、ぼくの住む森も広がっていくよ。お楽しみに！",
)

@Composable
private fun ScrollStep(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { content() }
}

@Composable
private fun StepTitle(title: String, body: String) {
    Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(8.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun WelcomeStep(consent: Boolean, onConsent: (Boolean) -> Unit) {
    ScrollStep {
        Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // アプリアイコンと同じデザイン（緑の角丸＋大きなともしび）
            Box(
                Modifier.size(112.dp).clip(RoundedCornerShape(26.dp)).background(colorResource(R.color.ic_launcher_background)),
                contentAlignment = Alignment.Center,
            ) {
                Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.requiredSize(168.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text("ともしびログ", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("今日も、少しだけ前へ。", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
        var greeting by rememberSaveable { mutableIntStateOf(0) }
        Spacer(Modifier.height(8.dp))
        GuideBubble(GREETINGS[greeting % GREETINGS.size], MascotMood.CHEER, onTap = { greeting++ })
        StepTitle(
            "学習の習慣化をサポートします",
            "選んだ学習アプリ（語学・資格・プログラミング・読書など）の利用時間を自動で記録し、学習日や連続達成日数を見える化します。学習状況に合わせて応援の通知も届きます。",
        )
        Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("取得するデータ", style = MaterialTheme.typography.titleSmall)
            Bullet("選んだ学習アプリが画面に表示されていた時刻と時間（Androidの「使用状況へのアクセス」を使用）")
            Bullet("画面の消灯・ロック・電源のオン/オフの時刻（利用時間の区切りの判定のみに使用）")
            Bullet("手動で入力した学習記録")
            Spacer(Modifier.height(4.dp))
            Text("取得しないデータ", style = MaterialTheme.typography.titleSmall)
            Bullet("教材の内容、正答率、集中度、画面の内容、入力した文字")
            Bullet("登録していないアプリの詳しい利用履歴")
            Spacer(Modifier.height(4.dp))
            Text("データの扱い", style = MaterialTheme.typography.titleSmall)
            Bullet("記録はこの端末の中だけに保存し、外部に送信しません。アカウント登録や広告もありません。")
            Bullet("インターネットとの通信は、自動アップデートで更新の配信サーバーとやり取りするときだけに使います。送るのは更新の確認とダウンロードのリクエスト（と、登録したときだけアクセストークン）だけで、記録は送りません。")
            Bullet("利用時間は学習の目安です。実際の学習内容とは異なる場合があります。")
            Bullet("記録は設定からいつでも削除できます。")
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .clip(MaterialTheme.shapes.medium)
                .clickable(role = Role.Checkbox) { onConsent(!consent) }
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = consent, onCheckedChange = null)
            Spacer(Modifier.width(8.dp))
            Text("上記の内容を理解し、同意します")
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Row {
        Text("・", style = MaterialTheme.typography.bodyMedium)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun UsageStep(granted: Boolean, onOpenSettings: () -> Unit) {
    ScrollStep {
        GuideBubble(
            if (granted) "ありがとう！これで勉強した時間を、ぼくが自動でメモしておけるよ。"
            else "勉強アプリを開いていた時間を、ぼくが自動でメモしておくね。画面の中身は見ないから安心してね。",
            if (granted) MascotMood.CELEBRATE else MascotMood.IDLE,
        )
        StepTitle(
            "使用状況へのアクセス",
            "学習アプリの利用時間を自動で記録するには、Androidの設定で「ともしびログ」に使用状況へのアクセスを許可してください。\n\n設定画面が開いたら一覧から「ともしびログ」を選び、許可をオンにして戻ってきてください。",
        )
        Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (granted) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("許可されています", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
            } else {
                Button(onClick = onOpenSettings) { Text("設定を開く") }
                Text(
                    "許可しない場合も、手動で学習を記録して目標やカレンダーを使えます。自動計測していない日は「未計測」と表示します。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun NotificationStep(notify: Boolean, onChange: (Boolean) -> Unit) {
    ScrollStep {
        GuideBubble(
            if (notify) "ときどき通知で声をかけるね。夜の静かな時間は、ぼくもおやすみするよ。"
            else "通知なしでも大丈夫。アプリを開いたら、いつでもここで待ってるね。",
            MascotMood.IDLE,
        )
        StepTitle(
            "応援通知",
            "学習状況に合わせて、1日に最大${NotificationConfig().maxRemindersPerDay}回まで応援の通知を送ります。" +
                "勉強した日が少したまると、いつも勉強を始める時刻に合わせてお知らせします。時間帯や種類はあとから設定で変更できます。",
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("応援通知を受け取る", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Switch(checked = notify, onCheckedChange = onChange)
        }
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val d = NotificationConfig()
            Text("初期設定の時間帯", style = MaterialTheme.typography.titleSmall)
            Bullet("朝の学習促進：${Format.minuteOfDay(d.morning.window.startMinute)}〜${Format.minuteOfDay(d.morning.window.endMinute)}")
            Bullet("未学習・目標未達：${Format.minuteOfDay(d.notStarted.window.startMinute)}〜${Format.minuteOfDay(d.notStarted.window.endMinute)}")
            Bullet("連続記録の維持：${Format.minuteOfDay(d.streakKeep.window.startMinute)}〜${Format.minuteOfDay(d.streakKeep.window.endMinute)}")
            Bullet("静音時間（通知なし）：${Format.minuteOfDay(d.quiet.startMinute)}〜翌${Format.minuteOfDay(d.quiet.endMinute)}")
            if (notify) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "「はじめる」を押すと通知の許可を求めます。許可しなくても学習の記録は続きます。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
