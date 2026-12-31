package com.circle.gomoku.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Slider
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.circle.gomoku.ListScreen
import com.circle.gomoku.RootView
import com.circle.gomoku.Screen
import kotlin.math.roundToInt

/**
 * 把旧的 [ListScreen] 数据（标题、副标题、胶囊条目、说明块、滑条）用
 * 官方 Wear Material 3 组件重新画一遍：数据与点击逻辑完全沿用旧代码，视觉是新的。
 */
@Composable
fun ListPage(root: RootView, screen: ListScreen) {
    BackHandler { root.onBack() }
    val legacyTick = LocalLegacyTick.current
    val rows: List<Screen.Btn> = screen.navItems().toList()
    val state = rememberScalingLazyListState()

    Box(
        Modifier
            .fillMaxSize()
            .background(LocalPageBg.current),
    ) {
        ScalingLazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding = BackPillSpace,
            verticalArrangement = Arrangement.spacedBy(5.dp),
            autoCentering = AutoCenteringParams(itemIndex = 0),
        ) {
            item(key = "header") { ListHeader(screen.title, screen.subtitle) }
            items(rows) { b ->
                when {
                    b.note -> NoteRow(b.text)
                    b.slider -> SliderRow(b) { root.notifyUi() }
                    else -> EntryRow(b) { root.notifyUi() }
                }
            }
        }
        TimeText(modifier = Modifier.align(Alignment.TopCenter))
        BackPill(
            onClick = { root.onBack() },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 5.dp),
        )
    }
}

@Composable
internal fun ListHeader(title: String, subtitle: String) = PageHeader(title, subtitle)

@Composable
private fun NoteRow(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun SliderRow(b: Screen.Btn, after: () -> Unit) {
    var cur by remember(b) { mutableStateOf(b.sVal) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = b.text,
                style = MaterialTheme.typography.bodySmall,
                color = if (b.enabled) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.outline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${cur.roundToInt()}${b.unit}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = cur,
            onValueChange = { v: Float ->
                val nv = v.roundToInt().toFloat()
                cur = nv
                b.sVal = nv
                b.onChange?.run()
                b.onRelease?.run()
                after()
            },
            modifier = Modifier.fillMaxWidth(),
            steps = 0,
            enabled = b.enabled,
            valueRange = b.sMin..b.sMax,
        )
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun EntryRow(b: Screen.Btn, after: () -> Unit) {
    val small = b.small
    val shape = RoundedCornerShape(50)
    val onClick = {
        if (b.enabled && b.action != null) {
            b.action.run()
            after()
        }
    }
    val onLong = {
        if (b.enabled && b.hold != null) {
            b.hold.run()
            after()
        }
    }
    val glass = glassActive(b.accent)
    val holder: @Composable () -> Unit = {
        if (b.hold != null) {
            // 需要长按的条目（曲库收藏）：用卡片 + combinedClickable
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(if (small) 38.dp else 46.dp)
                    .clip(shape)
                    .glassBackground(glass)
                    .background(
                        if (glass) Color.Transparent
                        else if (b.accent) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                    .combinedClickable(onClick = onClick, onLongClick = onLong)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    EntryContent(b, small)
                }
            }
        } else {
            Box(
                Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(if (small) 0.72f else 1f)
                        .glassBackground(glass),
                ) {
                    Button(
                        onClick = onClick,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = b.enabled,
                        colors = glassButtonColors(glass),
                        contentPadding = PaddingValues(
                            horizontal = if (small) 10.dp else 14.dp,
                            vertical = if (small) 6.dp else 10.dp,
                        ),
                    ) {
                        EntryContent(b, small)
                    }
                }
            }
        }
    }
    holder()
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.EntryContent(b: Screen.Btn, small: Boolean) {
    if (b.icon != 0) {
        QiyiIcon(
            b.icon,
            if (b.accent) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            Modifier.size(if (small) 15.dp else 20.dp),
        )
        Spacer(Modifier.width(if (small) 5.dp else 9.dp))
    }
    Column(Modifier.weight(1f)) {
        Text(
            text = b.text,
            style = if (small) MaterialTheme.typography.bodySmall
            else MaterialTheme.typography.titleMedium,
            color = if (b.accent) MaterialTheme.colorScheme.primary else Color.Unspecified,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!b.sub.isNullOrEmpty()) {
            Text(
                text = b.sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    if (!b.value.isNullOrEmpty()) {
        Spacer(Modifier.width(6.dp))
        Text(
            text = b.value,
            style = MaterialTheme.typography.bodySmall,
            color = if (b.accent) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
