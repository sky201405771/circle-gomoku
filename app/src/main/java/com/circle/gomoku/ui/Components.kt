package com.circle.gomoku.ui

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.launch
import androidx.wear.compose.material3.ButtonColors
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.wear.compose.foundation.LocalReduceMotion
import androidx.wear.compose.foundation.lazy.ScalingLazyColumnDefaults
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.lazy.ScalingParams
import com.circle.gomoku.Bg
import com.circle.gomoku.Settings
import com.circle.gomoku.T

/**
 * 旧逻辑的刷新计数器：老 Java 页面/对象不是 Compose 状态，改完后会调 root.notifyUi()。
 * QiyiApp 把计数通过这个 CompositionLocal 发下去，读到它的页面就会跟着重组。
 */
val LocalLegacyTick = compositionLocalOf { 0 }

/** 页面底色：设置了自定义背景图时变透明，让底下的 Bg 图层透出来。 */
val LocalPageBg = compositionLocalOf { Color.Unspecified }

/**
 * 与官方 Wear Material 3 Dialog 同一套 MotionScheme 的快档效果曲线
 * （Dialog 内部是 `defaultEffectsSpec().faster(50f)`，对应公开的 `fastEffectsSpec`）。
 * 弹窗显示时缩放到 1.0 并淡入、背后内容缩到 0.85，关闭时弹窗放大到 1.25 淡出；
 * 这里统一给右滑返回与其它过渡复用同一条曲线。
 */
@Composable
fun <T> qiyiEffectsSpec(): FiniteAnimationSpec<T> =
    MaterialTheme.motionScheme.fastEffectsSpec<T>()

/** 列表边缘卡片的缩放/透明度（官方 Wear 默认分别是 0.7 / 0.5，这里明显加大）。 */
const val QIYI_EDGE_SCALE = 0.52f
const val QIYI_EDGE_ALPHA = 0.26f

/**
 * 上下滑动时列表卡片的缩放参数，统一给四个 ScalingLazyColumn 使用。
 * 官方默认是 edgeScale=0.7 / edgeAlpha=0.5；这里放大到更明显的
 * edgeScale=0.52 / edgeAlpha=0.26，缩放区也更早开始（0.22~0.48），
 * 并把插值曲线换成与官方 Dialog 一致的 FastOutSlowInEasing。
 * 系统开启「减少动效」时退到 edgeScale=1 / edgeAlpha=1，不做缩放。
 */
@Composable
fun qiyiScalingParams(): ScalingParams {
    val reduce = LocalReduceMotion.current
    return ScalingLazyColumnDefaults.scalingParams(
        edgeScale = if (reduce) 1f else QIYI_EDGE_SCALE,
        edgeAlpha = if (reduce) 1f else QIYI_EDGE_ALPHA,
        minTransitionArea = 0.22f,
        maxTransitionArea = 0.48f,
        scaleInterpolator = FastOutSlowInEasing,
    )
}

/** 底部「返回」胶囊：和旧版同一个位置（屏幕最下方居中），圆屏上也不会被弧边切掉。 */
@Composable
fun BackPill(onClick: () -> Unit, modifier: Modifier = Modifier, label: String = "返回") {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
            if (label == "返回") {
                LegacyGlyph(
                    type = T.Icons.BACK,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
    }
}

/**
 * 毛玻璃卡片是否生效：读一下 [LocalLegacyTick]，设置页切换开关、拖动模糊滑条后会立即重组。
 * 强调色卡片（例如当前选中的项）保持实色，不铺玻璃。
 */
@Composable
fun glassActive(accent: Boolean = false): Boolean {
    val tick = LocalLegacyTick.current
    return Settings.glassOn && !accent && tick >= 0
}

/** 毛玻璃态下让官方 Button 的底变透明，露出下面由 [glassBackground] 画的玻璃层。 */
@Composable
fun glassButtonColors(on: Boolean): ButtonColors =
    if (!on) ButtonDefaults.buttonColors()
    else ButtonDefaults.buttonColors(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        disabledContainerColor = Color.Transparent,
        disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
    )

/**
 * 给卡片补一层毛玻璃底（画在内容下方）。
 *
 * 复用旧版 [Bg.glass]：按卡片在屏幕上的实际位置从模糊背景里对齐取样，
 * 所以卡片里透出的就是它背后那块画面；没有背景图时退回渐变玻璃底。
 * [pill] 为 true 时按高度取半当圆角（胶囊形按钮），否则用 [radius]。
 */
@Composable
fun Modifier.glassBackground(
    enabled: Boolean,
    pill: Boolean = true,
    radius: Dp = 16.dp,
): Modifier {
    if (!enabled) return this
    // 只读进 draw 阶段：位置变化只触发重绘，不触发重组
    var pos by remember { mutableStateOf(Offset.Zero) }
    return this
        .onGloballyPositioned { pos = it.positionInRoot() }
        .drawBehind {
            val r = if (pill) size.height / 2f else radius.toPx()
            if (r <= 0f) return@drawBehind
            val rect = RectF(pos.x, pos.y, pos.x + size.width, pos.y + size.height)
            drawIntoCanvas { canvas ->
                val nc = canvas.nativeCanvas
                val save = nc.save()
                nc.translate(-pos.x, -pos.y)
                Bg.glass(nc, rect, r)
                nc.restoreToCount(save)
            }
        }
}

/** 用旧图标集的线条路径画一个图标，保证新旧页面图标风格一致。 */
@Composable
fun LegacyGlyph(type: Int, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawIntoCanvas { canvas ->
            T.icon(
                canvas.nativeCanvas,
            type,
            size.width / 2f,
            size.height / 2f,
                size.minDimension * 0.92f,
                tint.toArgb(),
            )
        }
    }
}

/** 列表页顶部的标题 + 副标题，居中排版。 */
@Composable
fun PageHeader(title: String, subtitle: String) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle.isNotEmpty()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 列表 / 正文页底部留白：给返回胶囊让位。 */
val BackPillSpace = PaddingValues(start = 12.dp, end = 12.dp, top = 30.dp, bottom = 46.dp)

/** 小号圆形图标按钮（控制栏用）。 */
@Composable
fun RoundGlyphButton(
    glyph: Int,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    size: Dp = 38.dp,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LegacyGlyph(glyph, tint, Modifier.size(size * 0.46f))
    }
}

/** 顶部时间。 */
@Composable
fun PageClock(modifier: Modifier = Modifier) {
    TimeText(modifier = modifier)
}

/** 圆形徽标（例如计数），非交互。 */
@Composable
fun PillBadge(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(color)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

/** 是否圆屏：圆屏上的滚动条与控制栏要沿右缘 / 下缘弧线收，平面屏走直线。 */
@Composable
fun isRoundScreen(): Boolean {
    val ctx = LocalContext.current
    return remember(ctx) {
        try {
            @Suppress("DEPRECATION")
            ctx.resources.configuration.isScreenRound
        } catch (t: Throwable) {
            false
        }
    }
}

private const val BAR_ARC_TOTAL = 132f

/**
 * 右侧滚动进度条（截图里那种「灰轨道 + 白色圆角滑块」）。
 *
 * 圆屏沿右缘弧线绘制并支持拖动，方屏走右侧直线；[progress] 与 [thumbFraction] 都在 0..1。
 * 只在靠近进度条的热区内接管手势，不会抢列表滚动和左缘右滑返回。
 */
@Composable
fun BoxScope.RightScrollBar(
    progress: Float,
    thumbFraction: Float = 0.24f,
    onProgress: ((Float) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val round = isRoundScreen()
    val p = progress.coerceIn(0f, 1f)
    val frac = thumbFraction.coerceIn(0.06f, 1f)
    var dragging by remember { mutableStateOf(false) }
    var grab by remember { mutableStateOf(0f) }
    var liveP by remember { mutableStateOf(p) }
    var fullW by remember { mutableFloatStateOf(0f) }
    liveP = p

    // 绘制层不碰触摸，避免全屏 pointerInput 抢走按钮点击
    Canvas(
        modifier
            .matchParentSize()
            .onGloballyPositioned { fullW = it.size.width.toFloat() },
    ) {
        val w = size.width
        val h = size.height
        val barW = (if (dragging) 4.2f else 3f).dp.toPx()
        if (round) {
            val r = min(w, h) / 2f - 7.dp.toPx()
            if (r <= 0f) return@Canvas
            val sweep = max(9f, BAR_ARC_TOTAL * frac)
            val start = -66f + p * (BAR_ARC_TOTAL - sweep)
            val box = androidx.compose.ui.geometry.Rect(w / 2f - r, h / 2f - r, w / 2f + r, h / 2f + r)
            drawArc(
                Color(0x22FFFFFF), -66f, BAR_ARC_TOTAL, false,
                topLeft = box.topLeft, size = box.size,
                style = Stroke(width = barW, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            )
            drawArc(
                Color(0x77FFFFFF), start, sweep, false,
                topLeft = box.topLeft, size = box.size,
                style = Stroke(width = barW, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            )
        } else {
            val x = w - 4.dp.toPx()
            val top = 20.dp.toPx()
            val trackH = max(1f, h - top * 2f)
            val thumbH = max(10.dp.toPx(), trackH * frac)
            val y = top + p * (trackH - thumbH)
            drawRoundRect(
                Color(0x22FFFFFF), Offset(x - barW / 2f, top), Size(barW, trackH),
                CornerRadius(barW / 2f),
            )
            drawRoundRect(
                Color(0x77FFFFFF), Offset(x - barW / 2f, y), Size(barW, thumbH),
                CornerRadius(barW / 2f),
            )
        }
    }

    // 仅右侧窄条接触摸，中央按钮与左缘右滑返回完全不受影响
    if (onProgress != null) {
        val cb = onProgress
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(42.dp)
                .pointerInput(round, frac, cb) {
                    detectDragGestures(
                        onDragStart = { pos ->
                            dragging = true
                            val w = max(1f, fullW)
                            val h = size.height.toFloat()
                            val x = pos.x + w - 42.dp.toPx()
                            val sweep = max(9f, BAR_ARC_TOTAL * frac)
                            grab = if (round) {
                                val a = Math.toDegrees(
                                    atan2((pos.y - h / 2f).toDouble(), (x - w / 2f).toDouble()),
                                ).toFloat()
                                a - (-66f + liveP * (BAR_ARC_TOTAL - sweep))
                            } else {
                                val top = 20.dp.toPx()
                                val th = (h - top * 2f) * frac
                                pos.y - (top + liveP * (h - top * 2f - th))
                            }
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val w = max(1f, fullW)
                            val h = size.height.toFloat()
                            val x = change.position.x + w - 42.dp.toPx()
                            val np = if (round) {
                                val sweep = max(9f, BAR_ARC_TOTAL * frac)
                                val a = Math.toDegrees(
                                    atan2((change.position.y - h / 2f).toDouble(),
                                        (x - w / 2f).toDouble()),
                                ).toFloat()
                                ((a - grab + 66f) / max(1f, BAR_ARC_TOTAL - sweep)).coerceIn(0f, 1f)
                            } else {
                                val top = 20.dp.toPx()
                                val trackH = h - top * 2f
                                val th = trackH * frac
                                ((change.position.y - top - grab) / max(1f, trackH - th))
                                    .coerceIn(0f, 1f)
                            }
                            cb(np)
                        },
                        onDragEnd = { dragging = false; grab = -1f },
                        onDragCancel = { dragging = false; grab = -1f },
                    )
                },
        )
    }
}

/**
 * 按滚动像素算进度的滚动条：适合 Column(verticalScroll) 这种以像素为单位的页面。
 * [value] 是当前滚动量，[max] 是最大滚动量，[viewport] 是可视高度（px）。
 */
@Composable
fun BoxScope.PixelScrollBar(
    value: Float,
    max: Float,
    viewport: Float,
    onScroll: ((Float) -> Unit)? = null,
) {
    val total = max + viewport
    if (max <= 1f || total <= 1f) return
    val frac = (viewport / total).coerceIn(0.06f, 1f)
    RightScrollBar(
        progress = (value / max).coerceIn(0f, 1f),
        thumbFraction = frac,
        onProgress = onScroll?.let { cb -> { p -> cb(p * max) } },
    )
}

/**
 * 自绘滑条：官方 Wear Slider 在 ScalingLazyColumn 内容易被列表手势吃掉，
 * 这里明确 consume 横向拖动，点击与拖动都能改值，且外观与旧版一致。
 */
@Composable
fun LegacySlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onRelease: (() -> Unit)? = null,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    label: String? = null,
    unit: String = "",
) {
    Column(modifier) {
        if (label != null) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${value.roundToInt()}$unit",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(26.dp)
                .pointerInput(enabled, valueRange, onValueChange) {
                    if (!enabled) return@pointerInput
                    val w = max(1f, size.width.toFloat())
                    fun update(x: Float) {
                        val t = (x / w).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + (valueRange.endInclusive - valueRange.start) * t)
                    }
                    detectTapGestures { update(it.x) }
                }
                .pointerInput(enabled, valueRange, onValueChange, onRelease) {
                    if (!enabled) return@pointerInput
                    val w = max(1f, size.width.toFloat())
                    fun update(x: Float) {
                        val t = (x / w).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + (valueRange.endInclusive - valueRange.start) * t)
                    }
                    detectHorizontalDragGestures(
                        onDragStart = { update(it.x) },
                        onHorizontalDrag = { change, _ ->
                            update(change.position.x)
                            change.consume()
                        },
                        onDragEnd = { onRelease?.invoke() },
                    )
                },
        ) {
            val frac = ((value - valueRange.start) /
                max(1e-3f, valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
            val accent = MaterialTheme.colorScheme.primary
            Canvas(Modifier.matchParentSize()) {
                val cy = size.height / 2f
                val h = 4.dp.toPx()
                drawRoundRect(
                    Color(0x44FFFFFF), Offset(0f, cy - h / 2f), Size(size.width, h),
                    CornerRadius(h / 2f),
                )
                if (frac > 0.002f) {
                    drawRoundRect(
                        accent, Offset(0f, cy - h / 2f), Size(size.width * frac, h),
                        CornerRadius(h / 2f),
                    )
                }
                drawCircle(Color.White, 5.5.dp.toPx(), Offset(size.width * frac, cy))
                drawCircle(accent, 3.dp.toPx(), Offset(size.width * frac, cy))
            }
        }
    }
}

/** 圆屏底部沿弧线摆放 n 个按钮时的偏移（按钮中心落在圆内安全弧上）。 */
fun arcButtonOffsets(
    count: Int,
    widthPx: Float,
    heightPx: Float,
    insetPx: Float,
    spreadDeg: Float = 46f,
): List<IntOffset> {
    if (count <= 0) return emptyList()
    val cx = widthPx / 2f
    val cy = heightPx / 2f
    val rad = max(1f, min(widthPx, heightPx) / 2f - insetPx)
    return (0 until count).map { i ->
        val ang = Math.toRadians((90f + spreadDeg - 2f * spreadDeg * i / max(1, count - 1)).toDouble())
        IntOffset(
            (cx + rad * cos(ang).toFloat()).roundToInt(),
            (cy + rad * sin(ang).toFloat()).roundToInt(),
        )
    }
}

/**
 * 圆屏底部控制栏：把 [count] 个控件沿屏幕下缘圆弧摆开，保证完整显示且都能点。
 * 平面屏退化为底部居中横排。子项尺寸任意，统一按中心点对齐。
 */
@Composable
fun BottomArcBar(
    count: Int,
    modifier: Modifier = Modifier,
    inset: Dp = 30.dp,
    spreadDeg: Float = 54f,
    content: @Composable (Int) -> Unit,
) {
    val round = isRoundScreen()
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        if (round) {
            val centers = arcButtonOffsets(
                count, w.toFloat(), h.toFloat(), with(density) { inset.toPx() }, spreadDeg,
            )
            for (i in 0 until count) {
                Box(
                    Modifier.layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        layout(w, h) {
                            placeable.place(
                                centers[i].x - placeable.width / 2,
                                centers[i].y - placeable.height / 2,
                            )
                        }
                    },
                ) { content(i) }
            }
        } else {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (i in 0 until count) content(i)
            }
        }
    }
}

/** 给普通 LazyColumn 配的右侧滚动进度条，可拖动定位。 */
@Composable
fun BoxScope.LazyScrollBar(
    state: androidx.compose.foundation.lazy.LazyListState,
    onIndex: (Int) -> Unit,
) {
    val info = state.layoutInfo
    val total = info.totalItemsCount
    val visible = info.visibleItemsInfo.size.coerceAtLeast(1)
    if (total <= 1) return
    val maxIdx = max(1, total - visible)
    val p = (state.firstVisibleItemIndex.toFloat() / maxIdx).coerceIn(0f, 1f)
    val frac = (visible.toFloat() / total).coerceIn(0.08f, 0.45f)
    RightScrollBar(
        progress = p,
        thumbFraction = frac,
        onProgress = { np -> onIndex((np * maxIdx).roundToInt().coerceIn(0, total - 1)) },
    )
}

/** 给 ScalingLazyColumn 配的右侧滚动进度条，可拖动定位。 */
@Composable
fun BoxScope.ScalingScrollBar(state: ScalingLazyListState) {
    val info = state.layoutInfo
    val total = info.totalItemsCount
    val visible = info.visibleItemsInfo.size.coerceAtLeast(1)
    if (total <= 1) return
    val maxIdx = max(1, total - visible)
    val p = (state.centerItemIndex.toFloat() / maxIdx).coerceIn(0f, 1f)
    val frac = (visible.toFloat() / total).coerceIn(0.08f, 0.45f)
    val scope = rememberCoroutineScope()
    RightScrollBar(
        progress = p,
        thumbFraction = frac,
        onProgress = { np ->
            scope.launch {
                state.scrollToItem((np * maxIdx).roundToInt().coerceIn(0, total - 1))
            }
        },
    )
}

/** 圆屏上给定中心 y 的可用半宽（扣掉弧边安全边距）。 */
fun circleHalfWidth(widthPx: Float, heightPx: Float, yPx: Float, marginPx: Float = 14f): Float {
    val r = min(widthPx, heightPx) / 2f - 2f
    val dy = abs(yPx - heightPx / 2f)
    if (dy >= r) return 0f
    return max(0f, sqrt(r * r - dy * dy) - marginPx)
}

/**
 * 顶部状态条：圆屏按这一行的实际高度算出可用弦宽并居中收窄，
 * 左右两端的胶囊不会被弧边裁掉；平面屏照常铺满。
 * [centerY] 是状态条中心距屏幕顶部的距离（与调用处 padding 保持对齐）。
 */
@Composable
fun CircleSafeTopBar(
    modifier: Modifier = Modifier,
    centerY: Dp = 34.dp,
    margin: Dp = 7.dp,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.SpaceEvenly,
    content: @Composable RowScope.(safeWidth: Dp) -> Unit,
) {
    val round = isRoundScreen()
    val cfg = LocalConfiguration.current
    val density = LocalDensity.current
    val wPx = with(density) { cfg.screenWidthDp.dp.toPx() }
    val hPx = with(density) { cfg.screenHeightDp.dp.toPx() }
    val yPx = with(density) { centerY.toPx() }
    val mPx = with(density) { margin.toPx() }
    val safeW = if (round) circleHalfWidth(wPx, hPx, yPx, mPx) * 2f else wPx
    val safeDp = with(density) { safeW.toDp() }
    Row(
        modifier = modifier.width(safeDp),
        horizontalArrangement = horizontalArrangement,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content(safeDp)
    }
}
