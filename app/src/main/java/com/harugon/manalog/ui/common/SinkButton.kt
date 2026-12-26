package com.harugon.manalog.ui.common

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** ボタンの下に見える厚み。押すとこのぶんだけ沈む */
private val DEPTH = 5.dp

/**
 * 厚みがあって、押すと沈む大きなボタン。画面でいちばんしてほしいこと1つにだけ使う。
 * 「アニメーションを削除」にしている端末では、途中の動きを省いてすぐ沈む。
 * @param quiet すすめすぎたくない場面（目標に届いたあとなど）の、控えめな色
 */
@Composable
fun SinkButton(
    onClick: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    quiet: Boolean = false,
    icon: @Composable () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val face = if (quiet) scheme.secondaryContainer else scheme.primary
    val ink = if (quiet) scheme.onSecondaryContainer else scheme.onPrimary
    // 厚みの色：明るい配色でも暗い配色でも、面より一段暗く見せる
    val edge = if (quiet) lerp(face, ink, 0.24f) else lerp(face, scheme.scrim, 0.3f)
    val shape = MaterialTheme.shapes.large
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val sink by animateFloatAsState(
        if (pressed) 1f else 0f,
        if (rememberReducedMotion()) snap() else spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow * 3),
        label = "sink",
    )
    Box(
        modifier
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            // キーボードなどで選んでいるときの枠
            .then(if (focused) Modifier.border(3.dp, scheme.tertiary, shape) else Modifier),
    ) {
        Box(Modifier.matchParentSize().padding(top = DEPTH).clip(shape).background(edge))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(bottom = DEPTH)
                .graphicsLayer { translationY = sink.coerceAtLeast(0f) * DEPTH.toPx() }
                .clip(shape)
                .background(face)
                .heightIn(min = 68.dp)
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(LocalContentColor provides ink) {
                icon()
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f, fill = false)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    if (supporting != null) {
                        Text(supporting, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
