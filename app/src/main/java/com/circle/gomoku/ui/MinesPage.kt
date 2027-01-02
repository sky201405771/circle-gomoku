package com.circle.gomoku.ui

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Dialog
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.circle.gomoku.AppIcons
import com.circle.gomoku.Mines
import com.circle.gomoku.RootView
import com.circle.gomoku.RouteMines
import com.circle.gomoku.Settings
import com.circle.gomoku.Sfx
import com.circle.gomoku.Store
import com.circle.gomoku.T
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

private val LEVEL_N = intArrayOf(8, 10, 12)
private val LEVEL_M = intArrayOf(10, 18, 28)
private val PRESET = arrayOf(
    intArrayOf(8, 8, 10), intArrayOf(10, 10, 18),
    intArrayOf(12, 12, 28), intArrayOf(16, 16, 40),
)
private val NUM_COLOR = intArrayOf(
    0, 0xFF7EA6FF.toInt(), 0xFF7BD88F.toInt(), 0xFFFF8A80.toInt(), 0xFFC79CFF.toInt(),
    0xFFFFC46B.toInt(), 0xFF6FD3E0.toInt(), 0xFFFF9BD2.toInt(), 0xFFB0B0B8.toInt(),
)
private const val MIN_DIM = 5
private const val MAX_DIM = 24

/**
 * 扫雷：盘面模型用旧 [Mines]（布雷、翻格、插旗、和弦全部原样），
 * 界面换成 Compose 画布 + Wear 组件：点按翻开、长按 360ms 插旗/和弦、状态条可开自定义盘面。
 */
@Composable
fun MinesPage(root: RootView, route: RouteMines) {
    val level = remember { max(0, min(2, Settings.mineLevel)) }

    fun makeGame(): Mines {
        return if (Settings.mineCustom) {
            Mines(Settings.mineRows, Settings.mineCols, Settings.mineMines)
        } else {
            Mines(LEVEL_N[level], LEVEL_N[level], LEVEL_M[level])
        }
    }

    var m by remember(route) { mutableStateOf(makeGame()) }
    var rev by remember { mutableIntStateOf(0) }
    var startAt by remember { mutableStateOf(0L) }
    var endAt by remember { mutableStateOf(0L) }
    var now by remember { mutableStateOf(SystemClock.uptimeMillis()) }
    var full by remember { mutableStateOf(false) }
    var cfgOpen by remember { mutableStateOf(false) }
    var cfgSize by remember { mutableIntStateOf(8) }
    var cfgMines by remember { mutableIntStateOf(10) }
    var showResult by remember { mutableStateOf(false) }
    var newRecord by remember { mutableStateOf(false) }

    fun elapsed(): Long {
        if (startAt == 0L) return 0
        val e = if (endAt > 0) endAt else now
        return max(0, e - startAt)
    }

    fun bestKey(): String {
        return if (Settings.mineCustom) "mineBestC${m.rows}x${m.cols}x${m.mines}"
        else "mineBest$level"
    }

    fun bestText(): String {
        val b = Store.getInt(bestKey(), 0)
        return if (b > 0) "最佳 ${fmtTime(b.toLong())}" else "还没有记录"
    }

    fun newGame() {
        m = makeGame()
        startAt = 0
        endAt = 0
        showResult = false
        newRecord = false
        rev++
    }

    fun afterReveal(opened: Boolean, boom: Boolean, win: Boolean) {
        if (opened) {
            if (boom) Sfx.lose() else if (win) Sfx.win() else Sfx.tap()
        }
        if (boom) {
            endAt = SystemClock.uptimeMillis()
            showResult = true
        }
        if (win) {
            endAt = SystemClock.uptimeMillis()
            val ms = max(0, endAt - startAt).toInt()
            val best = Store.getInt(bestKey(), 0)
            if (best <= 0 || ms < best) {
                Store.setInt(bestKey(), ms)
                newRecord = true
                root.toast("新纪录 ${fmtTime(ms.toLong())}")
            }
            showResult = true
        }
        rev++
    }

    fun tapCell(r: Int, c: Int) {
        if (m.over()) return
        if (startAt == 0L) startAt = SystemClock.uptimeMillis()
        val changed = m.reveal(r, c)
        afterReveal(changed, m.boom, m.win)
    }

    fun holdCell(r: Int, c: Int) {
        if (m.over()) return
        val i = m.idx(r, c)
        if (m.state[i] == Mines.OPEN) {
            val changed = m.chord(r, c)
            afterReveal(changed, m.boom, m.win)
        } else {
            m.toggleFlag(r, c)
            rev++
            Sfx.tap()
        }
    }

    // 计时器：开局后每 200ms 刷一次，结束就停
    LaunchedEffect(route, startAt, endAt, rev) {
        while (startAt > 0 && endAt == 0L) {
            now = SystemClock.uptimeMillis()
            delay(200)
        }
    }

    BackHandler {
        when {
            cfgOpen -> cfgOpen = false
            full -> full = false
            else -> root.onBack()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(LocalPageBg.current),
    ) {
        Column(Modifier.fillMaxSize()) {
            if (!full) {
                // 状态条：剩余雷（点开二级菜单）/ 计时 / 全屏 / 重开；圆屏按弧宽收窄，两端不被裁
                CircleSafeTopBar(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 23.dp),
                    centerY = 34.5.dp,
                    margin = 6.dp,
                ) { safeW ->
                    val dense = safeW < 150.dp
                    val fs = if (dense) 8.sp else 9.sp
                    val pad = if (dense) 4.dp else 6.dp
                    BarChip(pad, onClick = {
                        cfgSize = max(m.rows, m.cols)
                        cfgMines = m.mines
                        cfgOpen = true
                    }) {
                        Text(
                            text = "雷 ${m.remainMines()}",
                            fontSize = fs,
                            color = Color(0xFFF2B8B5),
                            maxLines = 1,
                        )
                    }
                    BarChip(pad, onClick = { }) {
                        Text(
                            text = fmtTime(elapsed()),
                            fontSize = fs,
                            color = if (m.over()) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                    BarChip(pad, onClick = { full = true }) {
                        Text("全屏", fontSize = fs, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    BarChip(pad, onClick = { newGame() }) {
                        Text("重开", fontSize = fs, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // 盘面
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(
                        start = if (full) 38.dp else 6.dp,
                        end = if (full) 38.dp else 6.dp,
                        top = if (full) 30.dp else 2.dp,
                        bottom = if (full) 36.dp else 36.dp,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                val cur = m
                val stamp = rev
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(route, cur) {
                            detectTapGestures(
                                onTap = { pos ->
                                    val hit = cellAt(pos, size.width, size.height, cur)
                                    if (hit >= 0) tapCell(hit / cur.cols, hit % cur.cols)
                                },
                                onLongPress = { pos ->
                                    val hit = cellAt(pos, size.width, size.height, cur)
                                    if (hit >= 0) holdCell(hit / cur.cols, hit % cur.cols)
                                },
                            )
                        },
                ) {
                    val area = boardArea(size.width, size.height, cur.rows, cur.cols)
                    drawIntoCanvas { c ->
                        val nc = c.nativeCanvas
                        val u = size.minDimension / 192f
                        val rad = max(2f, area.width() / cur.cols * 0.16f)
                        val pad = max(1f, area.width() / cur.cols * 0.05f)
                        T.roundRect(nc, RectF(area.left - pad, area.top - pad,
                            area.right + pad, area.bottom + pad), 10f * u, 0xE6141417.toInt())
                        val cell = area.width() / cur.cols
                        val ns = min(cell * 0.54f, 20f * (size.minDimension / 192f))
                        for (r in 0 until cur.rows) {
                            for (c0 in 0 until cur.cols) {
                                val i = cur.idx(r, c0)
                                val x0 = area.left + c0 * cell + pad
                                val y0 = area.top + r * cell + pad
                                val cr = RectF(x0, y0, x0 + cell - pad * 2f, y0 + cell - pad * 2f)
                                val st = cur.state[i]
                                when {
                                    st == Mines.FLAG -> {
                                        T.roundRect(nc, cr, rad, 0xFF3A2B2F.toInt())
                                        drawFlag(nc, cr.centerX(), cr.centerY(), cell * 0.50f, 0xFFF28B82.toInt())
                                    }
                                    st == Mines.OPEN -> {
                                        if (cur.mine[i]) {
                                            T.roundRect(nc, cr, rad, if (cur.boom) 0xFF5A2024.toInt() else 0xFF242428.toInt())
                                            drawMine(nc, cr.centerX(), cr.centerY(), cell * 0.46f, 0xFF1A1A1C.toInt())
                                        } else {
                                            T.roundRect(nc, cr, rad, 0xFF1B1B1F.toInt())
                                            val n = cur.num[i]
                                            if (n > 0) {
                                                T.text(nc, n.toString(), cr.centerX(), cr.centerY() + ns * 0.36f,
                                                    ns, NUM_COLOR[n], true, Paint.Align.CENTER)
                                            }
                                        }
                                    }
                                    else -> {
                                        if (cur.boom && cur.mine[i]) {
                                            T.roundRect(nc, cr, rad, 0xFF332022.toInt())
                                            drawMine(nc, cr.centerX(), cr.centerY(), cell * 0.46f, 0xFF8A3A3E.toInt())
                                        } else {
                                            T.roundRect(nc, cr, rad, 0xFF2A2A30.toInt())
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (stamp < 0) return@Box
            }
        }

        if (!full) {
            PageClock(modifier = Modifier.align(Alignment.TopCenter))
            BackPill(
                onClick = { root.onBack() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp),
            )
        } else {
            // 全屏：底部留一个退出胶囊
            BackPill(
                onClick = { full = false },
                label = "退出全屏",
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp),
            )
        }

        if (cfgOpen) {
            MinesMenu(
                size = cfgSize,
                mines = cfgMines,
                defaultSize = LEVEL_N[level],
                defaultMines = LEVEL_M[level],
                onChange = { s, n ->
                    cfgSize = s
                    cfgMines = n
                },
                onRestore = {
                    cfgSize = LEVEL_N[level]
                    cfgMines = LEVEL_M[level]
                    Sfx.tap()
                },
                onCancel = { cfgOpen = false },
                onStart = {
                    Settings.mineCustom = !(cfgSize == LEVEL_N[level] && cfgMines == LEVEL_M[level])
                    Settings.mineRows = cfgSize
                    Settings.mineCols = cfgSize
                    Settings.mineMines = cfgMines
                    Settings.save()
                    cfgOpen = false
                    newGame()
                    Sfx.tap()
                },
            )
        }

        if (showResult) {
            val win = m.win
            AlertDialog(
                visible = true,
                onDismissRequest = { },
                title = { Text(if (win) "清场！" else "踩雷了") },
                text = {
                    Text(
                        if (win) "用时 ${fmtTime(elapsed())}\n${if (newRecord) "新纪录！" else bestText()}"
                        else "再来一局试试？\n${bestText()}",
                        textAlign = TextAlign.Center,
                    )
                },
                confirmButton = {
                    Button(onClick = { newGame() }) { Text("再来一局") }
                },
                dismissButton = {
                    Button(onClick = { root.onBack() }) { Text("返回") }
                },
            )
        }
    }
}

@Composable
private fun BarChip(pad: Dp = 6.dp, onClick: () -> Unit, label: @Composable () -> Unit) {
    val glass = glassActive()
    Box(
        modifier = Modifier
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
    ) { label() }
}

@Composable
private fun MinesMenu(
    size: Int,
    mines: Int,
    defaultSize: Int,
    defaultMines: Int,
    onChange: (Int, Int) -> Unit,
    onRestore: () -> Unit,
    onCancel: () -> Unit,
    onStart: () -> Unit,
) {
    fun maxMines(n: Int) = max(1, n * n - 1)
    fun fix(n: Int, m: Int): Pair<Int, Int> {
        val s = n.coerceIn(MIN_DIM, MAX_DIM)
        return s to m.coerceIn(1, maxMines(s))
    }

    // 圆屏弹窗不宜铺满：宽度封顶 186dp，配合 30dp 圆角四角正好落在圆内
    val scrW = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    val menuW = minOf(186.dp, scrW * 0.86f)
    Dialog(visible = true, onDismissRequest = onCancel) {
        // Wear M3 的 Dialog 内容区是 TopStart 对齐，不包一层居中会贴到圆屏左上角
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 4.dp,
            modifier = Modifier
                .width(menuW)
                .semantics { contentDescription = "扫雷设置" },
        ) {
            Column(
                Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "扫雷设置",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    lineHeight = 15.sp,
                )
                Spacer(Modifier.height(3.dp))

                // 棋盘大小（几乘几）
                MenuRow("棋盘大小", "${size}×${size}",
                    onMinus = {
                        val (s, m) = fix(size - 1, mines)
                        onChange(s, m)
                    },
                    onPlus = {
                        val (s, m) = fix(size + 1, mines)
                        onChange(s, m)
                    })
                // 雷数
                MenuRow("雷数", mines.toString(),
                    onMinus = {
                        val step = if (mines > 40) 5 else 1
                        onChange(size, (mines - step).coerceAtLeast(1))
                    },
                    onPlus = {
                        val step = if (mines >= 40) 5 else 1
                        onChange(size, (mines + step).coerceAtMost(maxMines(size)))
                    })

                Spacer(Modifier.height(3.dp))
                // 恢复默认：回到当前难度的标准盘面
                val glassRestore = glassActive()
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .clip(RoundedCornerShape(50))
                        .glassBackground(glassRestore)
                        .background(
                            if (glassRestore) Color.Transparent
                            else MaterialTheme.colorScheme.surfaceContainer,
                        )
                        .clickable(onClick = onRestore),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "恢复默认（${defaultSize}×${defaultSize} · ${defaultMines} 雷）",
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }

                Spacer(Modifier.height(5.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    MenuBtn("取消", false, Modifier.weight(1f), onCancel)
                    MenuBtn("开始", true, Modifier.weight(1f), onStart)
                }
            }
        }
    }
        }
}

@Composable
private fun MenuRow(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            StepBtn("−", onMinus)
            Text(
                value,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(44.dp),
            )
            StepBtn("+", onPlus)
        }
    }
}

@Composable
private fun MenuBtn(text: String, primary: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(25.dp)
            .clip(RoundedCornerShape(50))
            .background(
                if (primary) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainer,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            fontSize = 10.5.sp,
            fontWeight = if (primary) FontWeight.Bold else FontWeight.Normal,
            color = if (primary) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

@Composable
private fun StepBtn(text: String, onClick: () -> Unit) {
    val glass = glassActive()
    Box(
        Modifier
            .size(22.dp)
            .clip(CircleShape)
            .glassBackground(glass)
            .background(
                if (glass) Color.Transparent
                else MaterialTheme.colorScheme.surfaceContainer,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}

private fun cellAt(pos: Offset, w: Int, h: Int, m: Mines): Int {
    val area = boardArea(w.toFloat(), h.toFloat(), m.rows, m.cols)
    val cell = area.width() / m.cols
    val col = ((pos.x - area.left) / cell).toInt()
    val row = ((pos.y - area.top) / cell).toInt()
    if (!m.inside(row, col)) return -1
    return row * m.cols + col
}

/** 盘面区域：在可用空间内取能完整放下的最大行列方阵，居中。 */
private fun boardArea(w: Float, h: Float, rows: Int, cols: Int): RectF {
    val cell = min(w / cols, h / rows)
    val bw = cell * cols
    val bh = cell * rows
    val l = (w - bw) / 2f
    val t = (h - bh) / 2f
    return RectF(l, t, l + bw, t + bh)
}

private fun drawFlag(c: android.graphics.Canvas, cx: Float, cy: Float, s: Float, color: Int) {
    val pole = RectF(cx - s * 0.05f, cy - s * 0.20f, cx + s * 0.05f, cy + s * 0.34f)
    T.roundRect(c, pole, s * 0.05f, color)
    val p = Path()
    p.moveTo(cx + s * 0.04f, cy - s * 0.34f)
    p.lineTo(cx + s * 0.40f, cy - s * 0.18f)
    p.lineTo(cx + s * 0.04f, cy - s * 0.02f)
    p.close()
    val pt = Paint(Paint.ANTI_ALIAS_FLAG)
    pt.color = color
    pt.style = Paint.Style.FILL
    c.drawPath(p, pt)
}

private fun drawMine(c: android.graphics.Canvas, cx: Float, cy: Float, s: Float, color: Int) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = color
    p.style = Paint.Style.FILL
    c.drawCircle(cx, cy, s * 0.34f, p)
    p.style = Paint.Style.STROKE
    p.strokeWidth = max(1f, s * 0.10f)
    p.strokeCap = Paint.Cap.ROUND
    for (i in 0 until 4) {
        val a = Math.PI / 4 * i
        val dx = (kotlin.math.cos(a) * s * 0.52f).toFloat()
        val dy = (kotlin.math.sin(a) * s * 0.52f).toFloat()
        c.drawLine(cx - dx, cy - dy, cx + dx, cy + dy, p)
    }
}

private fun fmtTime(ms: Long): String {
    val s = max(0, ms / 1000)
    return String.format(java.util.Locale.US, "%02d:%02d", s / 60, s % 60)
}
