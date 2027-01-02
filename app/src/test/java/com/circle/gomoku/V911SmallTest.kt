package com.circle.gomoku

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.toSize
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 192dp 小圆表：三页顶栏/底栏按键同样完整落在圆内。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w192dp-h192dp-round-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V911SmallTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun root() = rule.activity.legacyRoot!!

    private fun assertInsideRound(label: String, index: Int = 0) {
        val nodes = rule.onAllNodesWithText(label)
        val node = if (index == 0) nodes.onFirst() else nodes[index]
        val b = node.fetchSemanticsNode().boundsInRoot
        val rc = minOf(b.width, b.height) / 2f
        val d = rc - rc * 0.7071f
        val pts = listOf(
            b.left + rc to b.top, b.right - rc to b.top,
            b.left + rc to b.bottom, b.right - rc to b.bottom,
            b.left to b.top + rc, b.right to b.top + rc,
            b.left to b.bottom - rc, b.right to b.bottom - rc,
            b.left + d to b.top + d, b.right - d to b.top + d,
            b.left + d to b.bottom - d, b.right - d to b.bottom - d,
            b.center.x to b.center.y,
        )
        val rootSize = rule.onRoot().fetchSemanticsNode().size.toSize()
        val cx = rootSize.width / 2f
        val cy = rootSize.height / 2f
        val radius = minOf(rootSize.width, rootSize.height) / 2f
        for ((x, y) in pts) {
            assertTrue(
                "$label 超出小圆屏 (${x.toInt()},${y.toInt()}) r=${radius.toInt()}",
                (x - cx) * (x - cx) + (y - cy) * (y - cy) <= (radius + 2f) * (radius + 2f),
            )
        }
    }

    @Test
    fun minesChipsInsideSmallRound() {
        rule.runOnUiThread { root().push(RouteMines(root())) }
        rule.waitForIdle()
        assertInsideRound("雷 10", 0)
        assertInsideRound("全屏")
        assertInsideRound("重开")
    }

    @Test
    fun mazeChipsInsideSmallRound() {
        rule.runOnUiThread { root().push(RouteMaze(root())) }
        rule.waitForIdle()
        assertInsideRound("全屏")
        assertInsideRound("重开")
    }

    @Test
    fun lifePointButtonsInsideSmallRound() {
        rule.runOnUiThread { root().push(RouteLife(root(), false)) }
        rule.waitForIdle()
        for (t in LifeData.TALENTS) {
            if (rule.onAllNodesWithText(t.name).fetchSemanticsNodes().isNotEmpty()) {
                rule.onAllNodesWithText(t.name).onFirst().performClick()
                break
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("下一步").performClick()
        rule.waitForIdle()
        assertInsideRound("重置")
        assertInsideRound("开始")
        assertInsideRound("颜值")
    }
}
