package com.circle.gomoku;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;

/** 运行时权限：全文件访问、媒体音频、通知、悬浮窗、安装包。 */
public final class Perm {

    public static final int REQ_STORAGE = 0x601;
    public static final int REQ_AUDIO = 0x602;
    public static final int REQ_NOTIF = 0x603;

    /** 仅供单测 / 截图跳过系统权限判断，生产环境恒为 false。 */
    static boolean forceAllFiles = false;

    private Perm() {
    }

    /** Android 11 起所有文件访问是一个独立开关，不是运行时权限。 */
    public static boolean allFiles(Context c) {
        if (forceAllFiles) return true;
        if (c == null) return false;
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                return Environment.isExternalStorageManager();
            } catch (Throwable t) {
                return false;
            }
        }
        if (Build.VERSION.SDK_INT >= 23) {
            return c.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    /** 音乐扫描要的权限：33 起是 READ_MEDIA_AUDIO，之前是读存储。 */
    public static boolean mediaAudio(Context c) {
        if (allFiles(c)) return true;
        if (Build.VERSION.SDK_INT >= 33) {
            return c.checkSelfPermission("android.permission.READ_MEDIA_AUDIO")
                    == PackageManager.PERMISSION_GRANTED;
        }
        return allFiles(c);
    }

    public static boolean notifications(Context c) {
        if (Build.VERSION.SDK_INT < 33) return true;
        return c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean overlay(Context c) {
        if (Build.VERSION.SDK_INT < 23) return true;
        try {
            return Settings.canDrawOverlays(c);
        } catch (Throwable t) {
            return false;
        }
    }

    /** 安装未知来源应用（Android 8 起按应用授权）。 */
    public static boolean install(Context c) {
        if (Build.VERSION.SDK_INT < 26) return true;
        try {
            return c.getPackageManager().canRequestPackageInstalls();
        } catch (Throwable t) {
            return false;
        }
    }

    // ---------------- 申请 ----------------

    /** 全文件访问：11+ 跳系统开关页；6~10 走运行时权限。 */
    public static void askAllFiles(Activity a) {
        if (a == null) return;
        if (Build.VERSION.SDK_INT >= 30) {
            // 这个页面不接受 package: data，统一打开应用列表让用户自己找「棋弈」
            try {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                return;
            } catch (Throwable ignored) {
            }
        }
        if (Build.VERSION.SDK_INT >= 23) {
            a.requestPermissions(new String[]{
                    android.Manifest.permission.READ_EXTERNAL_STORAGE,
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE
            }, REQ_STORAGE);
        }
    }

    public static void askAudio(Activity a) {
        if (a == null) return;
        if (Build.VERSION.SDK_INT >= 33) {
            a.requestPermissions(new String[]{"android.permission.READ_MEDIA_AUDIO"}, REQ_AUDIO);
        } else {
            askAllFiles(a);
        }
    }

    public static void askNotifications(Activity a) {
        if (a == null || Build.VERSION.SDK_INT < 33) return;
        a.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
    }

    public static void askOverlay(Activity a) {
        if (a == null) return;
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + a.getPackageName()));
            a.startActivity(i);
        } catch (Throwable t) {
            try {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
            } catch (Throwable ignored) {
            }
        }
    }

    public static void askInstall(Activity a) {
        if (a == null || Build.VERSION.SDK_INT < 26) return;
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + a.getPackageName()));
            a.startActivity(i);
        } catch (Throwable ignored) {
        }
    }

    /** 给设置页用的一句话状态。 */
    public static String storageState(Context c) {
        return allFiles(c) ? "已授权" : "未授权";
    }
}
