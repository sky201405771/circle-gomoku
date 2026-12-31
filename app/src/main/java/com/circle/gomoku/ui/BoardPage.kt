package com.circle.gomoku.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.circle.gomoku.AppIcons
import com.circle.gomoku.BoardScreen
import com.circle.gomoku.Games
import com.circle.gomoku.RootView
import com.circle.gomoku.T
import kotlin.math.max
import kotlin.math.min

/** 棋盘视图状态：缩放与平移，手势过程中整体替换，避免每帧重启手势检测。 */
private data class BoardView(val zoom: Float = 1f, val pan: Offset = Offset.Zero)

/**
 * 棋类对局页（五子棋 / 围棋 / 象棋 / 井字棋）：官方 Wear 组件做状态栏、控制栏与结果弹窗，
 * 盘面用 Compose 画布直接调用旧 [com.circle.gomoku.Board.draw]，
 * 规则、AI、悔棋、托管、存档与战绩全部沿用旧逻辑。
 */
@Composable
fun BoardPage(root: RootView, bs: BoardScreen) {
    BackHandler { root.onBack() }
    val board = bs.board
    val view = remember(bs) { mutableStateOf(BoardView()) }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(Modifier.fillMaxSize()) {
            // 顶部：状态（轮流 / 思考中 / 提子数）
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = bs.statusText(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }

            // 盘面：双指捏合缩放，放大后单指拖动平移，单击落子
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(bs) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val start = down.position
                                val c = Offset(size.width / 2f, size.height / 2f)
                                var last = start
                                var moved = false
                                var cur = view.value
                                var active = true
                                while (active) {
                                    val ev = awaitPointerEvent()
                                    val pressed = ev.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break
                                    if (pressed.size >= 2) {
                                        val k = ev.calculateZoom()
                                        val centroid = ev.calculateCentroid(useCurrent = true)
                                        val nz = (cur.zoom * k).coerceIn(1f, 3.5f)
                                        val fx = (centroid.x - c.x - cur.pan.x) / cur.zoom + c.x
                                        val fy = (centroid.y - c.y - cur.pan.y) / cur.zoom + c.y
                                        val np = Offset(
                                            centroid.x - c.x - (fx - c.x) * nz,
                                            centroid.y - c.y - (fy - c.y) * nz,
                                        )
                                        cur = BoardView(nz, if (nz <= 1.01f) Offset.Zero else np)
                                        moved = true
                                        ev.changes.forEach { it.consume() }
                                    } else {
                                        val ch = pressed[0]
                                        val d = ch.position - last
                                        if (d.getDistance() > 3f) {
                                            if (cur.zoom > 1.02f) {
                                                val lim = (cur.zoom - 1f) * size.width / 2f + 4f
                                                val np = Offset(
                                                    (cur.pan.x + d.x).coerceIn(-lim, lim),
                                                    (cur.pan.y + d.y).coerceIn(-lim, lim),
                                                )
                                                cur = BoardView(cur.zoom, np)
                                                moved = true
                                                ch.consume()
                                            }
                                            last = ch.position
                                        }
                                    }
                                    view.value = cur
                                    active = ev.changes.any { it.pressed }
                                }
                                if (!moved) {
                                    val area = boardArea(size.width, size.height)
                                    val ix = (start.x - c.x - cur.pan.x) / cur.zoom + c.x
                                    val iy = (start.y - c.y - cur.pan.y) / cur.zoom + c.y
                                    val g = board.gridOf(area, ix, iy)
                                    if (g != null && g.size >= 2) bs.tapCell(g[0], g[1])
                                }
                            }
                        },
                ) {
                    val v = view.value
                    val area = boardArea(size.width.toInt(), size.height.toInt())
                    val c = Offset(size.width / 2f, size.height / 2f)
                    withTransform({
                        translate(v.pan.x, v.pan.y)
                        scale(v.zoom, v.zoom, pivot = c)
                    }) {
                        drawIntoCanvas { canvas ->
                            board.draw(canvas.nativeCanvas, area, bs.hintX, bs.hintY)
                        }
                    }
                }
            }

            // 底部控制栏：返回 / 悔棋 / 停一手（围棋） / 提示 / 托管 / 重开
            val go = Games.GO == bs.gid
            val btn = if (go) 26.dp else 30.dp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CtrlButton(T.Icons.BACK, "返回", size = btn) { root.onBack() }
                CtrlButton(AppIcons.UNDO, "悔棋", size = btn) { bs.undo() }
                if (go) {
                    CtrlButton(AppIcons.ARROW, "停一手", size = btn) { bs.pass() }
                }
                CtrlButton(AppIcons.HINT, "提示", size = btn) { bs.hint() }
                CtrlButton(AppIcons.ROBOT, "托管", active = bs.hosted, size = btn) { bs.toggleHost() }
                CtrlButton(AppIcons.REFRESH, "重开", size = btn) { bs.reset() }
            }
        }

        TimeText(modifier = Modifier.align(Alignment.TopCenter))

        if (bs.showResult) {
            AlertDialog(
                visible = true,
                onDismissRequest = { },
                title = {
                    Text(
                        text = bs.endTitle.ifEmpty { "对局结束" },
                        style = MaterialTheme.typography.titleMedium,
                    )
                },
                text = {
                    Text(
                        text = bs.endSub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                confirmButton = {
                    Button(onClick = { bs.restartNow() }) { Text("再来一局") }
                },
                dismissButton = {
                    Button(onClick = { bs.leave() }) { Text("返回") }
                },
            )
        }
    }
}

@Composable
private fun CtrlButton(
    icon: Int,
    label: String,
    active: Boolean = false,
    size: Dp = 30.dp,
    onClick: () -> Unit,
) {
    val tint = if (active) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.onSecondaryContainer
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(
                if (active) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
            )
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (icon == T.Icons.BACK) {
            LegacyGlyph(T.Icons.BACK, tint, Modifier.size(size * 0.46f))
        } else {
            QiyiIcon(icon, tint, Modifier.size(size * 0.50f))
        }
    }
}

/** 棋盘区域：画布内取居中的正方形（盘面按宽度排格，正方形最稳）。 */
private fun boardArea(w: Int, h: Int): android.graphics.RectF {
    val side = max(1, min(w, h))
    val l = (w - side) / 2f
    val t = (h - side) / 2f
    return android.graphics.RectF(l, t, l + side, t + side)
}
