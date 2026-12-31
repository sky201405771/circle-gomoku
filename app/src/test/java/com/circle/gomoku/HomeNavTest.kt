package com.circle.gomoku

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertNotNull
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
class HomeNavTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun opensModePageInComposeAndBackReturnsHome() {
        rule.waitForIdle()
        rule.onNodeWithText("五子棋").performClick()
        rule.waitForIdle()

        // 下一级菜单由 Compose 渲染（旧的列表页数据，新的 Wear 组件）
        assertNotNull("页面栈应压入模式选择页", rule.activity.legacyRoot)
        rule.onNodeWithText("选择对局方式").assertExists()
        rule.onNodeWithText("人机对战").assertExists()

        // 返回键 / 右滑返回回到首页
        rule.activity.onBackPressedDispatcher.onBackPressed()
        rule.waitForIdle()
        rule.onNodeWithText("选择对局方式").assertDoesNotExist()
        rule.onNodeWithText("五子棋").assertExists()
        assertTrue("返回后应停在首页", rule.activity.legacyRoot!!.depth() == 1)
    }
}
