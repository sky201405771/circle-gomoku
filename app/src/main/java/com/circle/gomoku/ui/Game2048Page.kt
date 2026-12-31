package com.circle.gomoku.ui

import android.graphics.Paint
import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.circle.gomoku.AppIcons
import com.circle.gomoku.G2048
import com.circle.gomoku.RootView
import com.circle.gomoku.Route2048
import com.circle.gomoku.Settings
import com.circle.gomoku.Sfx
import com.circle.gomoku.Store
import com.circle.gomoku.T
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 2048：规则与 AI 全部复用 [G2048]，界面换成 Compose 画布 + 官方 Wear 组件。
 * 滑动换方向，底栏 返回 / 悔棋 / 托管 / 重开，结束弹窗用 Material 3 对话框。
 */
@Composable
fun Game2048Page(root: RootView, route: Route2048) {
    val g = remember(route) { mutableStateOf(G2048(Settings.board2048)) }
    var rev by remember { mutableIntStateOf(0) }
    var hosted by remember { mutableStateOf(false) }
    var thinking by remember { mutableStateOf(false) }
    var showResult by remember { mutableStateOf(false) }
    val undoStack = remember(route) { mutableStateListOf<G2048>() }
    val undoScore = remember(route) { mutableStateListOf<Long>() }
    var confirmAt by remember { mutableLongStateOf(0L) }
    var confirmKey by remember { mutableStateOf("") }

    fun confirmTwice(key: String): Boolean {
        val now = System.currentTimeMillis()
        if (confirmAt > 0 && now - confirmAt < 2500 && key == confirmKey) {
            confirmAt = 0
            confirmKey = ""
            return true
        }
        confirmAt = now
        confirmKey = key
        return false
    }

    fun best(): Int = Store.getInt("best2048_" + g.value.N, 0)
    fun saveBest() {
        if (g.value.score > best()) Store.setInt("best2048_" + g.value.N, g.value.score.toInt())
    }

    fun pushUndo() {
        undoStack.add(g.value.clone2())
        undoScore.add(g.value.score)
        if (undoStack.size > 30) {
            undoStack.removeAt(0)
            undoScore.removeAt(0)
        }
    }

    fun finish() {
        hosted = false
        thinking = false
        showResult = true
        Sfx.lose()
        Store.remove("live.2048")
        rev++
    }

    fun afterMove() {
        saveBest()
        rev++
        if (g.value.over) finish()
    }

    fun swipe(dir: Int) {
        if (g.value.over || thinking || hosted) return
        pushUndo()
        if (g.value.move(dir)) {
            Sfx.slide()
            afterMove()
        } else {
            undoStack.removeAt(undoStack.size - 1)
            undoScore.removeAt(undoScore.size - 1)
        }
    }

    fun undo() {
        if (thinking) return
        if (undoStack.isEmpty()) {
            root.toast("没有可悔的步")
            return
        }
        g.value = undoStack.removeAt(undoStack.size - 1)
        undoScore.removeAt(undoScore.size - 1)
        showResult = false
        Sfx.tap()
        rev++
    }

    fun restartNow() {
        showResult = false
        hosted = false
        thinking = false
        g.value.restart()
        undoStack.clear()
        undoScore.clear()
        Sfx.tap()
        rev++
    }

    fun reset() {
        if (g.value.over || showResult) {
            restartNow()
            return
        }
        if (confirmTwice("r2048")) restartNow() else root.toast("再点一次以重开")
    }

    // 托管：每次推进后 rev++，本效应重新触发，形成自动循环
    // 表冠：上转向上合、下转向下合，和手指滑动一致
    DisposableEffect(route) {
        val h = RootView.CrownHandler { n ->
            if (n >= 0.5f || n <= -0.5f) {
                swipe(if (n > 0) 2 else 0)
                rev++
            }
        }
        root.crownHandler = h
        onDispose { if (root.crownHandler === h) root.crownHandler = null }
    }

    LaunchedEffect(route, hosted, rev) {
        if (!hosted || thinking || g.value.over) return@LaunchedEffect
        thinking = true
        val snap = g.value.clone2()
        val dir = withContext(Dispatchers.Default) { G2048.bestMove(snap, 3) }
        thinking = false
        if (!hosted) return@LaunchedEffect
        if (dir < 0) {
            hosted = false
            return@LaunchedEffect
        }
        pushUndo()
        g.value.move(dir)
        Sfx.slide()
        afterMove()
        if (hosted && !g.value.over) {
            delay(110)
            rev++
        }
    }

    BackHandler {
        if (showResult) {
            saveBest()
            root.onBack()
        } else {
            saveBest()
            root.onBack()
        }
    }

    val density = LocalDensity.current
    val threshold = with(density) { 20.dp.toPx() }

    Box(
        Modifier
            .fillMaxSize()
            .background(LocalPageBg.current),
    ) {
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 25.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "2048",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val fresh = g.value
                Text(
                    text = if (thinking) "AI 思考中…"
                    else "分数 ${fresh.score} · 最高 ${max(best(), fresh.score.toInt())}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            // 棋盘：滑动换方向
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                    .pointerInput(route, hosted) {
                        var total = Offset.Zero
                        detectDragGestures(
                            onDragStart = { total = Offset.Zero },
                            onDragEnd = {
                                val dx = total.x
                                val dy = total.y
                                if (abs(dx) >= threshold || abs(dy) >= threshold) {
                                    if (abs(dx) > abs(dy)) swipe(if (dx > 0) 1 else 3)
                                    else swipe(if (dy > 0) 2 else 0)
                                }
                            },
                            onDrag = { change, drag ->
                                total += drag
                                change.consume()
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                val cur = g.value
                val stamp = rev
                Canvas(Modifier.fillMaxSize()) {
                    val side = min(size.width, size.height)
                    val l = (size.width - side) / 2f
                    val t = (size.height - side) / 2f
                    val board = RectF(l, t, l + side, t + side)
                    drawIntoCanvas { c ->
                        val nc = c.nativeCanvas
                        val rad = side * 0.055f
                        T.roundRect(nc, board, rad, 0xFF141416.toInt())

                        val pad = side * 0.025f
                        val n = cur.N
                        val cell = (side - pad * 2) / n
                        val gapPx = cell * 0.055f
                        for (y in 0 until n) {
                            for (x in 0 until n) {
                                val cl = board.left + pad + x * cell + gapPx / 2
                                val ct = board.top + pad + y * cell + gapPx / 2
                                val r = RectF(cl, ct, cl + cell - gapPx, ct + cell - gapPx)
                                val v = cur.c[y][x]
                                T.roundRect(nc, r, cell * 0.13f, if (v == 0) 0xFF212125.toInt() else tileColor(v))
                                if (v == 0) continue
                                val s = v.toString()
                                val fs = cell * (if (s.length <= 2) 0.40f else if (s.length == 3) 0.32f else 0.25f)
                                val col = if (v <= 4) 0xFFB9B9C0.toInt() else 0xFFFFFFFF.toInt()
                                T.text(nc, s, r.centerX(), r.centerY() + fs * 0.36f, fs, col, true, Paint.Align.CENTER)
                            }
                        }
                    }
                }
                if (stamp < 0) return@Box
            }

            // 底部控制：返回 / 悔棋 / 托管 / 重开
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GameCtrl(T.Icons.BACK, "返回") { saveBest(); root.onBack() }
                GameCtrl(AppIcons.UNDO, "悔棋") { undo() }
                GameCtrl(AppIcons.ROBOT, "托管", active = hosted) {
                    hosted = !hosted
                    Sfx.tap()
                    rev++
                }
                GameCtrl(AppIcons.REFRESH, "重开") { reset() }
            }
        }

        PageClock(modifier = Modifier.align(Alignment.TopCenter))

        if (showResult) {
            AlertDialog(
                visible = true,
                onDismissRequest = { },
                title = { Text("无路可走") },
                text = {
                    val cur = g.value
                    val sc = cur.score.toInt()
                    val rec = sc >= best() && sc > 0
                    Text("本局 $sc 分" + if (rec) " · 新纪录" else "")
                },
                confirmButton = {
                    Button(onClick = { restartNow() }) { Text("再来一局") }
                },
                dismissButton = {
                    Button(onClick = { saveBest(); root.onBack() }) { Text("返回") }
                },
            )
        }
    }
}

/** 紧凑图标按钮：底栏空间有限，只留图标，语义由 contentDescription 提供。 */
@Composable
private fun GameCtrl(icon: Int, label: String, active: Boolean = false, onClick: () -> Unit) {
    val tint = if (active) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.onSecondaryContainer
    val glass = glassActive(active)
    Box(
        modifier = Modifier
            .size(29.dp)
            .clip(CircleShape)
            .glassBackground(glass)
            .background(
                if (glass) Color.Transparent
                else if (active) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
            )
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (icon == T.Icons.BACK) {
            LegacyGlyph(T.Icons.BACK, tint, Modifier.size(13.dp))
        } else {
            QiyiIcon(icon, tint, Modifier.size(15.dp))
        }
    }
}

private fun tileColor(v: Int): Int = when (v) {
    2 -> 0xFF35353A.toInt()
    4 -> 0xFF3F3F46.toInt()
    8 -> 0xFF6E5B3E.toInt()
    16 -> 0xFF8A5A38.toInt()
    32 -> 0xFF9B4632.toInt()
    64 -> 0xFFA83626.toInt()
    128 -> 0xFF8E7A2E.toInt()
    256 -> 0xFF9C8A31.toInt()
    512 -> 0xFF8F9C31.toInt()
    1024 -> 0xFF5E8F45.toInt()
    2048 -> 0xFF3E8F6B.toInt()
    else -> 0xFF2F6E8F.toInt()
}
