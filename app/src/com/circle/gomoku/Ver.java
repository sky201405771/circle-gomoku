package com.circle.gomoku;

import android.content.Context;

/**
 * 版本号文案统一入口。
 * 之前各页面各自硬编码，升级后首页还显示旧版本，容易让人以为没装上。
 */
public final class Ver {

    private static String cache;

    private Ver() {
    }

    public static String label(Context c) {
        if (cache != null) return cache;
        String name = "7.9.2";
        int code = 82;
        try {
            android.content.pm.PackageInfo pi =
                    c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            if (pi.versionName != null && pi.versionName.length() > 0) name = pi.versionName;
            if (pi.versionCode > 0) code = pi.versionCode;
        } catch (Exception ignored) {
            // 测试环境或异常情况下用内置值兜底
        }
        cache = "版本 " + name + "（" + code + "）";
        return cache;
    }
}
