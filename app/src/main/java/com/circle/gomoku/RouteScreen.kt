package com.circle.gomoku

import java.io.File

/**
 * 纯 Compose 页面的栈内占位。
 *
 * 页面自身的数据与交互都放在 Compose 侧（remember / 状态对象），这里只负责：
 * 在根视图的页面栈里占一个位置，让 push / pop / 返回键与旧逻辑保持一致。
 */
sealed class RouteScreen(app: RootView) : Screen(app) {
    init {
        showBack = true
    }

    /** 这些页面全部由 Compose 绘制，旧画布不再参与。 */
    override fun draw(c: android.graphics.Canvas) {}
}

class Route2048(app: RootView) : RouteScreen(app) {
    init {
        title = "2048"
    }
}

class RouteMines(app: RootView) : RouteScreen(app) {
    init {
        title = "扫雷"
    }
}

class RouteMaze(app: RootView) : RouteScreen(app) {
    init {
        title = "重力迷宫"
    }
}

class RoutePool(app: RootView) : RouteScreen(app) {
    init {
        title = "台球"
    }
}

class RouteSoup(app: RootView) : RouteScreen(app) {
    init {
        title = "海龟汤"
    }
}

class RouteLife(app: RootView, val cheat: Boolean) : RouteScreen(app) {
    init {
        title = "人生重开"
    }
}

class RoutePlayer(app: RootView) : RouteScreen(app) {
    init {
        title = "正在播放"
    }
}

class RouteFiles(app: RootView) : RouteScreen(app) {
    init {
        title = "文件"
    }
}

class RouteImage(app: RootView, val file: File) : RouteScreen(app) {
    init {
        title = file.name
        subtitle = FileUtil.size(file.length())
    }
}
