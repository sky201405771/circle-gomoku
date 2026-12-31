package com.circle.gomoku.ui

import android.graphics.RectF
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.ButtonColors
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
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
