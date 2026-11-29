package com.harugon.manalog.ui.forest

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.harugon.manalog.domain.logic.GrowthTable
import com.harugon.manalog.domain.model.ForestItem
import com.harugon.manalog.domain.model.ItemCategory
import com.harugon.manalog.ui.MainViewModel

/** アイテム図鑑（仕様 8.3）。未解放はシルエットと解放条件を表示する */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionScreen(vm: MainViewModel, onBack: () -> Unit) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<ForestItem?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("アイテム図鑑", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る") } },
            )
        },
    ) { padding ->
        val s = stats
        if (s == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        val g = s.growth
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 104.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "集めたアイテム ${g.unlockedItems.size} / ${GrowthTable.ALL_ITEMS.size}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            ItemCategory.entries.forEach { cat ->
                val items = GrowthTable.ALL_ITEMS.filter { it.category == cat }
                if (items.isEmpty()) return@forEach
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "${cat.label}（${items.count { g.isUnlocked(it) }}/${items.size}）",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 12.dp).semantics { heading() },
                    )
                }
                items(items, key = { it.id }) { item ->
                    val unlocked = g.isUnlocked(item)
                    val label = if (unlocked) "${item.name}、解放済み" else "未解放のアイテム、${GrowthTable.conditionLabel(item.condition)}で解放"
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClickLabel = "詳しく見る") { selected = item }
                            .clearAndSetSemantics { contentDescription = label },
                    ) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            ItemIcon(item.id, unlocked = unlocked, modifier = Modifier.size(64.dp))
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (unlocked) item.name else "？？？",
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                            )
                            Text(
                                GrowthTable.conditionLabel(item.condition),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                            )
                        }
                    }
                }
            }
        }
        selected?.let { item ->
            val unlocked = g.isUnlocked(item)
            AlertDialog(
                onDismissRequest = { selected = null },
                icon = { ItemIcon(item.id, unlocked = unlocked, modifier = Modifier.size(88.dp)) },
                title = { Text(if (unlocked) item.name else "まだ見つかっていないアイテム") },
                text = {
                    Column {
                        if (unlocked) Text(item.description)
                        else Text("どんなアイテムかは、解放してのお楽しみ。")
                        Spacer(Modifier.height(8.dp))
                        Text("種類：${item.category.label}", style = MaterialTheme.typography.bodySmall)
                        Text("解放条件：${GrowthTable.conditionLabel(item.condition)}", style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = { TextButton(onClick = { selected = null }) { Text("とじる") } },
            )
        }
    }
}
