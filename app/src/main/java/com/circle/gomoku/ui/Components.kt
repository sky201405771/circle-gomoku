package com.circle.gomoku.ui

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.circle.gomoku.T

/**
 * 旧逻辑的刷新计数器：老 Java 页面/对象不是 Compose 状态，改完后会调 root.notifyUi()。
 * QiyiApp 把计数通过这个 CompositionLocal 发下去，读到它的页面就会跟着重组。
 */
val LocalLegacyTick = compositionLocalOf { 0 }

/** 页面底色：设置了自定义背景图时变透明，让底下的 Bg 图层透出来。 */
val LocalPageBg = compositionLocalOf { Color.Unspecified }

/** 底部「返回」胶囊：和旧版同一个位置（屏幕最下方居中），圆屏上也不会被弧边切掉。 */@Composable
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
