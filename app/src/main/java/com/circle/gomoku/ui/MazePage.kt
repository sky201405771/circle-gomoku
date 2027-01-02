package com.circle.gomoku.ui

import android.content.Context
import android.graphics.Paint
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.geometry.RoundRect as ComposeRoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.circle.gomoku.Maze
import com.circle.gomoku.RootView
import com.circle.gomoku.RouteMaze
import com.circle.gomoku.Settings
import com.circle.gomoku.Sfx
import com.circle.gomoku.Store
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private const val CAL_NEED = 36
private const val CAL_TIMEOUT = 14000L

/** 传感器状态放在普通对象里，由 30fps 的帧循环统一触发重组，避免每个传感器事件都重绘。 */
private class MazeHold {
    var tiltX = 0f
    var tiltY = 0f
    var zeroX = 0f
    var zeroY = 0f
    var calGood = 0
    var calSumX = 0f
    var calSumY = 0f
    var calStartAt = 0L
    var calib = true
    var noSensor = false
    var startAt = 0L
    var endAt = 0L
}

/**
 * 重力迷宫：迷宫生成与小球物理沿用 [Maze]，加速度计校准逻辑照搬旧版，
 * 画面与外壳换成 Compose + 官方组件。
 */
@Composable
fun MazePage(root: RootView, route: RouteMaze) {
    val ctx = LocalContext.current
    val hold = remember(route) { MazeHold() }
    var level by remember(route) { mutableIntStateOf(max(0, min(3, Settings.mazeLevel))) }
    var rev by remember { mutableIntStateOf(0) }
    var full by remember { mutableStateOf(false) }
    var maze by remember(route) { mutableStateOf(Maze(9 + level * 2, System.nanoTime() + level * 7919L)) }

    fun sizeFor(l: Int) = 9 + l * 2

    fun beginCalibration() {
        hold.calib = true
        hold.calGood = 0
        hold.calSumX = 0f
        hold.calSumY = 0f
        hold.calStartAt = SystemClock.uptimeMillis()
        hold.tiltX = 0f
        hold.tiltY = 0f
        hold.zeroX = 0f
        hold.zeroY = 0f
    }

    fun finishCalibration(ok: Boolean) {
        if (!hold.calib) return
        hold.calib = false
        if (ok && hold.calGood > 0) {
            hold.zeroX = hold.calSumX / hold.calGood
            hold.zeroY = hold.calSumY / hold.calGood
        } else {
            hold.zeroX = 0f
            hold.zeroY = 0f
        }
        hold.tiltX = 0f
        hold.tiltY = 0f
        hold.startAt = SystemClock.uptimeMillis()
        hold.endAt = 0L
        if (ok) Sfx.tap()
        rev++
    }

    fun newMaze() {
        maze = Maze(sizeFor(level), System.nanoTime() + level * 7919L)
        hold.startAt = SystemClock.uptimeMillis()
        hold.endAt = 0L
        hold.tiltX = 0f
        hold.tiltY = 0f
        rev++
    }

    fun nextLevel() {
        level = (level + 1) % 4
        Settings.mazeLevel = level
        Store.setInt("mazeLevel", level)
        newMaze()
        Sfx.tap()
    }

    // 传感器
    DisposableEffect(route) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val acc = try {
            sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        } catch (t: Throwable) {
            null
        }
        if (sm == null || acc == null) {
            hold.noSensor = true
            hold.calib = false
            hold.startAt = SystemClock.uptimeMillis()
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent?) {
                if (e == null || e.sensor?.type != Sensor.TYPE_ACCELEROMETER) return
                if (e.values.size < 3) return
                val nx = -e.values[0] / 9.81f
                val ny = e.values[1] / 9.81f
                if (hold.calib) {
                    val flat = hypot(nx, ny)
                    val ok = flat < 0.20f && abs(e.values[2]) > 6.0f
                    hold.tiltX = hold.tiltX * 0.70f + nx * 0.30f
                    hold.tiltY = hold.tiltY * 0.70f + ny * 0.30f
                    hold.calGood = if (ok) hold.calGood + 1 else max(0, hold.calGood - 3)
                    if (ok) {
                        hold.calSumX += nx
                        hold.calSumY += ny
                    }
                    if (hold.calGood >= CAL_NEED) finishCalibration(true)
                    return
                }
                hold.tiltX = hold.tiltX * 0.80f + (nx - hold.zeroX) * 0.20f
                hold.tiltY = hold.tiltY * 0.80f + (ny - hold.zeroY) * 0.20f
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (sm != null && acc != null) {
            try {
                sm.registerListener(listener, acc, SensorManager.SENSOR_DELAY_GAME)
            } catch (t: Throwable) {
                hold.noSensor = true
            }
        }
        beginCalibration()
        if (hold.noSensor) hold.calib = false

        onDispose {
            try {
                sm?.unregisterListener(listener)
            } catch (t: Throwable) {
            }
        }
    }

    // 帧循环：校准超时、推动小球、刷新计时
    LaunchedEffect(route, maze) {
        var last = 0L
        while (true) {
            delay(16)
            val now = SystemClock.uptimeMillis()
            if (hold.calib) {
                if (now - hold.calStartAt > CAL_TIMEOUT) finishCalibration(false)
                rev++
                continue
            }
            if (last == 0L) last = now
            val dt = ((now - last) / 1000f).coerceAtMost(0.06f)
            last = now
            if (!maze.done) {
                var tx = hold.tiltX
                var ty = hold.tiltY
                val m = hypot(tx, ty)
                if (m > 1f) {
                    tx /= m
                    ty /= m
                }
                maze.step(curve(tx) * 12.5f, curve(ty) * 12.5f, dt)
                if (maze.done) {
                    hold.endAt = now
                    Sfx.win()
                }
            }
            rev++
        }
    }

    fun elapsed(): Long {
        if (hold.startAt == 0L) return 0
        val e = if (hold.endAt > 0) hold.endAt else SystemClock.uptimeMillis()
        return max(0, e - hold.startAt)
    }

    BackHandler {
        if (full) full = false else root.onBack()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(LocalPageBg.current),
    ) {
        if (hold.calib) {
            // 订阅帧循环的 rev：否则校准页不重组，水平仪/进度环不动、点跳过也没反应
            val calStamp = rev
            if (calStamp < 0) return@Box
            // 校准页：水平仪 + 进度环 + 跳过
            Box(
                Modifier.fillMaxSize(),
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val rad = min(size.width * 0.27f, size.height * 0.17f)
                    val cy = size.height * 0.50f
                    val dx = (hold.tiltX * 3f).coerceIn(-1f, 1f)
                    val dy = (hold.tiltY * 3f).coerceIn(-1f, 1f)
                    val flat = hypot(dx, dy) < 0.20f
                    drawCircle(Color(0xFF2E2E36), rad, Offset(cx, cy), style = Stroke(1.5.dp.toPx()))
                    drawCircle(Color(0xFF3C3C46), rad * 0.20f, Offset(cx, cy), style = Stroke(1.2.dp.toPx()))
                    drawLine(Color(0xFF26262C), Offset(cx - rad, cy), Offset(cx + rad, cy), 1f)
                    drawLine(Color(0xFF26262C), Offset(cx, cy - rad), Offset(cx, cy + rad), 1f)
                    val px = cx + dx * rad
                    val py = cy + dy * rad
                    drawCircle(
                        if (flat) Color(0x337BD88F) else Color(0x33F2B8B5),
                        rad * 0.22f, Offset(px, py),
                    )
                    drawCircle(
                        if (flat) Color(0xFF7BD88F) else Color(0xFFF28B82),
                        rad * 0.10f, Offset(px, py),
                    )
                    // 进度环
                    val pr = rad + 8.dp.toPx()
                    drawCircle(Color(0xFF232329), pr, Offset(cx, cy), style = Stroke(3.dp.toPx()))
                    val p = min(1f, hold.calGood / CAL_NEED.toFloat())
                    if (p > 0.002f) {
                        drawArc(
                            color = Color(0xFF7BD88F),
                            startAngle = -90f, sweepAngle = 360f * p, useCenter = false,
                            topLeft = Offset(cx - pr, cy - pr),
                            size = Size(pr * 2, pr * 2),
                            style = Stroke(3.dp.toPx()),
                        )
                    }
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "请将屏幕正面水平朝上",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        "保持不动，听到提示音就开始",
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                val flatNow = hypot(hold.tiltX * 3f, hold.tiltY * 3f) < 0.20f
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        if (flatNow) "已放平，保持住…" else "把表面朝上，别戴在手腕上测",
                        fontSize = 9.sp,
                        color = if (flatNow) Color(0xFF7BD88F)
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val glassBtn = glassActive()
                    Box(
                        Modifier
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(50))
                            .glassBackground(glassBtn)
                            .background(
                                if (glassBtn) Color.Transparent
                                else MaterialTheme.colorScheme.surfaceContainerHigh,
                            )
                            .clickable { finishCalibration(false) }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(
                            "跳过校准",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            return@Box
        }

        Column(Modifier.fillMaxSize()) {
            if (!full) {
                CircleSafeTopBar(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 23.dp),
                    centerY = 34.5.dp,
                    margin = 6.dp,
                ) { safeW ->
                    val dense = safeW < 150.dp
                    val fs = if (dense) 8.sp else 9.sp
                    val pad = if (dense) 5.dp else 7.dp
                    SmallChip(if (maze.done) "通关" else fmtTime(elapsed()), fs, pad) { }
                    SmallChip(if (hold.noSensor) "无感应" else "倾斜", fs, pad) { }
                    SmallChip("全屏", fs, pad) { full = true }
                    SmallChip("重开", fs, pad) {
                        hold.startAt = 0
                        newMaze()
                        Sfx.tap()
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(
                        start = if (full) 38.dp else 6.dp,
                        end = if (full) 38.dp else 6.dp,
                        top = if (full) 30.dp else 2.dp,
                        bottom = if (full) 36.dp else 38.dp,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                val cur = maze
                val stamp = rev
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(enabled = cur.done) { nextLevel() },
                ) {
                    val side = min(size.width, size.height)
                    val l = (size.width - side) / 2f
                    val t = (size.height - side) / 2f
                    val board = Rect(l, t, l + side, t + side)
                    val cell = side / cur.n
                    val rad = side * 0.10f
                    val path = Path().apply {
                        addRoundRect(
                            ComposeRoundRect(
                                rect = board,
                                cornerRadius = CornerRadius(rad, rad),
                            )
                        )
                    }
                    clipPath(path) {
                        drawRect(Color(0xE6111114), Offset(l, t), Size(side, side))
                        // 墙
                        val w = max(1f, cell * 0.06f)
                        for (r in 0 until cur.n) {
                            for (c0 in 0 until cur.n) {
                                if (!cur.wall(r, c0)) continue
                                val x0 = l + c0 * cell
                                val y0 = t + r * cell
                                drawRoundRect(
                                    color = Color(0xFF2E2E36),
                                    topLeft = Offset(x0 + w * 0.4f, y0 + w * 0.4f),
                                    size = Size(cell - w * 0.8f, cell - w * 0.8f),
                                    cornerRadius = CornerRadius(max(1f, cell * 0.14f)),
                                )
                            }
                        }
                        // 终点
                        val gx = l + (cur.goalC() + 0.5f) * cell
                        val gy = t + (cur.goalR() + 0.5f) * cell
                        val gr = cell * 0.34f
                        drawCircle(Color(0x267BD88F), gr * 2.05f, Offset(gx, gy))
                        drawCircle(Color(0xFF06110B), gr, Offset(gx, gy))
                        drawCircle(Color(0xFF7BD88F), gr, Offset(gx, gy), style = Stroke(max(1.2f, cell * 0.06f)))
                        drawCircle(Color(0xFF2E7D4F), gr * 0.40f, Offset(gx, gy))
                        // 小球
                        val bx = l + cur.bx * cell
                        val by = t + cur.by * cell
                        val br = cell * 0.33f
                        drawCircle(Color(0x33A8C7FA), br * 1.62f, Offset(bx, by))
                        drawCircle(Color(0x44000000), br, Offset(bx + br * 0.18f, by + br * 0.24f))
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.White, Color(0xFFE6F0FF), Color(0xFF7FA8E8)),
                                center = Offset(bx - br * 0.34f, by - br * 0.38f),
                                radius = br * 1.45f,
                            ),
                            radius = br, center = Offset(bx, by),
                        )
                        drawCircle(Color(0xE6FFFFFF), br, Offset(bx, by), style = Stroke(max(1f, cell * 0.045f)))
                        drawCircle(Color(0x99FFFFFF), br * 0.26f, Offset(bx - br * 0.32f, by - br * 0.36f))
                    }
                    if (stamp < 0) return@Canvas
                }

                if (cur.done) {
                    Column(
                        Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xF02A4A34))
                            .clickable { nextLevel() }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            "通关 · ${fmtTime(elapsed())}",
                            fontSize = 13.sp,
                            color = Color(0xFFA8E6B8),
                        )
                        Text(
                            "点一下进入第 ${level + 2} 关",
                            fontSize = 9.sp,
                            color = Color(0xFF7FBF95),
                        )
                    }
                }
            }
        }

        PageClock(modifier = Modifier.align(Alignment.TopCenter))

        if (!full) {
            BackPill(
                onClick = { root.onBack() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp),
            )
        } else {
            BackPill(
                onClick = { full = false },
                label = "退出全屏",
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp),
            )
        }
    }
}

@Composable
private fun SmallChip(text: String, fs: TextUnit = 9.sp, pad: Dp = 7.dp, onClick: () -> Unit) {
    val glass = glassActive()
    Box(
        Modifier
            .height(23.dp)
            .clip(RoundedCornerShape(50))
            .glassBackground(glass)
            .background(
                if (glass) Color.Transparent
                else MaterialTheme.colorScheme.surfaceContainerHigh,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = pad),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = fs,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

private fun curve(v: Float): Float {
    val d = 0.05f
    val a = abs(v)
    if (a < d) return 0f
    val t = min(1f, (a - d) / (1f - d))
    return (if (v > 0) 1f else -1f) * t
}

private fun fmtTime(ms: Long): String {
    val s = max(0, ms / 1000)
    return String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60)
}
