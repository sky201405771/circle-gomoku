package com.circle.gomoku

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.toSize
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * v9.1.1 修复项回归：人生重开 / 扫雷 / 重力迷宫 的圆屏按键完整可见可点，
 * 人生重开点数界面修复被滚动条热区挡住的问题，扫雷二级菜单（棋盘大小 / 雷数 / 恢复默认）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w233dp-h233dp-round-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V911FixesTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun root() = rule.activity.legacyRoot!!

    @After
    fun tearDown() {
        rule.runOnUiThread {
            Settings.mineCustom = false
            Settings.mineRows = 10
            Settings.mineCols = 10
            Settings.mineMines = 18
            Settings.save()
        }
    }

    /**
     * 断言节点（文字或 contentDescription）的可见形状整个落在圆屏内。
     * 胶囊/圆钮按两端圆弧采样（包围盒直角点本来就被圆角削掉，直接量矩形角会误报）。
     */
    private fun assertInsideRound(label: String, contentDesc: Boolean = false, index: Int = 0) {
        val node = if (contentDesc) {
            rule.onNodeWithContentDescription(label)
        } else {
            rule.onAllNodesWithText(label).let { nodes ->
                if (index == 0) nodes.onFirst() else nodes[index]
            }
        }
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
                "$label 超出圆屏范围 (${x.toInt()},${y.toInt()}) r=${radius.toInt()}",
                (x - cx) * (x - cx) + (y - cy) * (y - cy) <= (radius + 2f) * (radius + 2f),
            )
        }
    }

    private fun toPoint() {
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
    }

    @Test
    fun lifeTalentButtonsInsideRound() {
        rule.runOnUiThread { root().push(RouteLife(root(), false)) }
        rule.waitForIdle()
        assertInsideRound("返回", contentDesc = true)
        assertInsideRound("重置")
        assertInsideRound("下一步")
    }

    @Test
    fun lifePointPlusClickableAndInsideRound() {
        toPoint()
        // 5 行全部要能看见：最下面的「快乐」行也要在底部按钮之上
        for (attr in listOf("颜值", "智力", "体质", "家境", "快乐")) {
            assertInsideRound(attr)
        }
        assertInsideRound("−", index = 0)
        assertInsideRound("+", index = 4)
        assertInsideRound("重置")
        assertInsideRound("开始")

        rule.onAllNodesWithText("剩余点数 20").onFirst().assertExists()
        // 最右一行的「+」之前被残留滚动条热区吞掉点击，现在必须生效
        rule.onAllNodesWithText("+")[4].performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("剩余点数 19").onFirst().assertExists()
        rule.onAllNodesWithText("+")[4].performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("剩余点数 18").onFirst().assertExists()
    }

    @Test
    fun lifeStageButtonsInsideRoundAndClickable() {
        toPoint()
        rule.onNodeWithText("开始").performClick()
        rule.waitForIdle()
        assertInsideRound("返回", contentDesc = true)
        assertInsideRound("自动")
        assertInsideRound("继续")
        assertInsideRound("重开")
        rule.onNodeWithText("继续").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("第 2 年", substring = true).onFirst().assertExists()
    }

    @Test
    fun minesTopBarInsideRound() {
        rule.runOnUiThread { root().push(RouteMines(root())) }
        rule.waitForIdle()
        assertInsideRound("雷 10", index = 0)
        assertInsideRound("全屏")
        assertInsideRound("重开")
        assertInsideRound("返回")
        // 全屏：退出胶囊完整可见
        rule.onNodeWithText("全屏").performClick()
        rule.waitForIdle()
        assertInsideRound("退出全屏")
    }

    @Test
    fun minesMenuHasSizeMinesAndRestore() {
        rule.runOnUiThread { root().push(RouteMines(root())) }
        rule.waitForIdle()
        rule.onAllNodesWithText("雷 ", substring = true).onFirst().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("扫雷设置").assertExists()
        rule.onNodeWithText("棋盘大小").assertExists()
        rule.onNodeWithText("雷数").assertExists()
        rule.onAllNodesWithText("恢复默认", substring = true).onFirst().assertExists()
        rule.onAllNodesWithText("8×8").onFirst().assertExists()

        // 棋盘大小 +1 → 9×9
        rule.onAllNodesWithText("+")[0].performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("9×9").onFirst().assertExists()
        // 雷数 +1 → 11
        rule.onAllNodesWithText("+")[1].performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("11").onFirst().assertExists()

        // 恢复默认：回到当前难度的标准盘面（8×8 · 10 雷）
        rule.onAllNodesWithText("恢复默认", substring = true).onFirst().performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("8×8").onFirst().assertExists()
        rule.onAllNodesWithText("恢复默认（8×8 · 10 雷）").onFirst().assertExists()

        // 直接点开始：标准盘面不算自定义
        rule.onNodeWithText("开始").performClick()
        rule.waitForIdle()
        assertEquals(false, Settings.mineCustom)
        assertEquals(8, Settings.mineRows)
        assertEquals(8, Settings.mineCols)
        assertEquals(10, Settings.mineMines)
    }

    @Test
    fun minesMenuStartCustomBoard() {
        rule.runOnUiThread { root().push(RouteMines(root())) }
        rule.waitForIdle()
        rule.onAllNodesWithText("雷 ", substring = true).onFirst().performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("+")[0].performClick()
        rule.waitForIdle()
        rule.onNodeWithText("开始").performClick()
        rule.waitForIdle()
        assertTrue(Settings.mineCustom)
        assertEquals(9, Settings.mineRows)
        assertEquals(9, Settings.mineCols)
    }

    @Test
    fun mazeTopBarInsideRound() {
        rule.runOnUiThread { root().push(RouteMaze(root())) }
        rule.waitForIdle()
        assertInsideRound("全屏")
        assertInsideRound("重开")
        assertInsideRound("返回")
        rule.onNodeWithText("全屏").performClick()
        rule.waitForIdle()
        assertInsideRound("退出全屏")
    }
}
