package com.circle.gomoku.ui

import android.os.SystemClock
import android.view.View
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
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
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

/**
 * 顶层界面：页面栈仍由 [RootView] 保管（旧逻辑里的 push / pop / 返回 / 存档全部复用），
 * Compose 只负责把「当前页」画出来。
 *
 * - 首页、关于：Compose 原生页面
 * - 列表 / 设置 / 模式选择 / 规则说明：Compose 渲染 [ListScreen] 与 [TextScreen] 的数据
 * - 棋盘与游戏盘面：由各 Compose 页面按旧逻辑对象绘制；[RootView] 常驻且不可见
 * - 右滑返回：跟手把当前页向右推开，露出下层页的压暗预览；过阈值或快速一甩则滑出并退栈，
 *   否则弹回；新页面淡入补齐，整个手势走系统返回分发，页面自己的 BackHandler 仍优先
 */
@Composable
fun QiyiApp(activity: MainActivity, root: RootView) {
    var tick by remember { mutableIntStateOf(0) }
    var about by remember { mutableStateOf(false) }
    var newer by remember { mutableStateOf("") }

    // 右滑返回进度 0..1：跟手阶段直接写 State，松手后交给 Animatable 续着做滑出 / 回弹。
    // 进入淡入 0..1：退栈后新页面轻微淡入，衔接下层预览。
    val dragFrac = remember { mutableFloatStateOf(0f) }
    var activeDrag by remember { mutableStateOf(false) }
    val swipeAnim = remember { Animatable(0f) }
    val enter = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()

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
    val under = root.under()
    val canvas = root.canvasScreen()

    // 兜底返回：放在页面内容之前注册，页面自己的 BackHandler 会优先接住。
    BackHandler(enabled = !about && root.depth() > 1) { root.onBack() }

    val bgOn = Bg.has(false)
    val pageBg = if (bgOn) Color.Transparent else MaterialTheme.colorScheme.background
    val p = (if (activeDrag) dragFrac.value else swipeAnim.value).coerceIn(0f, 1f)
    val enterAlpha = enter.value.coerceIn(0f, 1f)

    Box(
        Modifier
            .fillMaxSize()
            .background(pageBg)
            .pointerInput(activity, root) {
                // 右滑返回上一级：从左边缘起手、横向位移明显大于纵向才算。
                // 命中后走 Activity 的返回分发，页面自己的 BackHandler 优先；
                // 回到首页时由首页的 BackHandler 弹「退出棋弈？」确认框。
                val startZone = size.width * 0.34f
                val threshold = 44.dp.toPx()
                val width = max(1f, size.width.toFloat())
                awaitEachGesture {
                    // 在 Main 阶段观察：子组件已经先拿到事件。
                    // 滑条、棋盘拖动这类横向手势会消费位移，这里看到 isConsumed 就放弃，
                    // 免得调滑条 / 走棋时被误判成右滑返回。
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                    if (down.position.x > startZone) return@awaitEachGesture
                    var tracking = true
                    var dragging = false
                    var lastX = down.position.x
                    var lastAt = SystemClock.uptimeMillis()
                    var velocity = 0f
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        if (event.changes.size > 1) tracking = false
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.isConsumed) tracking = false
                        val dx = change.position.x - down.position.x
                        val dy = change.position.y - down.position.y
                        val now = SystemClock.uptimeMillis()
                        val dt = max(1L, now - lastAt)
                        if (tracking && !dragging) {
                            if (abs(dy) > threshold && abs(dy) > dx * 0.8f) {
                                // 明显在上下滑（滚列表 / 拖棋盘），这次手势不再当作返回
                                tracking = false
                            } else if (dx > 4f && dx > abs(dy) * 1.2f) {
                                dragging = true
                                activeDrag = true
                            }
                        }
                        if (tracking && dragging) {
                            velocity = (change.position.x - lastX) / dt
                            // 跟手：当前页向右推，最多推到 96% 留一条缝
                            dragFrac.value = (max(0f, dx) * 0.92f / width).coerceIn(0f, 0.96f)
                            event.changes.forEach { it.consume() }
                        }
                        lastX = change.position.x
                        lastAt = now
                        if (!change.pressed) break
                    }
                    if (dragging) {
                        val cur = dragFrac.value
                        activeDrag = false
                        val canPop = root.depth() > 1 || about
                        val commit = cur * width > threshold ||
                            (velocity > 0.32f && cur * width > 14.dp.toPx())
                        scope.launch {
                            swipeAnim.snapTo(cur)
                            if (commit && canPop) {
                                // 松手滑出：从当前跟手位置续着走完，然后才真正退栈
                                val left = (1f - cur).coerceIn(0f, 1f)
                                swipeAnim.animateTo(
                                    1f,
                                    animationSpec = tween(
                                        durationMillis = (40 + 170 * left).toInt(),
                                        easing = FastOutSlowInEasing,
                                    ),
                                )
                                activity.onBackPressedDispatcher.onBackPressed()
                                swipeAnim.snapTo(0f)
                                // 退栈后的新页面轻微淡入，衔接下层预览
                                enter.snapTo(0.72f)
                                enter.animateTo(1f, animationSpec = tween(150, easing = FastOutSlowInEasing))
                            } else {
                                if (commit) {
                                    // 首页：不滑走，弹「退出棋弈？」确认框
                                    activity.onBackPressedDispatcher.onBackPressed()
                                }
                                // 未过阈值：弹簧回弹
                                swipeAnim.animateTo(
                                    0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            }
                        }
                    }
                }
            },
    ) {
        // 下层页预览：右滑时先露出的压暗背景与「返回到 XXX」标题，避免突然空屏
        if (p > 0.001f) {
            Box(Modifier.fillMaxSize()) {
                if (bgOn) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawIntoCanvas { canvas ->
                            Bg.draw(canvas.nativeCanvas, false, size.width, size.height)
                        }
                    }
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.22f * (1f - p))),
                )
                val underTitle = when {
                    about -> "棋弈"
                    screen == null || screen is LegacyHome -> null
                    else -> under?.title?.takeIf { it.isNotEmpty() }
                }
                if (!underTitle.isNullOrEmpty()) {
                    Text(
                        text = underTitle,
                        fontSize = 13.sp,
                        color = Color.White.copy(alpha = 0.85f * p),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 26.dp),
                    )
                }
            }
        }

        // 当前页作为前景层：跟手位移 + 轻微缩小 + 边缘圆角与投影
        Box(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape((p * 20f).dp))
                .graphicsLayer {
                    translationX = size.width * p
                    val s = 1f - 0.045f * p
                    scaleX = s
                    scaleY = s
                    alpha = (1f - 0.18f * p) * enterAlpha
                    shadowElevation = 16.dp.toPx() * p
                    ambientShadowColor = Color.Black.copy(alpha = 0.4f * p)
                    spotShadowColor = Color.Black.copy(alpha = 0.4f * p)
                },
        ) {
            // 逻辑宿主常驻但始终不可见：屏幕尺寸、传感器、post 回调与文件选择仍挂在它身上。
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { root },
                update = { v ->
                    v.visibility = View.INVISIBLE
                },
            )

            // 自定义背景图层：Bg 是旧的静态位图缓存，靠 tick 触发重绘
            if (bgOn) {
                Canvas(Modifier.fillMaxSize()) {
                    if (stamp >= 0) {
                        drawIntoCanvas { canvas ->
                            Bg.draw(canvas.nativeCanvas, false, size.width, size.height)
                        }
                    }
                }
            }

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

        // 左缘细指示条：跟手时亮起，提示正在拖出返回
        if (p > 0.01f) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 2.dp)
                    .width(3.dp)
                    .height(40.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.55f * p)),
            )
        }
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
