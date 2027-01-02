package com.circle.gomoku

import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.toSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * v9.1.2 回归：
 * 1. 扫雷设置弹窗在圆屏居中（此前直接贴到屏幕左上角）；
 * 2. 人生重开开挂模式：全部天赋随便选（不限 3 个），并与正常人生分开。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w233dp-h233dp-round-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V912FixesTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun root() = rule.activity.legacyRoot!!

    private fun assertMenuCentered(label: String) {
        val b = rule.onNodeWithContentDescription(label).fetchSemanticsNode().boundsInRoot
        val rootSize = rule.onAllNodes(isRoot()).onFirst().fetchSemanticsNode().size.toSize()
        val cx = rootSize.width / 2f
        val cy = rootSize.height / 2f
        assertTrue(
            "弹窗水平应居中：中心 x=${b.center.x}，屏幕中心 x=$cx",
            abs(b.center.x - cx) < 16f,
        )
        assertTrue(
            "弹窗垂直应居中：中心 y=${b.center.y}，屏幕中心 y=$cy",
            abs(b.center.y - cy) < 20f,
        )
    }

    @Test
    fun minesMenuCenteredOnRound() {
        rule.runOnUiThread { root().push(RouteMines(root())) }
        rule.waitForIdle()
        rule.onAllNodesWithText("雷 ", substring = true).onFirst().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("扫雷设置").assertExists()
        assertMenuCentered("扫雷设置")
    }

    @Test
    fun cheatModeAllTalentsUnlimited() {
        rule.runOnUiThread { root().push(RouteLife(root(), true)) }
        rule.waitForIdle()
        // 标题与副标题明确标出开挂模式
        rule.onAllNodesWithText("人生重开 · 开挂").onFirst().assertExists()
        rule.onAllNodesWithText("全天赋任选", substring = true).onFirst().assertExists()

        // 依次把前 4 个天赋全选上：正常模式最多 3 个，开挂模式不限
        for (i in 0 until 4) {
            rule.onNode(hasScrollToIndexAction()).performScrollToIndex(i)
            rule.waitForIdle()
            rule.onAllNodesWithText(LifeData.TALENTS[i].name).onFirst().performClick()
            rule.waitForIdle()
        }
        rule.onAllNodesWithText("已选 4", substring = true).onFirst().assertExists()

        // 下一步进入点数页：开挂 60 点
        rule.onNodeWithText("下一步").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("剩余点数 60", substring = true).onFirst().assertExists()
        rule.onAllNodesWithText("开挂", substring = true).onFirst().assertExists()
    }

    @Test
    fun normalLifeStillCapsAtThreeAndSeparate() {
        rule.runOnUiThread { root().push(RouteLife(root(), false)) }
        rule.waitForIdle()
        rule.onAllNodesWithText("人生重开").onFirst().assertExists()
        rule.onAllNodesWithText("选 0/3 个词条").onFirst().assertExists()

        val done = HashSet<String>()
        var guard = 0
        while (done.size < 4 && guard < 24) {
            guard++
            var tapped = false
            for (t in LifeData.TALENTS) {
                if (t.name in done) continue
                if (rule.onAllNodesWithText(t.name).fetchSemanticsNodes().isNotEmpty()) {
                    rule.onAllNodesWithText(t.name).onFirst().performClick()
                    rule.waitForIdle()
                    done.add(t.name)
                    tapped = true
                    break
                }
            }
            if (!tapped) {
                rule.onNode(hasScrollToIndexAction()).performScrollToIndex(done.size)
                rule.waitForIdle()
            }
        }
        assertEquals(4, done.size)
        // 第 4 个被上限挡住，仍是 3/3
        rule.onAllNodesWithText("3/3", substring = true).onFirst().assertExists()

        // 正常人生点数仍是 20
        rule.onNodeWithText("下一步").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("剩余点数 20").onFirst().assertExists()
    }
}
