package com.circle.gomoku

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import com.circle.gomoku.ui.QiyiApp
import com.circle.gomoku.ui.QiyiTheme

/**
 * 应用入口：Compose + 官方 Wear Material 3 外壳。
 *
 * 旧版自绘页面在迁移完成前由 [com.circle.gomoku.ui.LegacyHost] 以 AndroidView 托管；
 * 它们需要 Activity 级的文件选择器与会话回调，所以这里保留同名静态入口。
 */
class MainActivity : ComponentActivity() {

    companion object {
        /** 旧自绘页面（背景图选择）调起系统文件选择器时走这里。 */
        @JvmStatic
        fun requestPick(a: Activity, board: Boolean) {
            (a as? MainActivity)?.askPick(board)
        }
    }

    /** 页面栈宿主：旧逻辑的 push/pop 与传感器都在它身上，Compose 只读它的当前页。 */
    @Volatile
    var legacyRoot: RootView? = null

    /** 与 [legacyRoot] 相同的对象，非空语义；Compose 侧用它驱动导航。 */
    lateinit var root: RootView
        private set

    private var pickingBoard = false

    private val picker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            val ok = Bg.importImage(this, uri, pickingBoard)
            val msg = if (ok) {
                if (pickingBoard) "棋盘背景已更新" else "主界面背景已更新"
            } else {
                "图片读取失败"
            }
            legacyRoot?.toast(msg)
            legacyRoot?.onImagePicked(pickingBoard)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val w = window
        w.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 21) {
            w.statusBarColor = Color.BLACK
            w.navigationBarColor = Color.BLACK
        }

        // 先打开存储，否则 Settings.load() 读到默认值、save() 写进空气
        Store.init(this)
        Sfx.init(this)
        Settings.deviceRound = resources.configuration.isScreenRound
        Settings.load()
        Music.init(this)
        Theme.apply()

        // 页面栈宿主：Compose 外壳常驻挂载它，列表/设置等页面改由 Compose 渲染，
        // 棋盘等自绘盘面仍由它绘制。关掉旧转场，避免动画在不可见视图上卡住返回。
        root = RootView(this).also {
            it.animations = false
            legacyRoot = it
        }
        setContent {
            QiyiTheme {
                QiyiApp(this, root)
            }
        }
        // 必须等 setContent 之后：API 30+ 的 window.insetsController 依赖已创建的 DecorView
        hideSystemBars()
    }

    private fun hideSystemBars() {
        val w = window
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false)
            w.insetsController?.let { c ->
                c.hide(android.view.WindowInsets.Type.statusBars())
                c.systemBarsBehavior =
                    android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            w.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
        }
    }

    private fun askPick(board: Boolean) {
        pickingBoard = board
        try {
            picker.launch("image/*")
        } catch (t: Throwable) {
            legacyRoot?.toast("没有可用的文件管理器")
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // 表冠兜底：华为手表把旋转下发成方向键 / 音量键，先给画布宿主接一次。
        // Compose 页面由 Wear 列表自己处理表冠，这里不要抢。
        val r = legacyRoot
        if (r != null && (r.canvasScreen() || r.crownHandler != null) && r.handleKeyEvent(event)) return true
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        val r = legacyRoot
        if (r != null && (r.canvasScreen() || r.crownHandler != null) && r.handleMotionEvent(ev)) return true
        return super.dispatchGenericMotionEvent(ev)
    }

    override fun onPause() {
        legacyRoot?.onPauseApp()
        if (Settings.floatOn && Perm.overlay(this)) FloatService.show(this)
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        FloatService.hide(this)
        legacyRoot?.onResumeApp()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Settings.floatOn && Perm.overlay(this)) FloatService.show(this)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val r = legacyRoot ?: return
        val ok = grantResults.isNotEmpty()
                && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
        when (requestCode) {
            Perm.REQ_STORAGE -> r.toast(if (ok) "已获得文件访问权限" else "没有权限，文件列表会是空的")
            Perm.REQ_AUDIO -> r.toast(if (ok) "已获得音频权限" else "没有音频权限，扫描不到音乐")
            Perm.REQ_NOTIF -> r.toast(if (ok) "通知已开启" else "通知被关闭，后台控制不会显示")
        }
        r.refreshCurrent()
    }
}
