package com.circle.gomoku.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Slider
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.circle.gomoku.AppIcons
import com.circle.gomoku.Bg
import com.circle.gomoku.BoardScreen
import com.circle.gomoku.Games
import com.circle.gomoku.Gesture
import com.circle.gomoku.RootView
import com.circle.gomoku.Settings
import com.circle.gomoku.Sfx
import com.circle.gomoku.T
import com.circle.gomoku.Tilt
import com.circle.gomoku.XqBoard
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** 棋盘视图状态：缩放与平移。 */
private data class BoardView(val zoom: Float = 1f, val pan: Offset = Offset.Zero)

/** 陀螺仪手势状态。 */
private class GyroState {
    val gs = Gesture()
    var tilt: Tilt? = null
    var on = false
}

/**
 * 棋类对局页（五子棋 / 围棋 / 象棋 / 井字棋）。
 *
 * 圆屏上按圆形安全区排布：棋盘收进内接正方形，底栏按键沿圆弧摆放，保证都能点得到；
 * 顶部保留标题、状态、计时、放大键（单击切换倍率、长按打开滑条）与手势对弈开关。
 * 规则、AI、悔棋、托管、存档、提示与结果统计全部沿用旧 [BoardScreen]。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BoardPage(root: RootView, bs: BoardScreen) {
    BackHandler { root.onBack() }
    // 订阅旧逻辑的刷新计数：AI 落子 / 结算 / 提示 / 托管等都会让它重组
    val legacyTick = LocalLegacyTick.current
    val board = bs.board
    val go = Games.GO == bs.gid
    val accent = MaterialTheme.colorScheme.primary
    val accentBg = MaterialTheme.colorScheme.primaryContainer
    val soft = MaterialTheme.colorScheme.surfaceContainerHigh
    val onSoft = MaterialTheme.colorScheme.onSurfaceVariant

    var view by remember(bs) { mutableStateOf(BoardView()) }
    var showZoom by remember(bs) { mutableStateOf(false) }
    var now by remember(bs) { mutableLongStateOf(System.currentTimeMillis()) }
    var uiStamp by remember(bs) { mutableIntStateOf(0) }
    val gyro = remember(bs) { GyroState() }
    var gestureOn by remember(bs) { mutableStateOf(false) }
    var cursorX by remember(bs) { mutableIntStateOf(-1) }
    var cursorY by remember(bs) { mutableIntStateOf(-1) }
    var armX by remember(bs) { mutableIntStateOf(-1) }
    var armY by remember(bs) { mutableIntStateOf(-1) }

    // 计时每半秒刷新一次（对局结束后停在结束时间）
    LaunchedEffect(bs) {
        while (true) {
            now = System.currentTimeMillis()
            delay(500)
        }
    }

    fun clampPan(v: BoardView, w: Float, h: Float): BoardView {
        if (v.zoom <= 1.01f) return BoardView()
        val maxX = w * (v.zoom - 1f) / 2f
        val maxY = h * (v.zoom - 1f) / 2f
        return BoardView(
            v.zoom,
            Offset(v.pan.x.coerceIn(-maxX, maxX), v.pan.y.coerceIn(-maxY, maxY)),
        )
    }

    fun setZoom(z: Float, side: Float) {
        val nz = z.coerceIn(1f, 2.6f)
        view = if (abs(nz - 1f) < 0.03f) BoardView()
        else clampPan(BoardView(nz, view.pan), side, side)
        uiStamp++
    }

    fun cycleZoom(side: Float) {
        val z = view.zoom
        val nz = when {
            z < 1.2f -> 1.4f
            z < 1.6f -> 1.9f
            z < 2.2f -> 2.5f
            else -> 1f
        }
        view = if (nz == 1f) BoardView() else clampPan(BoardView(nz, view.pan), side, side)
        uiStamp++
    }

    // ---------------- 陀螺仪手势（倾斜定点 · 握拳确认） ----------------
    fun applyGestureCursor(base: IntArray) {
        if (!gyro.on) return
        val nx = base[0] + gyro.gs.dx
        val ny = base[1] + gyro.gs.dy
        val cxg = nx.coerceIn(0, board.cols - 1)
        val cyg = ny.coerceIn(0, board.rows - 1)
        if (nx != cxg || ny != cyg) {
            base[0] += cxg - nx
            base[1] += cyg - ny
        }
        if (cxg != cursorX || cyg != cursorY) {
            cursorX = cxg
            cursorY = cyg
        }
    }

    fun gripOnCell(gx: Int, gy: Int) {
        if (board is XqBoard) {
            if (board.selX < 0) {
                if (board.tap(gx, gy)) {
                    armX = gx; armY = gy
                    Sfx.tap()
                }
            } else if (board.tap(gx, gy)) {
                armX = -1; armY = -1
                bs.session++
                bs.afterMove()
            } else {
                armX = gx; armY = gy
            }
            uiStamp++
            return
        }
        if (armX == gx && armY == gy) {
            armX = -1; armY = -1
            if (board.tap(gx, gy)) {
                bs.hintX = -1; bs.hintY = -1
                bs.session++
                bs.afterMove()
            }
        } else {
            armX = gx; armY = gy
            Sfx.tap()
        }
        uiStamp++
    }

    fun handleGrip() {
        if (bs.showResult || !gyro.on || cursorX < 0) {
            Sfx.tap()
            return
        }
        if (board.over || bs.thinking || !bs.humanTurn()) {
            Sfx.tap()
            return
        }
        gripOnCell(cursorX, cursorY)
    }

    fun stopGesture() {
        gyro.tilt?.stop()
        gyro.tilt = null
        gyro.on = false
        armX = -1
        armY = -1
        gyro.gs.reset()
        gestureOn = false
        uiStamp++
    }

    fun startGesture(announce: Boolean) {
        if (gyro.tilt != null) return
        val t = Tilt()
        val base = intArrayOf(
            if (cursorX >= 0) cursorX else board.cols / 2,
            if (cursorY >= 0) cursorY else board.rows / 2,
        )
        val ok = t.start(
            root.context,
            object : Tilt.Listener {
                override fun onTilt(relRollDeg: Float, relPitchDeg: Float) {
                    gyro.gs.setTilt(relRollDeg, relPitchDeg)
                    if (gyro.gs.update(android.os.SystemClock.uptimeMillis())) {
                        applyGestureCursor(base)
                    }
                }

                override fun onGrip(strength: Float) {
                    if (gyro.gs.grip(strength, android.os.SystemClock.uptimeMillis())) handleGrip()
                }
            },
        )
        if (!ok) {
            gyro.on = false
            gestureOn = false
            Settings.gyroOn = false
            Settings.save()
            root.toast("此设备没有可用的姿态传感器")
            return
        }
        gyro.tilt = t
        gyro.on = true
        gestureOn = true
        gyro.gs.setPointerSens(Settings.gyroPointer)
        gyro.gs.setGripSens(Settings.gyroGrip)
        gyro.gs.setSpan(board.cols, board.rows)
        base[0] = base[0].coerceIn(0, board.cols - 1)
        base[1] = base[1].coerceIn(0, board.rows - 1)
        cursorX = base[0]
        cursorY = base[1]
        armX = -1
        armY = -1
        if (announce) {
            root.toast(
                if (t.sourceType == Tilt.SRC_ROT) "倾斜定点 · 握拳选中 · 再握确认"
                else "改用" + t.source + " · 倾斜定点",
            )
        }
        uiStamp++
    }

    fun setGesture(on: Boolean) {
        Settings.gyroOn = on
        Settings.save()
        if (on) startGesture(true) else stopGesture()
        Sfx.tap()
        uiStamp++
    }

    // 进入页面时若设置里开着「手势对弈」，按旧版行为自动启动
    DisposableEffect(bs) {
        if (Settings.gyroOn) startGesture(false)
        onDispose {
            gyro.tilt?.stop()
            gyro.tilt = null
            gyro.on = false
            if (root.crownHandler != null) root.crownHandler = null
        }
    }

    // 表冠：放大 / 缩小
    DisposableEffect(bs) {
        val handler = RootView.CrownHandler { notches ->
            val step = if (showZoom) 0.05f else 0.09f
            val nz = (view.zoom + notches * step).coerceIn(1f, 2.6f)
            view = if (abs(nz - 1f) < 0.05f) BoardView()
            else clampPan(BoardView(nz, view.pan), root.w, root.h)
            uiStamp++
        }
        root.crownHandler = handler
        onDispose { if (root.crownHandler === handler) root.crownHandler = null }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(LocalPageBg.current),
    ) {
        // 棋盘背景（与主界面背景分开设置）
        if (Bg.has(true)) {
            Canvas(Modifier.fillMaxSize()) {
                if (legacyTick >= 0 || uiStamp >= 0) {
                    drawIntoCanvas { c ->
                        Bg.draw(c.nativeCanvas, true, size.width, size.height)
                    }
                }
            }
        }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val wPx = constraints.maxWidth.toFloat()
            val hPx = constraints.maxHeight.toFloat()
            val minPx = min(wPx, hPx)
            val round = Settings.roundScreen && abs(wPx - hPx) <= max(wPx, hPx) * 0.22f
            val topReserve = with(density) { 44.dp.toPx() }
            val bottomReserve = with(density) { 54.dp.toPx() }
            val side = (if (round) {
                min(minPx * 0.72f, hPx - topReserve - bottomReserve)
            } else {
                min(wPx - with(density) { 24.dp.toPx() }, hPx - topReserve - with(density) { 50.dp.toPx() })
            }).coerceAtLeast(48f)
            val cx = wPx / 2f
            val cy = (topReserve + hPx - bottomReserve) / 2f
            val area = android.graphics.RectF(cx - side / 2f, cy - side / 2f, cx + side / 2f, cy + side / 2f)

            // 盘面画布 + 手势（双指捏合缩放、放大后单指平移、单击落子）
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(bs) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val start = down.position
                            val c = Offset(cx, cy)
                            var last = start
                            var moved = false
                            var cur = view
                            var active = true
                            while (active) {
                                val ev = awaitPointerEvent()
                                val pressed = ev.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break
                                if (pressed.size >= 2) {
                                    if (bs.showResult) {
                                        ev.changes.forEach { it.consume() }
                                        continue
                                    }
                                    val k = ev.calculateZoom()
                                    val centroid = ev.calculateCentroid(useCurrent = true)
                                    val nz = (cur.zoom * k).coerceIn(1f, 2.6f)
                                    val fx = (centroid.x - c.x - cur.pan.x) / cur.zoom + c.x
                                    val fy = (centroid.y - c.y - cur.pan.y) / cur.zoom + c.y
                                    val np = Offset(
                                        centroid.x - c.x - (fx - c.x) * nz,
                                        centroid.y - c.y - (fy - c.y) * nz,
                                    )
                                    cur = if (nz <= 1.01f) BoardView()
                                    else clampPan(BoardView(nz, np), side, side)
                                    moved = true
                                    ev.changes.forEach { it.consume() }
                                } else {
                                    val ch = pressed[0]
                                    val d = ch.position - last
                                    if (d.getDistance() > 3f) {
                                        if (cur.zoom > 1.02f) {
                                            cur = clampPan(
                                                BoardView(cur.zoom, cur.pan + d),
                                                side,
                                                side,
                                            )
                                            moved = true
                                            ch.consume()
                                        }
                                        last = ch.position
                                    }
                                }
                                view = cur
                                active = ev.changes.any { it.pressed }
                            }
                            if (!moved && !showZoom) {
                                if (bs.showResult) return@awaitEachGesture
                                val ix = (start.x - cx - cur.pan.x) / cur.zoom + cx
                                val iy = (start.y - cy - cur.pan.y) / cur.zoom + cy
                                val g = board.gridOf(area, ix, iy)
                                if (g != null && g.size >= 2) {
                                    if (gestureOn) {
                                        // 手势开着时点棋盘：光标挪到点击格，作为新的倾斜基准
                                        cursorX = g[0]
                                        cursorY = g[1]
                                        gyro.gs.reset()
                                        armX = -1
                                        armY = -1
                                    }
                                    bs.tapCell(g[0], g[1])
                                    uiStamp++
                                }
                            }
                        }
                    },
            ) {
                val v = view
                val rad = with(density) { 16.dp.toPx() }
                val path = Path().apply {
                    addRoundRect(RoundRect(Rect(area.left, area.top, area.right, area.bottom), CornerRadius(rad, rad)))
                }
                clipPath(path) {
                    withTransform({
                        translate(v.pan.x, v.pan.y)
                        scale(v.zoom, v.zoom, pivot = Offset(cx, cy))
                    }) {
                        drawIntoCanvas { canvas ->
                            board.draw(canvas.nativeCanvas, area, bs.hintX, bs.hintY)
                        }
                        // 手势光标：高亮格点 + 四向刻度
                        if (gestureOn && cursorX >= 0 && cursorY >= 0) {
                            val pt = FloatArray(2)
                            board.centerOf(area, cursorX, cursorY, pt)
                            val armed = armX == cursorX && armY == cursorY
                            val r = area.width() / max(2f, max(board.cols, board.rows).toFloat()) *
                                (if (armed) 0.40f else 0.34f)
                            val col = if (armed) accent else Color.White
                            val stroke = with(density) { (if (armed) 2.2.dp else 1.6.dp).toPx() }
                            val p = Offset(pt[0], pt[1])
                            drawCircle(col, r, p, style = Stroke(stroke))
                            val armLen = r * 1.9f
                            val inner = r * 1.15f
                            drawLine(col, Offset(p.x - armLen, p.y), Offset(p.x - inner, p.y), stroke)
                            drawLine(col, Offset(p.x + inner, p.y), Offset(p.x + armLen, p.y), stroke)
                            drawLine(col, Offset(p.x, p.y - armLen), Offset(p.x, p.y - inner), stroke)
                            drawLine(col, Offset(p.x, p.y + inner), Offset(p.x, p.y + armLen), stroke)
                            drawCircle(col, with(density) { 2.2.dp.toPx() }, p)
                            if (armed) {
                                drawCircle(Color(0x44FFC74D), r * 0.66f, p)
                                val ts = with(density) { 9.5.dp.toPx() }
                                val ty = min(size.height - 1f, p.y + r + ts * 1.6f)
                                val tip = "再握一次确认"
                                val tw = T.textWidth(tip, ts, true)
                                drawIntoCanvas { c ->
                                    T.pill(
                                        c.nativeCanvas,
                                        android.graphics.RectF(
                                            p.x - tw / 2f - ts * 0.7f, ty - ts * 1.15f,
                                            p.x + tw / 2f + ts * 0.7f, ty + ts * 0.45f,
                                        ),
                                        0xCC14161A.toInt(),
                                    )
                                    T.text(
                                        c.nativeCanvas, tip, p.x, ty, ts,
                                        accent.toArgb(), true,
                                        android.graphics.Paint.Align.CENTER,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 顶部左侧：手势对弈开关
            val topY = with(density) { 34.dp.toPx() }
            val halfChord = if (round) {
                circleHalf(wPx, hPx, topY)
            } else wPx / 2f - with(density) { 14.dp.toPx() }
            val gx = cx - halfChord + with(density) { 18.dp.toPx() }
            TopRoundButton(
                modifier = Modifier.offset {
                    IntOffset((gx - 13.dp.toPx()).roundToInt(), (topY - 13.dp.toPx()).roundToInt())
                },
                glyph = T.Icons.HAND,
                active = gestureOn,
                label = if (gestureOn) "关闭手势对弈" else "手势对弈",
            ) { setGesture(!gestureOn) }

            // 顶部右侧：放大倍率键（单击切换倍率，长按打开滑条细调）
            val zx = cx + halfChord - with(density) { 18.dp.toPx() }
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset((zx - 15.dp.toPx()).roundToInt(), (topY - 15.dp.toPx()).roundToInt())
                    }
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(if (view.zoom > 1.02f) accentBg else soft)
                    .combinedClickable(
                        onClick = { cycleZoom(side) },
                        onLongClick = { showZoom = true },
                    )
                    .semantics { contentDescription = "放大棋盘" },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (view.zoom <= 1.02f) "1×"
                    else String.format(java.util.Locale.US, "%.1f×", view.zoom),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (view.zoom > 1.02f) accent else onSoft,
                    maxLines = 1,
                )
            }

            // 顶部中间：标题 + 状态 + 计时
            Column(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (cx - with(density) { 44.dp.toPx() }).roundToInt(),
                            with(density) { 24.dp.toPx() }.roundToInt(),
                        )
                    }
                    .width(88.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = bs.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val endAt = if (bs.tEnd > 0) bs.tEnd else now
                val secs = max(0L, (endAt - bs.t0) / 1000)
                val timeStr = String.format(java.util.Locale.US, "%02d:%02d", secs / 60, secs % 60)
                val status = bs.statusText() + if (!board.over) " · $timeStr" else ""
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (board.over) accent else onSoft,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // 底部控制栏：圆屏沿圆弧排，方屏排成一行（全部落在屏幕内，避免被裁掉点不到）
            val labels = ArrayList<String>().apply {
                add("返回")
                add("悔棋")
                if (go) add("数子")
                add("提示")
                add("托管")
                add("重开")
            }
            val icons = ArrayList<Int>().apply {
                add(T.Icons.BACK)
                add(AppIcons.UNDO)
                if (go) add(AppIcons.ARROW)
                add(AppIcons.HINT)
                add(AppIcons.ROBOT)
                add(AppIcons.REFRESH)
            }
            val onClicks = ArrayList<() -> Unit>().apply {
                add { root.onBack() }
                add { bs.undo(); uiStamp++ }
                if (go) add { bs.pass(); uiStamp++ }
                add { bs.hint(); uiStamp++ }
                add { bs.toggleHost(); uiStamp++ }
                add { bs.reset(); uiStamp++ }
            }
            val isOn = ArrayList<Boolean>().apply {
                add(false)
                add(false)
                if (go) add(false)
                add(false)
                add(bs.hosted)
                add(false)
            }
            if (round) {
                val rad = minPx / 2f - with(density) { 32.dp.toPx() }
                val n = labels.size
                val spread = if (n <= 5) 48f else 62f
                val btnPx = with(density) { 28.dp.toPx() }
                for (i in 0 until n) {
                    val ang = Math.toRadians((90f - spread + (2f * spread) * i / (n - 1)).toDouble())
                    val bx = cx + rad * cos(ang).toFloat()
                    val by = cy + rad * sin(ang).toFloat()
                    CtrlButton(
                        icon = icons[i],
                        label = labels[i],
                        active = isOn[i],
                        size = 28.dp,
                        modifier = Modifier.offset {
                            IntOffset(
                                (bx - btnPx / 2f).roundToInt(),
                                (by - btnPx / 2f).roundToInt(),
                            )
                        },
                        onClick = onClicks[i],
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (i in labels.indices) {
                        CtrlButton(
                            icon = icons[i],
                            label = labels[i],
                            active = isOn[i],
                            size = 32.dp,
                            onClick = onClicks[i],
                        )
                    }
                }
            }

            // 放大滑条面板：长按倍率键打开，表冠/拖动细调
            if (showZoom) {
                AlertDialog(
                    visible = true,
                    onDismissRequest = { showZoom = false },
                    title = { Text("放大棋盘", style = MaterialTheme.typography.titleSmall) },
                    text = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = String.format(java.util.Locale.US, "%.1f×", view.zoom),
                                style = MaterialTheme.typography.bodySmall,
                                color = accent,
                            )
                            Spacer(Modifier.height(2.dp))
                            Slider(
                                value = view.zoom,
                                onValueChange = { setZoom(it, side) },
                                steps = 0,
                                valueRange = 1f..2.6f,
                                modifier = Modifier.width(120.dp),
                            )
                        }
                    },
                    confirmButton = {
                        Button(onClick = { showZoom = false }) { Text("完成") }
                    },
                )
            }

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
                        Button(onClick = { bs.restartNow(); uiStamp++ }) { Text("再来一局") }
                    },
                    dismissButton = {
                        Button(onClick = { bs.leave() }) { Text("返回") }
                    },
                )
            }
        }

        TimeText(modifier = Modifier.align(Alignment.TopCenter))
    }
}

/** 圆屏上给定行中心 y 的可用半宽（与旧版 Screen.circleHalfWidth 同一公式）。 */
private fun circleHalf(w: Float, h: Float, y: Float): Float {
    val r = min(w, h) / 2f - 2f
    val dy = abs(y - h / 2f)
    if (dy >= r) return 0f
    return sqrt(r * r - dy * dy) - 18f
}

/** 顶部小圆钮（手势开关）。 */
@Composable
private fun TopRoundButton(
    modifier: Modifier,
    glyph: Int,
    active: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    val glass = glassActive(active)
    Box(
        modifier = modifier
            .size(26.dp)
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
        LegacyGlyph(
            glyph,
            if (active) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            Modifier.size(14.dp),
        )
    }
}

@Composable
private fun CtrlButton(
    icon: Int,
    label: String,
    active: Boolean = false,
    size: Dp = 30.dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val tint = if (active) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.onSurfaceVariant
    val glass = glassActive(active)
    Box(
        modifier = modifier
            .size(size)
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
            LegacyGlyph(T.Icons.BACK, tint, Modifier.size(size * 0.46f))
        } else {
            QiyiIcon(icon, tint, Modifier.size(size * 0.50f))
        }
    }
}
