package com.circle.gomoku.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.circle.gomoku.RootView
import com.circle.gomoku.TextScreen

/** 规则 / 说明文字页：旧 [TextScreen] 的正文用 Compose 排版，字号与行距随列表滚动缩放。 */
@Composable
fun TextPage(root: RootView, screen: TextScreen) {
    BackHandler { root.onBack() }
    val legacyTick = LocalLegacyTick.current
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
            verticalArrangement = Arrangement.spacedBy(8.dp),
            autoCentering = AutoCenteringParams(itemIndex = 0),
            scalingParams = qiyiScalingParams(),
        ) {
            item(key = "header") { ListHeader(screen.title, screen.subtitle) }
            val lines = screen.bodyText().split("\n")
            items(lines.size, key = { "p$it" }) { i ->
                Text(
                    text = lines[i].ifEmpty { " " },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                )
            }
        }
        ScalingScrollBar(state)
        TimeText(modifier = Modifier.align(Alignment.TopCenter))
        BackPill(
            onClick = { root.onBack() },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 5.dp),
        )
    }
}
