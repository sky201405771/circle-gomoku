package com.circle.gomoku.ui

import android.view.View
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.wear.compose.material3.MaterialTheme
import com.circle.gomoku.AboutScreen as LegacyAbout
import com.circle.gomoku.AppIcons
import com.circle.gomoku.AutoUpdate
import com.circle.gomoku.Bg
import com.circle.gomoku.BoardScreen
import com.circle.gomoku.FilesScreen
import com.circle.gomoku.HomeScreen as LegacyHome
import com.circle.gomoku.ListScreen
import com.circle.gomoku.MainActivity
import com.circle.gomoku.MazeScreen
import com.circle.gomoku.MinesScreen
import com.circle.gomoku.ModeScreen
import com.circle.gomoku.MusicScreen
import com.circle.gomoku.RootView
import com.circle.gomoku.Route2048
import com.circle.gomoku.RouteMines
import com.circle.gomoku.RouteSoup
import com.circle.gomoku.RoutePool
import com.circle.gomoku.RouteMaze
import com.circle.gomoku.RoutePlayer
import com.circle.gomoku.RouteImage
import com.circle.gomoku.RouteFiles
import com.circle.gomoku.RouteLife
import com.circle.gomoku.SettingsScreen
import com.circle.gomoku.StatsScreen
import com.circle.gomoku.TextScreen
import com.circle.gomoku.UpdateScreen
import kotlinx.coroutines.delay

/**
 * 顶层界面：页面栈仍由 [RootView] 保管（旧逻辑里的 push / pop / 返回 / 存档全部复用），
 * Compose 只负责把「当前页」画出来。
 *
 * - 首页、关于：Compose 原生页面
 * - 列表 / 设置 / 模式选择 / 规则说明：Compose 渲染 [ListScreen] 与 [TextScreen] 的数据
 * - 棋盘与游戏盘面：暂时仍由自绘画布呈现；[RootView] 常驻，尺寸、传感器与文件选择回调不受影响
 */
@Composable
fun QiyiApp(activity: MainActivity, root: RootView) {
    var tick by remember { mutableIntStateOf(0) }
    var about by remember { mutableStateOf(false) }
    var newer by remember { mutableStateOf("") }

    DisposableEffect(root) {
        root.uiListener = Runnable {
            tick++
            newer = AutoUpdate.newer(activity)
            val cur = root.current
            if (cur == null || cur is LegacyHome) about = false
        }
        onDispose { root.uiListener = null }
    }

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
            }
        })
        newer = AutoUpdate.newer(activity)
        tick++
    }

    // 旧页面里的 app.toast(...) 统一用系统提示显示，避免两套提示系统打架
    LaunchedEffect(root.toastSeq) {
        if (root.toastSeq > 0) {
            Toast.makeText(activity, root.lastToastText, Toast.LENGTH_SHORT).show()
        }
    }

    // 读一下 tick 订阅重组：root.current / items 不是 State，靠这次读取让整页重新取数。
    val stamp = tick
    val screen = root.current
    val canvas = root.canvasScreen()

    // 兜底返回：放在页面内容之前注册，页面自己的 BackHandler 会优先接住。
    BackHandler(enabled = !about && root.depth() > 1) { root.onBack() }

    Box(
        Modifier
            .fillMaxSize()
            .background(if (Bg.has(false)) Color.Transparent else MaterialTheme.colorScheme.background)
            .pointerInput(activity) {
                // 右滑返回上一级：从左边缘起手、横向位移明显大于纵向才算。
                // 命中后走 Activity 的返回分发，页面自己的 BackHandler 优先；
                // 回到首页时由首页的 BackHandler 弹「退出棋弈？」确认框。
                val startZone = size.width * 0.34f
                val threshold = 44.dp.toPx()
                awaitEachGesture {
                    // 在 Main 阶段观察：子组件已经先拿到事件。
                    // 滑条、棋盘拖动这类横向手势会消费位移，这里看到 isConsumed 就放弃，
                    // 免得调滑条 / 走棋时被误判成右滑返回。
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                    if (down.position.x > startZone) return@awaitEachGesture
                    var fired = false
                    var tracking = true
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        if (event.changes.size > 1) tracking = false
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if (change.isConsumed) {
                            tracking = false
                            if (!fired) continue
                        }
                        val dx = change.position.x - down.position.x
                        val dy = change.position.y - down.position.y
                        if (fired) {
                            event.changes.forEach { it.consume() }
                            continue
                        }
                        if (tracking && dx > threshold && dx > kotlin.math.abs(dy) * 1.8f) {
                            fired = true
                            event.changes.forEach { it.consume() }
                            activity.onBackPressedDispatcher.onBackPressed()
                        } else if (tracking && kotlin.math.abs(dy) > threshold &&
                            kotlin.math.abs(dy) > dx * 0.8f
                        ) {
                            // 明显在上下滑（滚列表 / 拖棋盘），这次手势不再当作返回
                            tracking = false
                        }
                    }
                }
            },
    ) {
        // 逻辑宿主常驻但始终不可见：屏幕尺寸、传感器、post 回调与文件选择仍挂在它身上。
        // 界面已经全部由 Compose 绘制，它只负责承载旧逻辑对象。
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { root },
            update = { v ->
                v.visibility = View.INVISIBLE
            },
        )

        // 自定义背景图层：Bg 是旧的静态位图缓存，靠 tick 触发重绘
        if (Bg.has(false)) {
            Canvas(Modifier.fillMaxSize()) {
                if (stamp >= 0) {
                    drawIntoCanvas { canvas ->
                        Bg.draw(canvas.nativeCanvas, false, size.width, size.height)
                    }
                }
            }
        }

        val bgOn = Bg.has(false)
        val pageBg = if (bgOn) Color.Transparent else MaterialTheme.colorScheme.background
        CompositionLocalProvider(LocalLegacyTick provides stamp, LocalPageBg provides pageBg) {
        if (!canvas) {
            when {
                screen == null || screen is LegacyHome -> {
                    if (about) {
                        AboutScreen(activity) { about = false }
                    } else {
                        HomeScreen(newer = newer) { id ->
                            if (id == "about") about = true
                            else open(root, id)
                        }
                    }
                }

                screen is LegacyAbout -> AboutScreen(activity) { root.onBack() }

                screen is ListScreen -> key(screen) { ListPage(root, screen) }

                screen is TextScreen -> key(screen) { TextPage(root, screen) }

                screen is BoardScreen -> key(screen) { BoardPage(root, screen) }

                screen is Route2048 -> key(screen) { Game2048Page(root, screen) }

                screen is RouteMines -> key(screen) { MinesPage(root, screen) }

                screen is RouteSoup -> key(screen) { SoupPage(root, screen) }

                screen is RoutePool -> key(screen) { PoolPage(root, screen) }

                screen is RouteMaze -> key(screen) { MazePage(root, screen) }

                screen is RoutePlayer -> key(screen) { PlayerPage(root, screen) }

                screen is RouteImage -> key(screen) { ImagePage(root, screen) }

                screen is RouteFiles -> key(screen) { FilesPage(root, screen) }

                screen is RouteLife -> key(screen) { LifePage(root, screen) }
            }
        }

        }
        if (stamp < 0) return@Box
    }
}

/** 首页入口：全部复用旧页面对象（菜单、开关、难度这些逻辑都还在原处）。 */
private fun open(root: RootView, id: String) {
    val s = when (id) {
        "mines" -> RouteMines(root)
        "maze" -> RouteMaze(root)
        "music" -> MusicScreen(root)
        "files" -> RouteFiles(root)
        "update" -> UpdateScreen(root)
        "stats" -> StatsScreen(root)
        "settings" -> SettingsScreen(root)
        else -> ModeScreen(root, id)
    }
    root.push(s)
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
