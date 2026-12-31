package com.circle.gomoku.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.MotionScheme
import com.circle.gomoku.Theme as Accent

/**
 * 全局主题：把原有的六套强调色映射到官方 Wear Material 3 ColorScheme，
 * 动效一律用 Material 3 Expressive 的 MotionScheme.expressive()。
 */
@Composable
fun QiyiTheme(content: @Composable () -> Unit) {
    val accent = Color(Accent.ACCENT[Accent.index()])
    MaterialTheme(
        colorScheme = qiyiColors(accent),
        motionScheme = MotionScheme.expressive(),
    ) {
        content()
    }
}

private fun mix(a: Color, b: Color, t: Float) = Color(
    red = a.red * (1f - t) + b.red * t,
    green = a.green * (1f - t) + b.green * t,
    blue = a.blue * (1f - t) + b.blue * t,
    alpha = 1f,
)

/** 纯黑底 + 强调色的深色方案，圆表盘上不刺眼，也和原版观感接得上。 */
fun qiyiColors(accent: Color): ColorScheme {
    val black = Color(0xFF000000)
    val panel = Color(0xFF1B1B20)
    val text = Color(0xFFECECF0)
    val sub = Color(0xFFA8A8B3)
    return ColorScheme(
        primary = accent,
        primaryDim = mix(accent, black, 0.30f),
        primaryContainer = mix(accent, black, 0.62f),
        onPrimary = Color(0xFF0E1014),
        onPrimaryContainer = mix(accent, Color.White, 0.40f),
        secondary = mix(accent, text, 0.45f),
        secondaryDim = mix(accent, panel, 0.55f),
        secondaryContainer = panel,
        onSecondary = Color(0xFF0E1014),
        onSecondaryContainer = text,
        tertiary = accent,
        tertiaryDim = mix(accent, black, 0.35f),
        tertiaryContainer = mix(accent, black, 0.62f),
        onTertiary = Color(0xFF0E1014),
        onTertiaryContainer = text,
        surfaceContainerLow = Color(0xFF0C0C0E),
        surfaceContainer = Color(0xFF141417),
        surfaceContainerHigh = panel,
        onSurface = text,
        onSurfaceVariant = sub,
        outline = Color(0xFF3C3C45),
        outlineVariant = Color(0xFF2A2A31),
        background = black,
        onBackground = text,
        error = Color(0xFFFFB4AB),
        errorDim = Color(0xFF8C1D18),
        errorContainer = Color(0xFF5C1A17),
        onError = Color(0xFF2A0000),
        onErrorContainer = Color(0xFFFFDAD6),
    )
}
