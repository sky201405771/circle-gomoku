package com.circle.gomoku

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import com.circle.gomoku.ui.QIYI_EDGE_ALPHA
import com.circle.gomoku.ui.QIYI_EDGE_SCALE
import com.circle.gomoku.ui.lyricIndex
import com.circle.gomoku.ui.lyricsOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** v9.0.5 修复项的回归测试：圆屏按键、人生重开、播放/歌词、设置滑轨、文件表冠、彩蛋与 LRC。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w192dp-h192dp-round")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V905FixesTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun root() = rule.activity.legacyRoot!!

    @After
    fun tearDown() {
        rule.runOnUiThread {
            Settings.bgBlur = 0
            Settings.bgBright = 100
            Settings.glassBlur = 35
            Settings.glassOn = false
            Settings.bgHome = ""
            Settings.save()
            Bg.clear(rule.activity, false)
        }
    }

    /** 断言文本按钮整体落在圆屏内，不被弧形边缘裁切。 */
    private fun assertInsideRound(label: String, contentDesc: Boolean = false) {
        val node = if (contentDesc) {
            rule.onNodeWithContentDescription(label)
        } else {
            rule.onNodeWithText(label)
        }
        val b = node.fetchSemanticsNode().boundsInRoot
        val rootSize = rule.onRoot().fetchSemanticsNode().size.toSize()
        val cx = rootSize.width / 2f
        val cy = rootSize.height / 2f
        val radius = minOf(rootSize.width, rootSize.height) / 2f
        for (x in listOf(b.left, b.right)) {
            for (y in listOf(b.top, b.bottom)) {
                assertTrue(
                    "$label 超出圆屏范围 (${x.toInt()},${y.toInt()}) r=${radius.toInt()}",
                    (x - cx) * (x - cx) + (y - cy) * (y - cy) <= (radius + 2f) * (radius + 2f),
                )
            }
        }
    }

    @Test
    fun soupHintCounterAndArcButtonsFitRound() {
        rule.waitForIdle()
        rule.runOnUiThread { root().push(RouteSoup(root())) }
        rule.waitForIdle()
        rule.onNodeWithText("提示1/2").assertExists()
        rule.onNodeWithText("提示1/2").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("提示一", substring = true).onFirst().assertExists()
        rule.onNodeWithText("提示2/2").assertExists()
        for (label in listOf("提示2/2", "揭晓", "换一题")) assertInsideRound(label)
        assertInsideRound("返回", contentDesc = true)
    }

    @Test
    fun arcButtonsFitRoundOnGames() {
        rule.waitForIdle()
        val pages = listOf(
            "2048" to Route2048(root()),
            "台球" to RoutePool(root()),
            "井字棋" to BoardScreen(root(), Games.TTT, "pvp"),
        )
        for ((name, s) in pages) {
            rule.runOnUiThread { root().push(s) }
            rule.waitForIdle()
            assertInsideRound("返回", contentDesc = true)
            rule.activity.onBackPressedDispatcher.onBackPressed()
            rule.waitForIdle()
            assertEquals("$name 应返回首页", 1, root().depth())
        }
    }

    @Test
    fun lifeTalentsAreDisplayed() {
        rule.waitForIdle()
        rule.runOnUiThread { root().push(RouteLife(root(), false)) }
        rule.waitForIdle()
        rule.onNodeWithText("人生重开").assertExists()
        val names = listOf(
            "天生丽质", "过目不忘", "铁打的身体", "金汤匙", "乐天派", "早慧",
            "运动细胞", "会来事", "书虫", "社交达人", "心大", "艺术细胞",
            "人间清醒", "劳碌命", "命硬", "锦鲤", "钝感力", "老来福",
            "普通天赋", "苦尽甘来",
        )
        assertTrue("天赋列表应至少显示一个词条", names.any {
            rule.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty()
        })
    }

    @Test
    fun playerBackPillAndLyricsPageWork() {
        val dir = File("/tmp/qiyi_test_music").apply { mkdirs() }
        val mp3 = File(dir, "v905_lyric_test.mp3").apply { writeBytes(byteArrayOf(0, 1, 2, 3)) }
        File(dir, "v905_lyric_test.lrc").writeText(
            "[00:01.00]第一句测试歌词\n[00:03.50]第二句测试歌词\n",
            Charsets.UTF_8,
        )
        val idx = Music.adopt(mp3)
        assertTrue(idx >= 0)
        rule.runOnUiThread { Music.play(rule.activity, idx) }
        rule.waitForIdle()
        rule.runOnUiThread { root().push(RoutePlayer(root())) }
        rule.waitForIdle()

        // 播放页底部返回胶囊能退出
        rule.onNodeWithText("返回").assertExists()
        // 弧排歌词按钮进入歌词页
        rule.onNodeWithContentDescription("歌词").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("歌词").assertExists()
        rule.onAllNodesWithText("第一句测试歌词").onFirst().assertExists()
        // 歌词页返回先退歌词，再退播放页
        rule.onNodeWithText("返回").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("歌词").assertExists()
        rule.onNodeWithText("返回").performClick()
        rule.waitForIdle()
        assertEquals(1, root().depth())
    }

    @Test
    fun appearanceSliderDrags() {
        rule.waitForIdle()
        rule.runOnUiThread { root().push(AppearanceScreen(root())) }
        rule.waitForIdle()
        for (i in 0 until 40) {
            val b = rule.onAllNodesWithText("背景模糊").fetchSemanticsNodes()
                .firstOrNull { it.boundsInRoot.width > 30f && it.boundsInRoot.top >= 28f && it.boundsInRoot.bottom <= 145f }
            if (b != null) {
                val px = with(rule.density) { 14.dp.toPx() }
                val y = b.boundsInRoot.bottom + px
                val x = b.boundsInRoot.left + b.boundsInRoot.width * 0.78f
                rule.onRoot().performTouchInput { click(Offset(x, y)) }
                rule.waitForIdle()
                assertTrue("拖动背景模糊滑轨后 Settings.bgBlur 应变化", Settings.bgBlur > 0)
                return
            }
            rule.onRoot().performTouchInput {
                swipe(
                    start = Offset(width * 0.5f, height * 0.72f),
                    end = Offset(width * 0.5f, height * 0.52f),
                    durationMillis = 120,
                )
            }
            rule.waitForIdle()
        }
        assertTrue("应能滚到背景模糊滑轨", false)
    }

    @Test
    fun filesPageRegistersCrownHandler() {
        rule.waitForIdle()
        rule.runOnUiThread { root().push(RouteFiles(root())) }
        rule.waitForIdle()
        assertNotNull("文件页应接管表冠/滚轮", root().crownHandler)
        rule.activity.onBackPressedDispatcher.onBackPressed()
        rule.waitForIdle()
        assertEquals(1, root().depth())
    }

    @Test
    fun aboutQrEasterEggStillWorks() {
        rule.waitForIdle()
        rule.runOnUiThread { root().push(AboutScreen(root())) }
        rule.waitForIdle()
        for (i in 0 until 30) {
            val qr = rule.onAllNodesWithContentDescription("捐赠二维码", substring = true)
                .fetchSemanticsNodes()
                .firstOrNull { it.boundsInRoot.width > 60f && it.boundsInRoot.top >= 20f && it.boundsInRoot.bottom <= 196f }
            if (qr != null) {
                repeat(5) { rule.onNodeWithContentDescription("捐赠二维码").performClick() }
                rule.waitForIdle()
                rule.onNodeWithText("被你发现啦😘").assertExists()
                rule.onNodeWithText("别扫啦，这里只有一句谢谢").assertExists()
                return
            }
            rule.onRoot().performTouchInput {
                swipe(
                    start = Offset(width * 0.5f, height * 0.76f),
                    end = Offset(width * 0.5f, height * 0.34f),
                    durationMillis = 120,
                )
            }
            rule.waitForIdle()
        }
        assertTrue("应能滚到捐赠二维码", false)
    }

    @Test
    fun swipeBackPartialDragSpringsBackWithoutPopping() {
        rule.waitForIdle()
        rule.runOnUiThread { root().push(SettingsGameScreen(root())) }
        rule.waitForIdle()
        // 只拉出约 12dp（低于 44dp 阈值、速度也不够），应回弹且不退栈
        rule.onRoot().performTouchInput {
            swipe(
                start = Offset(width * 0.08f, height * 0.5f),
                end = Offset(width * 0.08f + 24f, height * 0.5f),
                durationMillis = 220,
            )
        }
        rule.waitForIdle()
        assertEquals(2, root().depth())
        rule.onNodeWithText("对局设置").assertExists()
    }

    @Test
    fun lrcParserReadsMultiTimestampsAndFindsLine() {
        val f = File("/tmp/qiyi_test_music").apply { mkdirs() }
        val audio = File(f, "lrc_parse.mp3").apply { writeBytes(byteArrayOf(1, 2)) }
        File(f, "lrc_parse.lrc").writeText(
            "[00:00.50]前奏\n[00:02.00][00:06.00]副歌\n[00:09.123]尾奏\n",
            Charsets.UTF_8,
        )
        val lines = lyricsOf(audio.absolutePath)
        assertEquals(4, lines.size)
        assertEquals(500, lines[0].timeMs)
        assertEquals("副歌", lines[1].text)
        assertEquals(6000, lines[2].timeMs)
        assertEquals(9123, lines[3].timeMs)
        assertEquals(-1, lyricIndex(lines, 100))
        assertEquals(0, lyricIndex(lines, 500))
        assertEquals(1, lyricIndex(lines, 2500))
        assertEquals(3, lyricIndex(lines, 99999))
    }

    @Test
    fun listScalingIsStrongerThanWearDefault() {
        assertTrue("edgeScale 应小于官方默认 0.7", QIYI_EDGE_SCALE < 0.7f)
        assertTrue("edgeAlpha 应小于官方默认 0.5", QIYI_EDGE_ALPHA < 0.5f)
    }

    @Test
    fun glassBrightnessFollowsBackgroundBrightness() {
        val ctx = rule.activity
        val src = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
        val c0 = Canvas(src)
        c0.drawColor(Color.rgb(128, 128, 128))
        File(ctx.filesDir, "bg_home.jpg").outputStream().use {
            src.compress(Bitmap.CompressFormat.JPEG, 92, it)
        }

        fun cardLuma(bright: Int): Int {
            Settings.bgHome = "bg_home.jpg"
            Settings.glassOn = true
            Settings.bgBlur = 0
            Settings.glassBlur = 0
            Settings.bgBright = bright
            Settings.save()
            Bg.load(ctx)
            val out = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            Bg.draw(c, false, 200f, 200f)
            Bg.glass(c, RectF(40f, 80f, 160f, 120f), 12f)
            val col = out.getPixel(100, 100)
            return (299 * Color.red(col) + 587 * Color.green(col) + 114 * Color.blue(col)) / 1000
        }

        val dim = cardLuma(40)
        val normal = cardLuma(100)
        val bright = cardLuma(170)
        assertTrue("暗背景 $dim 应暗于标准 $normal", dim < normal)
        assertTrue("标准 $normal 应暗于亮背景 $bright", normal < bright)
    }
}
