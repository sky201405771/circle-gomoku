package com.circle.gomoku.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.circle.gomoku.AppIcons
import com.circle.gomoku.Music
import com.circle.gomoku.MusicMoreScreen
import com.circle.gomoku.RootView
import com.circle.gomoku.RoutePlayer
import com.circle.gomoku.Sfx
import com.circle.gomoku.T
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 播放页：数据全部来自 [Music]，圆屏上封面居中、功能键沿弧摆放，底部有明确「返回」胶囊；
 * 点「歌词」切到逐行高亮的 LRC 歌词页，返回键先退歌词页再退播放页。
 */
@Composable
fun PlayerPage(root: RootView, route: RoutePlayer) {
    val ctx = LocalContext.current
    var rev by remember { mutableIntStateOf(0) }
    val stamp = rev
    var dragging by remember { mutableStateOf(false) }
    var dragMs by remember { mutableFloatStateOf(0f) }
    var deg by remember { mutableFloatStateOf(0f) }
    var showLyrics by remember(route) { mutableStateOf(false) }

    LaunchedEffect(route) {
        var last = 0L
        while (true) {
            kotlinx.coroutines.delay(80)
            val now = android.os.SystemClock.uptimeMillis()
            val dt = if (last == 0L) 16f else min(80f, (now - last).toFloat())
            last = now
            if (Music.playing()) deg = (deg + dt * 0.011f) % 360f
            if (Music.takeSleepNotice()) root.toast("定时结束，已暂停")
            rev++
        }
    }

    // 表冠：一格约 3 秒微调进度
    DisposableEffect(route) {
        val h = RootView.CrownHandler { n ->
            val dur = Music.duration()
            if (dur > 0) {
                val np = (Music.position() + n * 3000f).toInt().coerceIn(0, maxOf(0, dur - 500))
                Music.seekTo(np)
                rev++
            }
        }
        root.crownHandler = h
        onDispose { if (root.crownHandler === h) root.crownHandler = null }
    }

    fun toggle() {
        if (Music.current() == null && Music.hasSession()) {
            Music.resumeSession(ctx)
            return
        }
        Music.toggle(ctx)
        rev++
    }

    val t = Music.current()
    val state = when {
        Music.playing() -> "正在播放"
        Music.preparing() -> "缓冲中"
        else -> "已暂停"
    }
    val tintInt = if (t != null) Music.coverColor(t.path) else 0
    val tint = if (tintInt != 0) Color(tintInt) else MaterialTheme.colorScheme.primaryContainer
    val bg = Brush.verticalGradient(
        0f to Color(tint.red * 0.42f, tint.green * 0.42f, tint.blue * 0.42f, 0.94f),
        0.46f to Color(tint.red * 0.18f, tint.green * 0.18f, tint.blue * 0.18f, 0.97f),
        1f to Color.Black,
    )

    BackHandler {
        if (showLyrics) showLyrics = false else root.onBack()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(bg),
    ) {
        if (showLyrics && t != null) {
            LyricsView(
                track = t,
                onSeek = { Music.seekTo(it); rev++ },
                onBack = { showLyrics = false },
            )
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(start = 4.dp, end = 4.dp, top = 24.dp, bottom = 76.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "$state · ${Music.MODE_T[Music.mode()]}",
                    fontSize = 9.sp,
                    color = Color(0xFFC6CDD8),
                    maxLines = 1,
                )

                // 封面 + 进度环；左右划切歌
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val d = (min(maxWidth.value, maxHeight.value) - 14f).coerceAtLeast(34f).dp
                    val dur = max(1, Music.duration())
                    val pos = if (dragging) dragMs.toInt() else Music.position()
                    val p = (pos / dur.toFloat()).coerceIn(0f, 1f)

                    val accent = MaterialTheme.colorScheme.primary
                    Canvas(Modifier.matchParentSize()) {
                        val r = d.toPx() / 2f + 3.5.dp.toPx()
                        val c = Offset(size.width / 2f, size.height / 2f)
                        drawCircle(Color(0x33FFFFFF), r, c, style = Stroke(2.dp.toPx()))
                        if (dur > 0 && p > 0.002f) {
                            drawArc(
                                color = accent,
                                startAngle = -90f,
                                sweepAngle = 360f * p,
                                useCenter = false,
                                topLeft = Offset(c.x - r, c.y - r),
                                size = Size(r * 2, r * 2),
                                style = Stroke(
                                    width = 2.dp.toPx(),
                                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                ),
                            )
                        }
                    }

                    val art: Bitmap? = if (t != null) Music.art(t.path) else null
                    Box(
                        modifier = Modifier
                            .size(d)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(Color(0xFF39445C), Color(0xFF1E2333), Color(0xFF0C0E15)),
                                )
                            )
                            .pointerInput(route, t?.path) {
                                var total = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { total = 0f },
                                    onHorizontalDrag = { change, drag ->
                                        total += drag
                                        change.consume()
                                    },
                                    onDragEnd = {
                                        val th = 26.dp.toPx()
                                        if (abs(total) > th) {
                                            if (total < 0) Music.next(ctx) else Music.prev(ctx)
                                            Sfx.tap()
                                            rev++
                                        }
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (art != null) {
                            Image(
                                bitmap = art.asImageBitmap(),
                                contentDescription = "专辑封面",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { rotationZ = deg },
                            )
                        } else {
                            QiyiIcon(
                                AppIcons.MUSIC,
                                Color(0xB3E3C08A),
                                Modifier
                                    .size(d * 0.58f)
                                    .graphicsLayer { rotationZ = deg },
                            )
                        }
                    }
                }

                if (t == null) {
                    Text(
                        text = if (Music.hasSession()) "上次听到" else "还没有播放",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    Text(
                        text = if (Music.hasSession()) Music.sessionTitle() else "去音乐库选一首",
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (Music.hasSession()) {
                            IconBtn(AppIcons.PLAY, 34.dp, accent = true, lightGlyph = true) { toggle() }
                        }
                        IconBtn(AppIcons.MORE, 24.dp) { root.push(MusicMoreScreen(root)) }
                    }
                } else {
                    Text(
                        text = t.title,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFF6F7FA),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    // 播放中一律显示歌手·时长：旧错误残留不该盖住正在响的歌
                    val err = Music.error()
                    val showErr = err != null && !Music.playing() && !Music.preparing()
                    Text(
                        text = if (showErr) "无法播放：$err" else t.sub(),
                        fontSize = 8.5.sp,
                        color = if (showErr) Color(0xFFFFB4AB) else Color(0xFFAAB1BD),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    // 进度条：拖动跳转
                    val dur = max(1, Music.duration())
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(19.dp)
                            .padding(horizontal = 10.dp)
                            .pointerInput(route, dur) {
                                detectDragGestures(
                                    onDragStart = { pos ->
                                        dragging = true
                                        dragMs = (pos.x / size.width).coerceIn(0f, 1f) * dur
                                    },
                                    onDrag = { change, _ ->
                                        dragMs = (change.position.x / size.width).coerceIn(0f, 1f) * dur
                                        change.consume()
                                    },
                                    onDragEnd = {
                                        dragging = false
                                        Music.seekTo(dragMs.toInt())
                                        rev++
                                    },
                                    onDragCancel = { dragging = false },
                                )
                            },
                    ) {
                        val pos = if (dragging) dragMs.toInt() else Music.position()
                        val frac = (pos / dur.toFloat()).coerceIn(0f, 1f)
                        val accent = MaterialTheme.colorScheme.primary
                        Canvas(Modifier.matchParentSize()) {
                            val cy = size.height / 2f
                            val w = size.width
                            val barH = 3.dp.toPx()
                            drawRoundRect(
                                Color(0x33FFFFFF),
                                Offset(0f, cy - barH / 2f),
                                Size(w, barH),
                                androidx.compose.ui.geometry.CornerRadius(barH / 2f),
                            )
                            if (w * frac > 1f) {
                                drawRoundRect(
                                    accent,
                                    Offset(0f, cy - barH / 2f),
                                    Size(w * frac, barH),
                                    androidx.compose.ui.geometry.CornerRadius(barH / 2f),
                                )
                            }
                            drawCircle(Color.White, 3.2.dp.toPx(), Offset(w * frac, cy))
                        }
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val pos = if (dragging) dragMs.toInt() else Music.position()
                        Text(Music.posText(pos.toLong()), fontSize = 8.sp, color = Color(0xFF9AA2AF))
                        Text(Music.durText(dur.toLong()), fontSize = 8.sp, color = Color(0xFF9AA2AF))
                    }

                    // 主控：上一首 / 播放暂停 / 下一首
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconBtn(AppIcons.PREV, 25.dp) { Music.prev(ctx); rev++ }
                        IconBtn(
                            if (Music.playing()) AppIcons.PAUSE else AppIcons.PLAY,
                            34.dp,
                            accent = true,
                            lightGlyph = true,
                        ) { toggle() }
                        IconBtn(AppIcons.NEXT, 25.dp) { Music.next(ctx); rev++ }
                    }
                }
            }

            // 副控沿弧摆放 5 个功能键（歌词 / 收藏 / 模式 / 定时 / 更多），不与底部返回胶囊重叠
            if (t != null) {
                val track = t
                BottomArcBar(
                    count = 5,
                    modifier = Modifier.fillMaxSize(),
                    inset = 40.dp,
                    spreadDeg = 54f,
                ) { i ->
                    when (i) {
                        0 -> IconBtn(AppIcons.LIST, 22.dp, desc = "歌词") { showLyrics = true }
                        1 -> IconBtn(
                            AppIcons.HEART,
                            22.dp,
                            tint = if (Music.isFav(track.path)) Color(0xFFF0879B)
                            else MaterialTheme.colorScheme.onSurface,
                        ) {
                            val now = Music.toggleFav(track.path)
                            root.toast(if (now) "已收藏" else "已取消收藏")
                            rev++
                        }
                        2 -> IconBtn(
                            AppIcons.REPEAT,
                            22.dp,
                            tint = if (Music.mode() == Music.SHUFFLE) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                        ) {
                            Music.cycleMode()
                            root.toast(Music.MODE_T[Music.mode()])
                            rev++
                        }
                        3 -> IconBtn(
                            AppIcons.CLOCK,
                            22.dp,
                            tint = if (Music.sleepActive()) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                        ) {
                            val m = Music.cycleSleep()
                            root.toast(if (m <= 0) "睡眠定时已关闭" else "将在 $m 分钟后暂停")
                            rev++
                        }
                        else -> IconBtn(AppIcons.MORE, 22.dp) { root.push(MusicMoreScreen(root)) }
                    }
                }
            }

            // 明确可点的底部「返回」胶囊：按它、按返回键或右滑都能退出播放页
            BackPill(
                onClick = { root.onBack() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp),
            )
        }
        PageClock(modifier = Modifier.align(Alignment.TopCenter))
        if (stamp == -1) return@Box
    }
}

/** 歌词页：按当前播放时间高亮并自动滚动，点某一句可跳到该时间点。 */
@Composable
private fun BoxScope.LyricsView(
    track: Music.Track,
    onSeek: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val lines = remember(track.path) { lyricsOf(track.path) }
    val pos = Music.position()
    val cur = lyricIndex(lines, pos)
    val listState = rememberLazyListState()

    LaunchedEffect(cur) {
        if (cur >= 0) listState.animateScrollToItem(cur)
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(top = 26.dp, bottom = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "歌词",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
        Text(
            text = track.title,
            fontSize = 9.sp,
            color = Color(0xFFAAB1BD),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        if (lines.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = "暂无歌词\n把同名 .lrc 文件放在音乐旁边即可显示",
                    fontSize = 10.sp,
                    color = Color(0xFFAAB1BD),
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(lines, key = { i, l -> "$i-${l.timeMs}" }) { i, line ->
                    val active = i == cur
                    Text(
                        text = line.text,
                        fontSize = if (active) 12.sp else 10.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        color = if (active) Color.White else Color(0x99C6CDD8),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSeek(line.timeMs) }
                            .padding(vertical = 2.dp),
                    )
                }
            }
        }
    }
    LazyScrollBar(listState) { _ -> }
    BackPill(
        onClick = onBack,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 4.dp),
    )
}

@Composable
private fun IconBtn(
    glyph: Int,
    size: androidx.compose.ui.unit.Dp,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    accent: Boolean = false,
    lightGlyph: Boolean = false,
    desc: String? = null,
    onClick: () -> Unit,
) {
    val glass = glassActive(accent)
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .glassBackground(glass)
            .background(
                if (glass) Color.Transparent
                else if (accent) MaterialTheme.colorScheme.primary
                else Color(0x33FFFFFF),
            )
            .clickable(onClick = onClick)
            .semantics { if (desc != null) contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        val gTint = when {
            lightGlyph -> Color(0xFF0D1420)
            accent -> MaterialTheme.colorScheme.onPrimary
            else -> tint
        }
        if (glyph == T.Icons.BACK || glyph == T.Icons.CHECK) {
            LegacyGlyph(glyph, gTint, Modifier.size(size * 0.46f))
        } else {
            QiyiIcon(glyph, gTint, Modifier.size(size * 0.56f))
        }
    }
}
