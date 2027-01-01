package com.circle.gomoku.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.circle.gomoku.RootView
import com.circle.gomoku.RouteSoup
import com.circle.gomoku.Sfx
import com.circle.gomoku.Soup
import com.circle.gomoku.Store
import com.circle.gomoku.T
import java.util.Random

/** 海龟汤：题库与进度沿用旧 [Soup]，界面换成可滚动的 Material 3 卡片 + 底栏三键。 */
@Composable
fun SoupPage(root: RootView, route: RouteSoup) {
    val rnd = remember { Random() }
    var idx by remember(route) { mutableIntStateOf(Store.getInt("soupIdx", 0).coerceIn(0, (Soup.count() - 1).coerceAtLeast(0))) }
    var hintLevel by remember(route) { mutableIntStateOf(0) }
    var revealed by remember(route) { mutableStateOf(false) }
    val scroll = rememberScrollState()

    val q = Soup.get(idx)

    fun next() {
        idx = Soup.next(idx, rnd)
        Store.setInt("soupIdx", idx)
        hintLevel = 0
        revealed = false
        Sfx.tap()
    }

    LaunchedEffect(idx) { scroll.scrollTo(0) }
    LaunchedEffect(revealed) {
        if (revealed) {
            // 汤底在最下面，展开后滚到底，避免长题面让人以为没反应
            scroll.animateScrollTo(scroll.maxValue)
        }
    }

    BackHandler { root.onBack() }

    Box(
        Modifier
            .fillMaxSize()
            .background(LocalPageBg.current),
    ) {
        Column(Modifier.fillMaxSize().padding(bottom = 76.dp)) {
            // 顶部：题号 / 已读数
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "海龟汤",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "${Soup.seenCount()}/${Soup.count()} 已读 · 读汤面猜真相",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            // 卡片：汤面 + 逐级提示 + 汤底
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            ) {
                val glassCard = glassActive()
                Column(
                    Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(18.dp))
                        .glassBackground(glassCard, pill = false, radius = 18.dp)
                        .background(
                            if (glassCard) Color.Transparent
                            else MaterialTheme.colorScheme.surfaceContainer,
                        )
                        .verticalScroll(scroll)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    if (q != null) {
                        Text(
                            text = q.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = q.face,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (hintLevel >= 1) {
                            Spacer(Modifier.height(8.dp))
                            HintBlock("提示一", q.hint1, MaterialTheme.colorScheme.secondary)
                        }
                        if (hintLevel >= 2) {
                            Spacer(Modifier.height(6.dp))
                            HintBlock("提示二", q.hint2, MaterialTheme.colorScheme.secondary)
                        }
                        if (revealed) {
                            Spacer(Modifier.height(8.dp))
                            HintBlock("汤底", q.truth, MaterialTheme.colorScheme.tertiary)
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                }
                PixelScrollBar(
                    value = scroll.value.toFloat(),
                    max = scroll.maxValue.toFloat(),
                    viewport = scroll.viewportSize.toFloat(),
                )
            }

        }

        // 底栏沿圆弧摆，圆屏边缘不裁切
        BottomArcBar(
            count = 4,
            modifier = Modifier.fillMaxSize(),
            inset = 32.dp,
            spreadDeg = 56f,
        ) { i ->
            when (i) {
                0 -> Box(
                    Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { root.onBack() }
                        .semantics { contentDescription = "返回" },
                    contentAlignment = Alignment.Center,
                ) {
                    LegacyGlyph(T.Icons.BACK, MaterialTheme.colorScheme.onSurface, Modifier.size(13.dp))
                }
                1 -> SoupBtn(
                    text = if (hintLevel >= 2) "提示2/2" else "提示${hintLevel + 1}/2",
                    enabled = hintLevel < 2,
                    accent = false,
                    modifier = Modifier.width(40.dp),
                ) {
                    if (hintLevel < 2) {
                        hintLevel++
                        Sfx.tap()
                    } else {
                        root.toast("两道提示都给过了")
                    }
                }
                2 -> SoupBtn(
                    text = if (revealed) "收起" else "揭晓",
                    enabled = true,
                    accent = !revealed,
                    modifier = Modifier.width(40.dp),
                ) {
                    if (!revealed) {
                        revealed = true
                        Soup.markSeen(idx)
                        Sfx.place(false)
                    } else {
                        revealed = false
                    }
                }
                else -> SoupBtn(
                    text = "换一题",
                    enabled = true,
                    accent = false,
                    modifier = Modifier.width(40.dp),
                ) { next() }
            }
        }

        PageClock(modifier = Modifier.align(Alignment.TopCenter))
    }
}

@Composable
private fun HintBlock(label: String, body: String, accent: androidx.compose.ui.graphics.Color) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun SoupBtn(
    text: String,
    enabled: Boolean,
    accent: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val glass = glassActive(accent)
    Box(
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(50))
            .glassBackground(glass)
            .background(
                if (glass) Color.Transparent
                else if (accent) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
            )
            .clickable(enabled = true, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 9.sp,
            color = when {
                !enabled -> MaterialTheme.colorScheme.outline
                accent -> MaterialTheme.colorScheme.onPrimaryContainer
                else -> MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            fontWeight = if (accent) FontWeight.Bold else FontWeight.Normal,
        )
    }
}
