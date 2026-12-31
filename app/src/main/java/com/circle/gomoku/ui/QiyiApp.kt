package com.circle.gomoku.ui

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.delay
import com.circle.gomoku.AppIcons
import com.circle.gomoku.AutoUpdate
import com.circle.gomoku.FilesScreen
import com.circle.gomoku.MainActivity
import com.circle.gomoku.MazeScreen
import com.circle.gomoku.MinesScreen
import com.circle.gomoku.ModeScreen
import com.circle.gomoku.MusicScreen
import com.circle.gomoku.RootView
import com.circle.gomoku.Screen
import com.circle.gomoku.SettingsScreen
import com.circle.gomoku.StatsScreen
import com.circle.gomoku.UpdateScreen

/** 顶层路由：首页 / 关于是本轮 Compose 页面，其余按 id 交给画布宿主过渡。 */
sealed interface QRoute {
    data object Home : QRoute
    data object About : QRoute
    data class Legacy(val id: String) : QRoute
}

@Composable
fun QiyiApp(activity: MainActivity) {
    var route by remember { mutableStateOf<QRoute>(QRoute.Home) }
    var newer by remember { mutableStateOf("") }

    // 自动检测新版本：静默一次，只提示不强制；不下载、不安装
    LaunchedEffect(Unit) {
        delay(1500)
        AutoUpdate.check(activity, object : AutoUpdate.Found {
            override fun onFound(tag: String, fresh: Boolean) {
                if (fresh) {
                    Toast.makeText(
                        activity,
                        "发现新版本 v$tag，可在「检查更新」下载",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                newer = AutoUpdate.newer(activity)
            }
        })
    }
    LaunchedEffect(route) {
        newer = AutoUpdate.newer(activity)
    }

    when (val r = route) {
        is QRoute.Home -> HomeScreen(newer = newer, onOpen = { id ->
            route = if (id == "about") QRoute.About else QRoute.Legacy(id)
        })

        is QRoute.About -> AboutScreen(activity) { route = QRoute.Home }

        is QRoute.Legacy -> LegacyHost(activity, r.id) { route = QRoute.Home }
    }
}

/**
 * 旧版自绘画布的过渡宿主：Compose 负责导航、返回键与主题，画面仍由 [RootView] 绘制。
 * 每个入口迁移成 Compose 页面后，就从这个 when 里删掉一行。
 */
@Composable
private fun LegacyHost(activity: MainActivity, id: String, onBack: () -> Unit) {
    val holder = remember { mutableStateOf<RootView?>(null) }
    BackHandler {
        val r = holder.value
        if (r == null || !r.onBack()) onBack()
    }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            RootView(ctx).also { r ->
                r.animations = false
                r.resetTo(makeLegacyScreen(r, id))
                r.skipTransition()
                holder.value = r
                activity.legacyRoot = r
            }
        },
    )
    DisposableEffect(Unit) {
        onDispose { activity.legacyRoot = null }
    }
}

private fun makeLegacyScreen(r: RootView, id: String): Screen = when (id) {
    "mines" -> MinesScreen(r)
    "maze" -> MazeScreen(r)
    "music" -> MusicScreen(r)
    "files" -> FilesScreen(r)
    "update" -> UpdateScreen(r)
    "stats" -> StatsScreen(r)
    "settings" -> SettingsScreen(r)
    else -> ModeScreen(r, id)
}

/** 把旧图标集画到 Compose 画布上，保持全应用一套线性图标。 */
@Composable
fun QiyiIcon(type: Int, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawIntoCanvas { canvas ->
            AppIcons.draw(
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

/** 兼容旧签名：某些老代码把画布尺寸以 Compose Size 传进来。 */
@Suppress("unused")
private fun iconSize(s: Size): Float = minOf(s.width, s.height)
