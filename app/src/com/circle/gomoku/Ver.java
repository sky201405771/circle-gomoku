package com.circle.gomoku;

import android.content.Context;

/**
 * 版本号文案统一入口。
 * 之前各页面各自硬编码，升级后首页还显示旧版本，容易让人以为没装上。
 */
public final class Ver {

    /** 安装包的兜底版本号：测试环境拿不到 PackageInfo 时用它。 */
    public static final String FALLBACK_NAME = "8.0.0";
    public static final int FALLBACK_CODE = 83;

    private static String cache;
    private static String name;
    private static int code = -1;

    private Ver() {
    }

    private static void read(Context c) {
        if (name != null) return;
        String n = FALLBACK_NAME;
        int vc = FALLBACK_CODE;
        try {
            android.content.pm.PackageInfo pi =
                    c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            if (pi.versionName != null && pi.versionName.length() > 0) n = pi.versionName;
            if (pi.versionCode > 0) vc = pi.versionCode;
        } catch (Exception ignored) {
            // 测试环境或异常情况下用内置值兜底
        }
        name = n;
        code = vc;
    }

    public static String name(Context c) {
        read(c);
        return name;
    }

    public static int code(Context c) {
        read(c);
        return code;
    }

    public static String label(Context c) {
        if (cache != null) return cache;
        read(c);
        cache = "版本 " + name + "（" + code + "）";
        return cache;
    }
}
