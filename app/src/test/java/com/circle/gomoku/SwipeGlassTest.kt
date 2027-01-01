package com.circle.gomoku

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 右滑返回与毛玻璃卡片的回归测试。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w192dp-h192dp-round")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SwipeGlassTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun root() = rule.activity.legacyRoot!!

    @After
    fun tearDown() {
        rule.runOnUiThread {
            Settings.glassOn = false
            Settings.save()
        }
    }

    private fun swipeFromLeft() {
        rule.onRoot().performTouchInput {
            swipe(
                start = Offset(width * 0.08f, height * 0.5f),
                end = Offset(width * 0.80f, height * 0.5f),
                durationMillis = 180,
            )
        }
        rule.waitForIdle()
    }

    @Test
    fun swipeRightPopsListPageBackHome() {
        rule.waitForIdle()
        rule.runOnUiThread { root().push(SettingsGameScreen(root())) }
        rule.waitForIdle()
        assertEquals(2, root().depth())

        swipeFromLeft()
        assertEquals(1, root().depth())
        rule.onNodeWithText("棋弈").assertExists()
    }

    @Test
    fun swipeRightOnHomeAsksExitConfirm() {
        rule.waitForIdle()
        swipeFromLeft()
        rule.onNodeWithText("退出棋弈？").assertExists()
        rule.onNodeWithText("取消").assertExists()
    }

    @Test
    fun verticalScrollDoesNotTriggerSwipeBack() {
        rule.waitForIdle()
        rule.runOnUiThread { root().push(SettingsGameScreen(root())) }
        rule.waitForIdle()
        rule.onRoot().performTouchInput {
            swipe(
                start = Offset(width * 0.1f, height * 0.75f),
                end = Offset(width * 0.1f, height * 0.2f),
                durationMillis = 180,
            )
        }
        rule.waitForIdle()
        assertEquals(2, root().depth())
    }

    @Test
    fun glassToggleWorksOnCards() {
        rule.waitForIdle()
        rule.runOnUiThread { root().push(AppearanceScreen(root())) }
        rule.waitForIdle()
        rule.onNodeWithText("外观与背景").assertExists()
        // 滚到「毛玻璃卡片」落在可点区域（圆屏边缘的缩放项尺寸接近 0，点不到）
        for (i in 0 until 40) {
            val visible = rule.onAllNodesWithText("毛玻璃卡片").fetchSemanticsNodes()
                .any { it.boundsInRoot.width > 50f && it.boundsInRoot.top >= 20f && it.boundsInRoot.bottom <= 175f }
            if (visible) break
            rule.onRoot().performTouchInput {
                swipe(start = Offset(width * 0.5f, height * 0.72f),
                    end = Offset(width * 0.5f, height * 0.52f), durationMillis = 120)
            }
            rule.waitForIdle()
        }
        rule.onNodeWithText("毛玻璃卡片").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("已开启").assertExists()

        // 首页与海龟汤卡片在毛玻璃开启下渲染正常
        rule.activity.onBackPressedDispatcher.onBackPressed()
        rule.waitForIdle()
        rule.runOnUiThread { root().push(RouteSoup(root())) }
        rule.waitForIdle()
        rule.onAllNodesWithText("海龟汤").onFirst().assertExists()
    }
}
