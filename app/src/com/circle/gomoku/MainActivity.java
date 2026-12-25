package com.circle.gomoku;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

public class MainActivity extends Activity {

    public static final int REQ_PICK = 0x501;
    private static boolean pickBoard = false;

    private RootView root;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window w = getWindow();
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.BLACK));
        w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 21) {
            w.setStatusBarColor(Color.BLACK);
            w.setNavigationBarColor(Color.BLACK);
        }
        // 必须先打开存储，否则 Settings.load() 读到默认值、save() 写进空气
        Store.init(this);
        Sfx.init(this);
        Settings.deviceRound = getResources().getConfiguration().isScreenRound();
        Settings.load();
        Music.init(this);
        Theme.apply();
        root = new RootView(this);
        setContentView(root);
        hideSystemBars();
        // 自动检测更新：后台静默查一次，只提示不强制
        root.autoCheckUpdate();
    }

    private void hideSystemBars() {
        Window w = getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
            android.view.WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                c.hide(android.view.WindowInsets.Type.statusBars());
                c.setSystemBarsBehavior(
                        android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            w.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemBars();
            // 表冠以按键形式下发时需要视图持有焦点
            if (root != null) root.requestFocus();
        }
    }

    /** 调起系统文件选择器。优先 OPEN_DOCUMENT，失败再退到 GET_CONTENT。 */
    public static void requestPick(Activity a, boolean board) {
        pickBoard = board;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            a.startActivityForResult(i, REQ_PICK);
            return;
        } catch (Throwable ignored) {
        }
        Intent g = new Intent(Intent.ACTION_GET_CONTENT);
        g.addCategory(Intent.CATEGORY_OPENABLE);
        g.setType("image/*");
        g.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            a.startActivityForResult(g, REQ_PICK);
        } catch (Throwable t) {
            if (a instanceof MainActivity) ((MainActivity) a).toast("没有可用的文件管理器");
        }
    }

    private void toast(String s) {
        if (root != null) root.toast(s);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PICK) return;
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        boolean ok = Bg.importImage(this, uri, pickBoard);
        toast(ok ? (pickBoard ? "棋盘背景已更新" : "主界面背景已更新")
                : "图片读取失败");
        if (root != null) root.onImagePicked(pickBoard);
    }

    @Override
    public void onBackPressed() {
        if (!root.onBack()) super.onBackPressed();
    }

    /**
     * 表冠兜底：华为手表把旋转下发成方向键 / 音量键，这类事件可能到不了
     * 视图（没有焦点时直接被系统吞掉），所以在 Activity 这一层先接一次。
     */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (root != null && root.handleKeyEvent(event)) return true;
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent ev) {
        if (root != null && root.handleMotionEvent(ev)) return true;
        return super.dispatchGenericMotionEvent(ev);
    }

    @Override
    protected void onPause() {
        if (root != null) root.onPauseApp();
        // 切后台时浮出小球。onPause 之后系统可能不再允许启动前台服务，
        // 所以这里吞掉异常 —— onUserLeaveHint 已经先试过一次了。
        if (Settings.floatOn && Perm.overlay(this)) FloatService.show(this);
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        FloatService.hide(this);
        if (root != null) root.onResumeApp();
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (Settings.floatOn && Perm.overlay(this)) FloatService.show(this);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (root == null) return;
        boolean ok = grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (requestCode == Perm.REQ_STORAGE) {
            root.toast(ok ? "已获得文件访问权限" : "没有权限，文件列表会是空的");
        } else if (requestCode == Perm.REQ_AUDIO) {
            root.toast(ok ? "已获得音频权限" : "没有音频权限，扫描不到音乐");
        } else if (requestCode == Perm.REQ_NOTIF) {
            root.toast(ok ? "通知已开启" : "通知被关闭，后台控制不会显示");
        }
        root.refreshCurrent();
    }
}
