package com.circle.gomoku

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * 覆盖 v9.0.2 的全部下级页面：每个页面都在 Compose 里渲染，并且按返回键能回到首页。
 * 页面栈仍由 RootView 保管，这里直接 push 各种屏幕对象，验证渲染与返回链路。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w192dp-h192dp-round")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NavAllPagesTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun root() = rule.activity.legacyRoot!!

    private fun openAndBack(label: String, screen: Screen, vararg expectText: String) {
        rule.runOnUiThread { root().push(screen) }
        rule.waitForIdle()
        assertTrue("$label 应压入页面栈", root().depth() == 2)
        for (t in expectText) {
            rule.onAllNodesWithText(t, substring = true).onFirst().assertExists()
        }
        rule.activity.onBackPressedDispatcher.onBackPressed()
        rule.waitForIdle()
        assertEquals("$label 返回后应回到首页", 1, root().depth())
        rule.onNodeWithText("棋弈").assertExists()
    }

    @Test
    fun route2048OpensAndBacksOut() {
        openAndBack("2048", Route2048(root()), "2048")
    }

    @Test
    fun routeMinesOpensAndBacksOut() {
        openAndBack("扫雷", RouteMines(root()), "雷 ")
    }

    @Test
    fun routeMazeOpensAndBacksOut() {
        // 有加速度计时先显示校准页；测试环境无传感器则直接进迷宫主界面
        rule.runOnUiThread { root().push(RouteMaze(root())) }
        rule.waitForIdle()
        assertTrue("重力迷宫应压入页面栈", root().depth() == 2)
        val cal = rule.onAllNodesWithText("跳过校准", substring = true).fetchSemanticsNodes()
        if (cal.isNotEmpty()) {
            rule.onNodeWithText("跳过校准").assertExists()
        } else {
            rule.onAllNodesWithText("重开", substring = true).onFirst().assertExists()
        }
        rule.activity.onBackPressedDispatcher.onBackPressed()
        rule.waitForIdle()
        assertEquals("重力迷宫返回后应回到首页", 1, root().depth())
        rule.onNodeWithText("棋弈").assertExists()
    }

    @Test
    fun routePoolOpensAndBacksOut() {
        openAndBack("台球", RoutePool(root()), "台球")
    }

    @Test
    fun routeSoupOpensAndBacksOut() {
        openAndBack("海龟汤", RouteSoup(root()), "海龟汤")
    }

    @Test
    fun routeLifeOpensAndBacksOut() {
        openAndBack("人生重开", RouteLife(root(), false), "人生重开")
    }

    @Test
    fun routePlayerOpensAndBacksOut() {
        openAndBack("音乐播放", RoutePlayer(root()))
    }

    @Test
    fun routeFilesOpensAndBacksOut() {
        openAndBack("文件管理", RouteFiles(root()))
    }

    @Test
    fun routeImageOpensAndBacksOut() {
        openAndBack("图片查看", RouteImage(root(), File("/data/local/tmp/not-exist.png")))
    }

    @Test
    fun settingsStatsMusicAndModePagesBackOut() {
        openAndBack("设置", SettingsScreen(root()), "设置")
        openAndBack("战绩", StatsScreen(root()), "战绩")
        openAndBack("音乐库", MusicScreen(root()))
        openAndBack("模式选择", ModeScreen(root(), "gomoku"), "选择对局方式")
    }

    @Test
    fun modeTo2048AndBackTwiceReturnsHome() {
        rule.waitForIdle()
        rule.runOnUiThread { root().push(ModeScreen(root(), "2048")) }
        rule.waitForIdle()
        rule.onNodeWithText("选择对局方式").assertExists()

        rule.onNodeWithText("开始挑战").performClick()
        rule.waitForIdle()
        assertTrue(root().depth() == 3)
        rule.onNodeWithText("2048").assertExists()

        // 点页面里的「返回」圆钮（2048 底栏只留图标，语义在 contentDescription）
        rule.onNodeWithContentDescription("返回").performClick()
        rule.waitForIdle()
        assertEquals(2, root().depth())
        rule.onNodeWithText("选择对局方式").assertExists()

        rule.activity.onBackPressedDispatcher.onBackPressed()
        rule.waitForIdle()
        assertEquals(1, root().depth())
        rule.onNodeWithText("棋弈").assertExists()
    }
}
