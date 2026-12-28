package com.harugon.manalog.ui.apps

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.harugon.manalog.AppContainer
import com.harugon.manalog.data.usage.InstalledApp
import com.harugon.manalog.domain.model.TrackedApp
import com.harugon.manalog.domain.logic.ScreenTalk
import com.harugon.manalog.ui.MainViewModel
import com.harugon.manalog.ui.common.AppIcon
import com.harugon.manalog.ui.common.ConfirmDialog
import com.harugon.manalog.ui.mascot.ScreenMascot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppSelectViewModel(private val container: AppContainer) : ViewModel() {
    private val _installed = MutableStateFlow<List<InstalledApp>?>(null)
    val installed = _installed.asStateFlow()
    private val _selected = MutableStateFlow<Map<String, String>>(emptyMap())
    val selected = _selected.asStateFlow()
    private val _tracked = MutableStateFlow<List<TrackedApp>>(emptyList())
    val tracked = _tracked.asStateFlow()

    init {
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) { container.installedApps.launchableApps() }
            val tracked = container.repository.trackedApps.first()
            _tracked.value = tracked
            _selected.value = tracked.filter { it.enabled }.associate { it.packageName to it.displayName }
            _installed.value = apps
        }
        viewModelScope.launch {
            container.repository.trackedApps.collect { _tracked.value = it }
        }
    }

    fun toggle(pkg: String, label: String) {
        val cur = _selected.value
        _selected.value = if (pkg in cur) cur - pkg else cur + (pkg to label)
    }

    fun icon(pkg: String) = container.installedApps.icon(pkg)

    fun isInstalled(pkg: String) = container.installedApps.isInstalled(pkg)

    suspend fun save() {
        container.repository.setTrackedApps(_selected.value, System.currentTimeMillis())
    }
}

/** 設定から開くアプリ選択画面 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSelectScreen(container: AppContainer, mainVm: MainViewModel, onBack: () -> Unit) {
    val vm: AppSelectViewModel = viewModel(factory = viewModelFactory { initializer { AppSelectViewModel(container) } })
    val selected by vm.selected.collectAsStateWithLifecycle()
    val tracked by vm.tracked.collectAsStateWithLifecycle()
    val stats by mainVm.stats.collectAsStateWithLifecycle()
    var saving by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<TrackedApp?>(null) }

    if (saving) {
        LaunchedEffect(Unit) {
            vm.save()
            mainVm.sync(evaluateNotifications = false)
            onBack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("学習アプリを選ぶ") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "戻る") } },
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Button(
                    onClick = { saving = true },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                ) { Text("保存（${selected.size}件）") }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            stats?.let { ScreenMascot(ScreenTalk.Place.APPS, it, Modifier.padding(horizontal = 16.dp)) }
            Text(
                "登録した時刻以降の利用時間だけを記録します。解除しても過去の記録は残ります。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            val removed = tracked.filter { !it.enabled || !vm.isInstalled(it.packageName) }
            AppSelectList(
                vm = vm,
                modifier = Modifier.weight(1f),
                footer = if (removed.isEmpty()) null else {
                    {
                        Column(Modifier.padding(16.dp)) {
                            Text("登録解除・アンインストール済みのアプリ", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "過去の記録は保持されています。不要な場合は削除できます。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            removed.forEach { app ->
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                    Text(app.displayName, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { deleteTarget = app }) {
                                        Text("履歴を削除", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                },
            )
        }
    }

    deleteTarget?.let { app ->
        ConfirmDialog(
            title = "${app.displayName} の履歴を削除しますか？",
            text = "このアプリの自動計測の記録をすべて削除します。該当日の集計と連続記録は再計算されます。",
            confirmLabel = "削除",
            destructive = true,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                mainVm.deleteAppHistory(app.packageName)
                deleteTarget = null
            },
        )
    }
}

/** アプリ一覧（検索・チェック）。初期設定でも使う。 */
@Composable
fun AppSelectList(vm: AppSelectViewModel, modifier: Modifier = Modifier, footer: (@Composable () -> Unit)? = null) {
    val installed by vm.installed.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    Column(modifier) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            placeholder = { Text("アプリ名で検索") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        val list = installed
        if (list == null) {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
            return@Column
        }
        val q = query.trim().lowercase()
        // 選択済みを上に表示
        val filtered = list.filter { q.isEmpty() || it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
            .sortedByDescending { it.packageName in selected }
        LazyColumn(Modifier.fillMaxWidth()) {
            items(filtered, key = { it.packageName }) { app ->
                val checked = app.packageName in selected
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Checkbox) { vm.toggle(app.packageName, app.label) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(app.packageName, vm::icon, size = 40.dp)
                    Spacer(Modifier.width(16.dp))
                    Text(app.label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Checkbox(checked = checked, onCheckedChange = null)
                }
            }
            if (filtered.isEmpty()) {
                item { Text("該当するアプリがありません", modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (footer != null) item { footer() }
        }
    }
}
