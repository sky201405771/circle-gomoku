package com.circle.gomoku.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.circle.gomoku.AppIcons
import com.circle.gomoku.Ver

private data class Entry(val id: String, val label: String, val icon: Int)

private val HOME_ENTRIES = listOf(
    Entry("gomoku", "五子棋", AppIcons.GOMOKU),
    Entry("go", "围棋", AppIcons.GO),
    Entry("xiangqi", "中国象棋", AppIcons.CHESS),
    Entry("tictactoe", "井字棋", AppIcons.TTT),
    Entry("2048", "2048", AppIcons.TILE),
    Entry("mines", "扫雷", AppIcons.BOMB),
    Entry("maze", "重力迷宫", AppIcons.MAZE),
    Entry("life", "人生重开", AppIcons.LIFE),
    Entry("pool", "台球", AppIcons.POOL),
    Entry("soup", "海龟汤", AppIcons.SOUP),
    Entry("music", "音乐", AppIcons.MUSIC),
    Entry("files", "文件", AppIcons.FOLDER),
    Entry("update", "检查更新", AppIcons.CLOUD),
)

/** 首页：官方 Wear Material 3 列表（ScalingLazyColumn + Button + TimeText + AlertDialog）。 */
@Composable
fun HomeScreen(newer: String, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    var askExit by remember { mutableStateOf(false) }
    BackHandler { askExit = true }

    val listState = rememberScalingLazyListState()
    Box(
        Modifier
            .fillMaxSize()
            .background(LocalPageBg.current),
    ) {
        ScalingLazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 30.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            autoCentering = AutoCenteringParams(itemIndex = 0),
            scalingParams = qiyiScalingParams(),
        ) {
            item(key = "header") {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "棋弈",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = Ver.label(ctx),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(HOME_ENTRIES, key = { it.id }) { e ->
                HomeRow(e, if (e.id == "update") newer else "") { onOpen(e.id) }
            }
            item(key = "small") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SmallEntry("战绩", AppIcons.STATS, Modifier.weight(1f)) { onOpen("stats") }
                    SmallEntry("设置", AppIcons.GEAR, Modifier.weight(1f)) { onOpen("settings") }
                    SmallEntry("关于", AppIcons.INFO, Modifier.weight(1f)) { onOpen("about") }
                }
            }
        }
        ScalingScrollBar(listState)
        TimeText(modifier = Modifier.align(Alignment.TopCenter))
    }

    if (askExit) {
        AlertDialog(
            visible = true,
            onDismissRequest = { askExit = false },
            title = { Text("退出棋弈？") },
            text = { Text("当前进度会自动保存") },
            confirmButton = {
                Button(onClick = {
                    askExit = false
                    (ctx as? Activity)?.finish()
                }) { Text("退出") }
            },
            dismissButton = {
                Button(onClick = { askExit = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun HomeRow(e: Entry, badge: String, onClick: () -> Unit) {
    val glass = glassActive()
    Box(
        Modifier
            .fillMaxWidth()
            .glassBackground(glass),
    ) {
        Button(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            colors = glassButtonColors(glass),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        ) {
            QiyiIcon(e.icon, MaterialTheme.colorScheme.primary, Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = e.label,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (badge.isNotEmpty()) {
                    Text(
                        text = if (badge == "有新版本") "有新版本" else "有新版本 v$badge",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SmallEntry(label: String, icon: Int, modifier: Modifier, onClick: () -> Unit) {
    val glass = glassActive()
    Box(modifier.glassBackground(glass)) {
        Button(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            colors = glassButtonColors(glass),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
        ) {
            QiyiIcon(icon, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(text = label, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
    }
}
