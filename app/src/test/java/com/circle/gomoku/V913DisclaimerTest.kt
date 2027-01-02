package com.circle.gomoku

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** v9.1.3：关于页新增免责声明入口，点开可读全文，返回先回关于页再回首页。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w233dp-h233dp-round-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V913DisclaimerTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun disclaimerEntryAndBack() {
        rule.waitForIdle()
        // 首页滚到底部的小按钮行
        rule.onNode(hasScrollAction()).performScrollToNode(hasText("关于"))
        rule.waitForIdle()
        rule.onNodeWithText("关于").performClick()
        rule.waitForIdle()

        // 关于页：一进来就能看到免责声明按钮（不必滚动，也不会被返回胶囊压住）
        rule.onNodeWithText("免责声明").performClick()
        rule.waitForIdle()

        // 子页：标题 + 正文段落
        rule.onAllNodesWithText("按现状提供", substring = true).onFirst().assertExists()
        rule.onAllNodesWithText("仅供娱乐", substring = true).onFirst().assertExists()

        // 返回：先关掉免责声明，回到关于页
        rule.activity.onBackPressedDispatcher.onBackPressed()
        rule.waitForIdle()
        rule.onAllNodesWithText("按现状提供", substring = true).assertCountEquals(0)
        rule.onAllNodesWithText("免责声明").onFirst().assertExists()

        // 再返回：回到首页
        rule.activity.onBackPressedDispatcher.onBackPressed()
        rule.waitForIdle()
        rule.onAllNodesWithText("五子棋").onFirst().assertExists()
    }
}
