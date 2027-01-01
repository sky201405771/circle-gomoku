package com.circle.gomoku

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * 毛玻璃「亮带」回归测试（真机复现）：
 * LinearGradient 用 Color.pack 的 ColorLong 在部分渲染器上会被画成错色实心带，
 * 卡片顶部出现一条锐利亮带。改用传统 int 颜色渐变后，卡片内部亮度必须平滑。
 * 背景用上亮绿下暗青渐变，高分辨率 + 密度 2。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w233dp-h233dp-round-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShotGlassHiDpiTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun root() = rule.activity.legacyRoot!!

    @Test
    fun shotGlassHiDpi() {
        rule.waitForIdle()
        val ctx: Context = rule.activity
        val src = Bitmap.createBitmap(800, 800, Bitmap.Config.ARGB_8888)
        val c = Canvas(src)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = android.graphics.LinearGradient(
            0f, 0f, 0f, 800f,
            Color.pack(0xB8 / 255f, 0xC8 / 255f, 0x40 / 255f, 1f),
            Color.pack(0x14 / 255f, 0x3C / 255f, 0x3C / 255f, 1f),
            Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 800f, 800f, p)
        p.shader = null
        val f = File(ctx.filesDir, "bg_home.jpg")
        FileOutputStream(f).use { src.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        rule.runOnUiThread {
            Settings.bgHome = "bg_home.jpg"
            Settings.glassOn = true
            Settings.bgBlur = 10
            Settings.glassBlur = 24
            Settings.bgBright = 100
            Settings.save()
            Bg.load(ctx)
            root().notifyUi()
        }
        rule.waitForIdle()
        rule.waitForIdle()

        val w = rule.activity.window
        val bmp = Bitmap.createBitmap(w.decorView.width, w.decorView.height, Bitmap.Config.ARGB_8888)
        w.decorView.draw(Canvas(bmp))
        FileOutputStream("/tmp/shot_glass_hidpi.png").use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

        // 卡片内部逐行亮度必须平滑：坏渐变会在顶部 40% 处压出亮度台阶（>20）。
        // 窗口取卡片内部（避开顶部 0.40f 高光渐变起始处与底部描边的抗锯齿边缘）
        val wpx = bmp.width
        val lums = ArrayList<Float>()
        for (y in 186..276 step 3) {
            val p = bmp.getPixel(wpx / 2, y)
            lums.add(0.2126f * Color.red(p) + 0.7152f * Color.green(p) + 0.0722f * Color.blue(p))
        }
        var maxStep = 0f
        for (i in 1 until lums.size) maxStep = maxOf(maxStep, Math.abs(lums[i] - lums[i - 1]))
        org.junit.Assert.assertTrue("卡片亮度出现台阶: $maxStep", maxStep < 20f)

        rule.runOnUiThread {
            Settings.glassOn = false
            Settings.bgHome = ""
            Settings.save()
        }
    }
}
