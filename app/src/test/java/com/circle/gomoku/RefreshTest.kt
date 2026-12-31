package com.circle.gomoku

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w192dp-h192dp-round")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RefreshTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun root() = rule.activity.legacyRoot!!

    @Test
    fun homeExitDialogAppears() {
        rule.waitForIdle()
        rule.activity.onBackPressedDispatcher.onBackPressed()
        rule.waitForIdle()
        rule.onNodeWithText("退出棋弈？").assertExists()
    }

    @Test
    fun settingToggleUpdatesVisibleValue() {
        rule.waitForIdle()
        rule.runOnUiThread { root().push(SettingsGameScreen(root())) }
        rule.waitForIdle()
        rule.onNodeWithText("15 路").assertExists()
        rule.onNodeWithText("五子棋棋盘").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("19 路").onFirst().assertExists()
    }

    @Test
    fun boardControlsStayInsideRoundScreenAndRespond() {
        rule.waitForIdle()
        val bs = BoardScreen(root(), Games.GOMOKU, "pvp")
        rule.runOnUiThread { root().push(bs) }
        rule.waitForIdle()
        // 底栏按键全部落在圆内：中心距屏幕中心不超过半径的 92%
        val sz = rule.onRoot().fetchSemanticsNode().size
        val half = kotlin.math.min(sz.width, sz.height) / 2f
        for (label in listOf("返回", "悔棋", "提示", "托管", "重开", "放大棋盘", "手势对弈")) {
            val node = rule.onNodeWithContentDescription(label).fetchSemanticsNode()
            val b = node.boundsInRoot
            val cx = b.left + b.width / 2f
            val cy = b.top + b.height / 2f
            val d = kotlin.math.hypot((cx - sz.width / 2f).toDouble(), (cy - sz.height / 2f).toDouble())
            assertTrue("$label 应在圆屏内，实际距圆心 $d / $half", d < half * 0.92)
            assertTrue("$label 应有足够点击面积", b.width >= half * 0.2f && b.height >= half * 0.2f)
        }
        // 放大键单击切档
        rule.onNodeWithContentDescription("放大棋盘").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("1.4×").assertExists()
        // 返回键能回首页
        rule.onNodeWithContentDescription("返回").performClick()
        rule.waitForIdle()
        assertTrue(root().depth() == 1)
    }

    @Test
    fun boardResultDialogShowsWhenGameEnds() {
        rule.waitForIdle()
        val bs = BoardScreen(root(), Games.GOMOKU, "pvp")
        rule.runOnUiThread { root().push(bs) }
        rule.waitForIdle()
        rule.runOnUiThread {
            bs.showResult = true
            bs.endTitle = "黑胜"
            bs.endSub = "五子连珠"
            root().notifyUi()
        }
        rule.waitForIdle()
        rule.onNodeWithText("黑胜").assertExists()
        rule.onNodeWithText("再来一局").assertExists()
        rule.onNodeWithText("返回").assertExists()
    }
}
