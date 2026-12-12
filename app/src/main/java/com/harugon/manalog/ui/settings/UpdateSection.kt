package com.harugon.manalog.ui.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.harugon.manalog.ui.common.ClickableRow
import com.harugon.manalog.ui.common.SectionHeader
import com.harugon.updater.UpdateError
import com.harugon.updater.UpdateManager
import com.harugon.updater.UpdateState
import com.harugon.updater.UpdateStatus
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

/**
 * 設定 → アップデート（自動アップデートの状態と設定）
 *
 * 配信コントローラーの URL を渡してビルドしたときだけ出す（SettingsScreen）。
 * debug ビルドでは自動アップデートが動かないので、そのことだけを出す。
 */
@Composable
fun UpdateSection(m: UpdateManager) {
    SectionHeader("アップデート")
    if (!m.isEnabled) {
        Note("debug ビルドは自動で更新しません。更新を受け取るには、GitHub のリリースの APK（Release 版）を入れてください。")
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by m.state.collectAsStateWithLifecycle()
    val settings by m.settings.collectAsStateWithLifecycle(initialValue = null)
    val lastChecked by m.lastCheckedAt.collectAsStateWithLifecycle(initialValue = null)
    val hasToken by m.hasDeviceToken.collectAsStateWithLifecycle(initialValue = false)
    val history by m.history.collectAsStateWithLifecycle(initialValue = emptyList())
    var canInstall by remember { mutableStateOf(m.canRequestPackageInstalls()) }
    var notificationsOk by remember { mutableStateOf(notificationsGranted(context)) }
    var showTokenDialog by remember { mutableStateOf(false) }
    // 端末の設定から戻ったときに、許可の状態を読み直す
    LifecycleResumeEffect(m) {
        canInstall = m.canRequestPackageInstalls()
        notificationsOk = notificationsGranted(context)
        onPauseOrDispose { }
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notificationsOk = it }
    val s = settings ?: return
    val busy = state.status.isBusy

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(statusText(state, m.installedVersionCode), style = MaterialTheme.typography.titleSmall)
        state.target?.let { t ->
            Text("新しい版: ${t.versionName}（${t.versionCode}）", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (t.releaseNotes.isNotBlank()) {
                Text(t.releaseNotes.take(600), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (state.status == UpdateStatus.DOWNLOADING) {
            val p = state.progress
            if (p != null) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
            else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        Text(
            "最後に確かめた日時: " + (lastChecked?.let { formatTime(it) } ?: "まだ確かめていません"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when (state.status) {
            UpdateStatus.UPDATE_AVAILABLE, UpdateStatus.READY_TO_INSTALL ->
                Button(onClick = { scope.launch { m.downloadAndInstall() } }, enabled = !busy) { Text("今すぐ更新する") }
            UpdateStatus.FAILED, UpdateStatus.PENDING_USER_ACTION ->
                Button(onClick = { scope.launch { m.retryInstall() } }, enabled = !busy) { Text("もう一度試す") }
            else ->
                OutlinedButton(onClick = { scope.launch { m.checkNow() } }, enabled = !busy) { Text("更新を確かめる") }
        }
    }
    SwitchRow("自動アップデート", "新しい版をバックグラウンドでダウンロードして入れます", s.autoUpdate) { v ->
        scope.launch { m.updateSettings { it.copy(autoUpdate = v) } }
    }
    SwitchRow("アプリを開いたときに確かめる", null, s.checkOnLaunch) { v ->
        scope.launch { m.updateSettings { it.copy(checkOnLaunch = v) } }
    }
    SwitchRow("Wi-Fi のときだけダウンロード", "自動アップデートのダウンロードは、従量制でない回線のときだけにします（確かめるのはどの回線でも）", s.unmeteredOnly) { v ->
        scope.launch { m.updateSettings { it.copy(unmeteredOnly = v) } }
    }
    SwitchRow("確認なしで入れる", "Android が許すときは、確認の画面を出さずに更新を入れます", s.silentUpdate) { v ->
        scope.launch { m.updateSettings { it.copy(silentUpdate = v) } }
    }
    LinkRow(
        "端末トークン",
        if (hasToken) "登録してあります。押すと入れ替え・削除ができます" else "未登録です。更新を受け取るには、この端末用に作ったトークンが要ります",
    ) { showTokenDialog = true }
    if (!canInstall) {
        LinkRow("更新のインストールを許可する", "「この提供元のアプリを許可」をオンにすると、まなログが自分の新しい版を入れられます") {
            context.startActivity(m.unknownSourcesSettingsIntent())
        }
    }
    if (!notificationsOk) {
        LinkRow("通知を許可する", "更新の準備ができたときや、確認が要るときに知らせます") {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    Note("通信するのは更新の配信サーバーだけです。送るのはアプリの版の番号、Android の版、端末トークンで、記録したデータは送りません。")
    if (history.isNotEmpty()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("更新の履歴", style = MaterialTheme.typography.titleSmall)
            history.take(5).forEach { h ->
                Text(
                    "${formatTime(h.atEpochMillis)}  ${h.versionName}（${h.versionCode}）  ${h.result}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showTokenDialog) {
        DeviceTokenDialog(
            hasToken = hasToken,
            onDismiss = { showTokenDialog = false },
            onSave = { token ->
                scope.launch { m.setDeviceToken(token) }
                showTokenDialog = false
            },
        )
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(16.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun LinkRow(title: String, subtitle: String, onClick: () -> Unit) {
    ClickableRow(onClick = onClick) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** 端末トークンの入力（入力中の文字は伏せる。16文字より短いものは保存できない） */
@Composable
private fun DeviceTokenDialog(hasToken: Boolean, onDismiss: () -> Unit, onSave: (String?) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("端末トークン") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.trim() },
                label = { Text("トークン") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }, enabled = text.length >= 16) { Text("保存") }
        },
        dismissButton = {
            if (hasToken) TextButton(onClick = { onSave(null) }) { Text("トークンを削除") }
            else TextButton(onClick = onDismiss) { Text("キャンセル") }
        },
    )
}

private fun statusText(st: UpdateState, installed: Long): String = when (st.status) {
    UpdateStatus.IDLE, UpdateStatus.UP_TO_DATE -> "最新です（版の番号 $installed）"
    UpdateStatus.CHECKING -> "更新を確かめています…"
    UpdateStatus.DISABLED -> "この端末では今は更新を受け取れません"
    UpdateStatus.UPDATE_AVAILABLE -> "新しい版があります"
    UpdateStatus.DOWNLOADING -> "ダウンロードしています…"
    UpdateStatus.VERIFYING -> "ダウンロードしたファイルを確かめています…"
    UpdateStatus.READY_TO_INSTALL -> "入れる準備ができました"
    UpdateStatus.INSTALLING -> "入れています…"
    UpdateStatus.PENDING_USER_ACTION -> "インストールの確認を待っています"
    UpdateStatus.SUCCESS -> "更新しました"
    UpdateStatus.ERROR, UpdateStatus.FAILED -> errorText(st.error)
}

private fun errorText(e: UpdateError?): String = when (e) {
    UpdateError.NETWORK -> "更新の配信サーバーにつながりませんでした。通信の状態を確かめてください"
    UpdateError.SERVER -> "更新の配信サーバーでエラーが起きました。しばらくしてからもう一度試してください"
    UpdateError.UNAUTHORIZED -> "端末トークンが受け付けられませんでした。この端末用のトークンを登録してください"
    UpdateError.DISABLED -> "更新の配信は止まっています"
    UpdateError.STORAGE -> "空き容量が足りないため、更新をダウンロードできません"
    UpdateError.VERIFICATION -> "ダウンロードしたファイルが確認に通らなかったため、消しました"
    UpdateError.INSTALL -> "更新を入れられませんでした"
    UpdateError.PERMISSION -> "まなログには更新を入れる許可がありません"
    UpdateError.UNKNOWN, null -> "更新に失敗しました"
}

private fun notificationsGranted(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

private fun formatTime(ms: Long): String = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(ms))
