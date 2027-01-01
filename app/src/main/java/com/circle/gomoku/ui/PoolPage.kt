package com.circle.gomoku.ui

import android.graphics.Paint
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.circle.gomoku.Pool
import com.circle.gomoku.RootView
import com.circle.gomoku.RoutePool
import com.circle.gomoku.Rules
import com.circle.gomoku.Sfx
import com.circle.gomoku.Store
import com.circle.gomoku.T
import com.circle.gomoku.TextScreen
import kotlinx.coroutines.delay
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 台球：物理与规则全部复用 [Pool]，台面、球、瞄准线用 Compose 画布重画，
 * 顶栏与底栏用官方 Wear 组件。桌面上按住拖动瞄准，松手出杆。
 */
@Composable
fun PoolPage(root: RootView, route: RoutePool) {
    val g = remember(route) { Pool() }
    var rev by remember { mutableIntStateOf(0) }
    var aiming by remember { mutableStateOf(false) }
    var aimStart by remember { mutableStateOf(Offset.Zero) }
    var aimCur by remember { mutableStateOf(Offset.Zero) }
    var showResult by remember { mutableStateOf(false) }
    var askRestart by remember { mutableStateOf(false) }
    var bestShots by remember { mutableIntStateOf(Store.getInt("bestPool", 0)) }
    var newBest by remember { mutableStateOf(false) }
    var flashAt by remember { mutableLongStateOf(-10000L) }
    var flashX by remember { mutableStateOf(0f) }
    var flashY by remember { mutableStateOf(0f) }

    val density = LocalDensity.current
    val maxDrag = with(density) { 76.dp.toPx() }
    val minDrag = with(density) { 14.dp.toPx() }

    fun restart() {
        g.restart()
        showResult = false
        askRestart = false
        aiming = false
        newBest = false
        Sfx.tap()
        rev++
    }

    // 物理循环：只有球在动时才推进
    LaunchedEffect(route) {
        var last = 0L
        while (true) {
            delay(16)
            if (g.moving) {
                val now = android.os.SystemClock.uptimeMillis()
                val dt = if (last == 0L) 0.0167f else ((now - last) / 1000f).coerceIn(0.004f, 0.05f)
                last = now
                val pocket = g.step(dt)
                if (pocket) {
                    Sfx.place(false)
                    flashAt = now
                    // 闪光位置会在绘制时再按桌面比例换算（这里先存世界坐标的临时值）
                    flashX = g.pocketX
                    flashY = g.pocketY
                }
                if (!g.moving && g.won) {
                    showResult = true
                    Sfx.win()
                    if (bestShots == 0 || g.shots < bestShots) {
                        bestShots = g.shots
                        newBest = true
                        Store.setInt("bestPool", bestShots)
                    }
                }
                rev++
            } else {
                last = 0L
            }
        }
    }

    BackHandler { root.onBack() }

    Box(
        Modifier
            .fillMaxSize()
            .background(LocalPageBg.current),
    ) {
        Column(Modifier.fillMaxSize().padding(bottom = 58.dp)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 23.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "台球",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val sub = if (g.won) "全部清台 · ${g.shots} 杆"
                else "剩 ${g.targetsLeft()}/${g.targetsTotal()} 球 · ${g.shots} 杆" +
                    if (g.fouls > 0) " · 犯规 ${g.fouls}" else ""
                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(route) {
                            detectDragGestures(
                                onDragStart = { pos ->
                                    if (g.idle() && !showResult && !askRestart) {
                                        aiming = true
                                        aimStart = pos
                                        aimCur = pos
                                    }
                                },
                                onDrag = { change, drag ->
                                    if (aiming) {
                                        aimCur += drag
                                        change.consume()
                                    }
                                },
                                onDragEnd = {
                                    if (aiming) {
                                        val dx = aimCur.x - aimStart.x
                                        val dy = aimCur.y - aimStart.y
                                        val len = sqrt(dx * dx + dy * dy)
                                        if (len > minDrag && g.idle()) {
                                            val p = min(1f, len / maxDrag)
                                            g.shoot(atan2(dy, dx), p)
                                            Sfx.tap()
                                        }
                                        aiming = false
                                        rev++
                                    }
                                },
                                onDragCancel = { aiming = false },
                            )
                        },
                ) {
                    val stamp = rev
                    val geom = poolGeom(size.width, size.height,
                        with(density) { 6.dp.toPx() },
                        with(density) { 10.dp.toPx() },
                        with(density) { 5.dp.toPx() })
                    val table = geom.table
                    val tw = table.width
                    val th = table.height
                    val r = Pool.R / Pool.W * tw
                    val sx = { wx: Float -> table.left + wx / Pool.W * tw }
                    val sy = { wy: Float -> table.top + wy / Pool.H * th }

                    // 木框
                    drawRoundRect(
                        color = Color(0xFF3B2A1D),
                        topLeft = Offset(table.left - geom.framePad, table.top - geom.framePad),
                        size = Size(tw + geom.framePad * 2, th + geom.framePad * 2),
                        cornerRadius = CornerRadius(geom.framePad * 1.1f),
                    )
                    // 台面
                    drawRoundRect(
                        color = Color(0xFF14512F),
                        topLeft = table.topLeft,
                        size = Size(tw, th),
                        cornerRadius = CornerRadius(geom.framePad * 0.45f),
                    )

                    // 袋口 + 目标袋高亮
                    val aimed = aimedPocket(g, aiming, aimStart, aimCur, minDrag)
                    val pr = Pool.POCKET / Pool.W * tw
                    Pool.POCKETS.forEachIndexed { i, p ->
                        val px = sx(p[0])
                        val py = sy(p[1])
                        drawCircle(Color(0xFF2A1B10), pr * 1.12f, Offset(px, py))
                        drawCircle(Color(0xFF060606), pr, Offset(px, py))
                        if (i == aimed) {
                            drawCircle(
                                Color(0xE6FFD98A), pr * 1.16f, Offset(px, py),
                                style = Stroke(width = 1.6.dp.toPx()),
                            )
                        }
                    }

                    // 开球线
                    val lineX = sx(Pool.CUE_X)
                    drawLine(
                        Color(0x22FFFFFF), Offset(lineX, table.top + 1f),
                        Offset(lineX, table.bottom - 1f), strokeWidth = 1f,
                    )

                    // 球
                    for (b in g.balls) {
                        if (b.`in`) continue
                        val x = sx(b.x)
                        val y = sy(b.y)
                        if (b.id == 0) {
                            drawCircle(Color(0xFFF7F7F2), r, Offset(x, y))
                        } else {
                            drawCircle(Color(g.colorOf(b.id)), r, Offset(x, y))
                            if (r > 6.dp.toPx()) {
                                drawCircle(Color(0xFFF7F7F2), r * 0.52f, Offset(x, y))
                                drawIntoCanvas { c ->
                                    val fs = r * 0.86f
                                    T.text(c.nativeCanvas, b.id.toString(), x, y + fs * 0.36f,
                                        fs, 0xFF1A1A1A.toInt(), true, Paint.Align.CENTER)
                                }
                            }
                        }
                        // 顶部高光
                        drawCircle(
                            Color(0x44FFFFFF), r * 0.42f,
                            Offset(x - r * 0.30f, y - r * 0.34f),
                        )
                    }

                    // 落袋闪光
                    val now = android.os.SystemClock.uptimeMillis()
                    if (now - flashAt < 260) {
                        val k = 1f - (now - flashAt) / 260f
                        drawCircle(
                            Color(1f, 1f, 1f, alpha = (0.40f * k).coerceIn(0f, 1f)),
                            r * (1.2f + 1.4f * (1 - k)),
                            Offset(sx(flashX), sy(flashY)),
                        )
                    }

                    // 瞄准线 / 幽灵球 / 球杆
                    if (aiming && g.idle()) {
                        val dx = aimCur.x - aimStart.x
                        val dy = aimCur.y - aimStart.y
                        val len = sqrt(dx * dx + dy * dy)
                        if (len >= 10.dp.toPx()) {
                            val ux = dx / len
                            val uy = dy / len
                            val p = min(1f, len / maxDrag)
                            val ang = atan2(dy, dx)
                            val prd = g.predict(ang)
                            val x0 = sx(g.cue.x)
                            val y0 = sy(g.cue.y)
                            val gx = sx(prd.gx)
                            val gy = sy(prd.gy)

                            val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()), 0f)
                            drawLine(
                                Color(0xCCFFFFFF),
                                Offset(x0 + ux * r * 1.4f, y0 + uy * r * 1.4f),
                                Offset(gx, gy),
                                strokeWidth = 1.4.dp.toPx(),
                                cap = StrokeCap.Round,
                                pathEffect = dash,
                                )
                            if (prd.hitBall) {
                                drawCircle(Color(0x99FFFFFF), r, Offset(gx, gy),
                                    style = Stroke(width = 1.1.dp.toPx()))
                                drawCircle(Color(0x99FFFFFF), r * 0.18f, Offset(gx, gy),
                                    style = Stroke(width = 1.1.dp.toPx()))
                                // 目标球去向
                                val tl = tw * (0.13f + 0.09f * p)
                                val bx = sx(prd.bx)
                                val by = sy(prd.by)
                                val ex = bx + prd.tx * tl
                                val ey = by + prd.ty * tl
                                drawLine(Color(0xCCFFD98A), Offset(bx, by), Offset(ex, ey),
                                    strokeWidth = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(
                                        floatArrayOf(4.dp.toPx(), 4.dp.toPx()), 0f))
                                drawCircle(Color(0xCCFFD98A), 2.dp.toPx(), Offset(ex, ey))
                            } else {
                                drawCircle(Color(0x99FFFFFF), 2.6.dp.toPx(), Offset(gx, gy),
                                    style = Stroke(width = 1.1.dp.toPx()))
                            }

                            // 球杆
                            val back = tw * (0.08f + 0.14f * p)
                            clipRect(table.left, table.top, table.right, table.bottom) {
                                drawLine(
                                    Color(0xFFC9A468),
                                    Offset(x0 - ux * r * 1.6f, y0 - uy * r * 1.6f),
                                    Offset(x0 - ux * (r * 1.6f + back), y0 - uy * (r * 1.6f + back)),
                                    strokeWidth = 2.4.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                            }

                            // 母球提示圈
                            drawCircle(Color(0x88FFFFFF), r * 1.45f, Offset(x0, y0),
                                style = Stroke(width = 1.1.dp.toPx(), pathEffect = dash))

                            // 力度条
                            val barTop = geom.barTop
                            val barW = tw * 0.46f
                            val barH = geom.barH
                            val bx0 = table.left + (tw - barW) / 2f
                            drawRoundRect(Color(0x33FFFFFF), Offset(bx0, barTop),
                                Size(barW, barH), CornerRadius(barH / 2f))
                            val bcol = if (p < 0.45f) Color(0xFF81C995)
                            else if (p < 0.78f) Color(0xFFFDD663) else Color(0xFFF28B82)
                            drawRoundRect(bcol, Offset(bx0, barTop),
                                Size(barW * p, barH), CornerRadius(barH / 2f))
                        }
                    }
                    if (stamp < 0) return@Canvas
                }
            }

        }

        // 底栏沿圆弧摆，圆屏边角不裁切
        BottomArcBar(
            count = 3,
            modifier = Modifier.fillMaxSize(),
            inset = 30.dp,
            spreadDeg = 48f,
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
                1 -> PoolBtn("重开", Modifier.width(44.dp)) {
                    if (g.shots > 0 && !g.won) askRestart = true else restart()
                }
                else -> PoolBtn("玩法", Modifier.width(44.dp)) {
                    root.push(TextScreen(root, "台球 · 玩法", Rules.pool()))
                }
            }
        }

        PageClock(modifier = Modifier.align(Alignment.TopCenter))

        if (askRestart && !showResult) {
            AlertDialog(
                visible = true,
                onDismissRequest = { askRestart = false },
                title = { Text("重新开球？") },
                text = { Text("这一局的杆数会清空") },
                confirmButton = {
                    Button(onClick = { restart() }) { Text("重开") }
                },
                dismissButton = {
                    Button(onClick = { askRestart = false }) { Text("取消") }
                },
            )
        }

        if (showResult) {
            AlertDialog(
                visible = true,
                onDismissRequest = { },
                title = { Text("清台") },
                text = {
                    Text(
                        "${g.shots} 杆 · 犯规 ${g.fouls}" +
                            if (newBest) "\n最少杆纪录 $bestShots" else "",
                    )
                },
                confirmButton = {
                    Button(onClick = { restart() }) { Text("再来一局") }
                },
                dismissButton = {
                    Button(onClick = { root.onBack() }) { Text("返回") }
                },
            )
        }
    }
}

@Composable
private fun PoolBtn(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val glass = glassActive()
    Box(
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(50))
            .glassBackground(glass)
            .background(
                if (glass) Color.Transparent
                else MaterialTheme.colorScheme.surfaceContainerHigh,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
    }
}

/** 桌面几何：木框、台面、下方力度条的位置。 */
private data class PoolGeom(
    val table: Rect,
    val framePad: Float,
    val barTop: Float,
    val barH: Float,
)

private fun poolGeom(w: Float, h: Float, pad: Float, barH: Float, barGap: Float): PoolGeom {
    val availH = h - pad * 2f - barH - barGap
    val availW = w - pad * 2f
    var tw = min(availW, availH * 2f * 0.96f)
    if (tw < 40f) tw = 40f
    val th = tw / 2f
    val l = (w - tw) / 2f
    val t = pad + (availH - th) / 2f
    return PoolGeom(
        table = Rect(l, t, l + tw, t + th),
        framePad = tw * 0.028f,
        barTop = t + th + pad * 1.2f,
        barH = barH,
    )
}

private fun aimedPocket(g: Pool, aiming: Boolean, start: Offset, cur: Offset, minDrag: Float): Int {
    if (!aiming || !g.idle()) return -1
    val dx = cur.x - start.x
    val dy = cur.y - start.y
    if (dx * dx + dy * dy < minDrag * minDrag) return -1
    val pr = g.predict(atan2(dy, dx))
    if (!pr.hitBall) return -1
    var best = -1
    var bestDot = 0.985f
    for (i in Pool.POCKETS.indices) {
        val px = Pool.POCKETS[i][0] - pr.bx
        val py = Pool.POCKETS[i][1] - pr.by
        val d = sqrt(px * px + py * py)
        if (d < 1e-3f) continue
        val dot = (px * pr.tx + py * pr.ty) / d
        if (dot > bestDot) {
            bestDot = dot
            best = i
        }
    }
    return best
}
