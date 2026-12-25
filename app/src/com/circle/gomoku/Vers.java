package com.circle.gomoku;

import java.util.ArrayList;

/**
 * 内置版本清单（新 → 旧）。
 *
 * <p>这份表是"版本选择下载"的数据源：即使 GitHub API 被限流、或者设备离线，
 * 用户依然能看到全部历史版本并从 raw 拉取。表由发布脚本从 vers.json 生成，
 * 不要手改。</p>
 */
public final class Vers {

    public static class V {
        public final String ver, date, file, zip;

        V(String ver, String date, String file, String zip) {
            this.ver = ver;
            this.date = date;
            this.file = file;
            this.zip = zip;
        }

        public long size() {
            return 0;
        }
    }

    private static final String[] RAW = {
            "8.5.0|2026-12-25|棋丸-v8.5.0-原生版.apk|棋丸-v8.5.0-源码.zip",
            "8.4.0|2026-12-25|棋弈-v8.4.0-原生版.apk|棋弈-v8.4.0-源码.zip",
            "8.3.0|2026-12-25|棋弈-v8.3.0-原生版.apk|棋弈-v8.3.0-源码.zip",
            "8.2.0|2026-12-08|棋弈-v8.2.0-原生版.apk|棋弈-v8.2.0-源码.zip",
            "8.1.0|2026-12-07|棋弈-v8.1.0-原生版.apk|棋弈-v8.1.0-源码.zip",
            "8.0.1|2026-12-06|棋弈-v8.0.1-原生版.apk|棋弈-v8.0.1-源码.zip",
            "8.0.0|2026-12-05|棋弈-v8.0.0-原生版.apk|棋弈-v8.0.0-源码.zip",
            "7.9.2|2026-12-04|棋弈-v7.9.2-原生版.apk|棋弈-v7.9.2-源码.zip",
            "7.5|2026-11-22|棋弈-v7.5-原生版.apk|棋弈-v7.5-源码.zip",
            "7.4|2026-11-22|棋弈-v7.4-原生版.apk|棋弈-v7.4-源码.zip",
            "7.3|2026-11-21|棋弈-v7.3-原生版.apk|棋弈-v7.3-源码.zip",
            "7.2|2026-11-21|棋弈-v7.2-原生版.apk|棋弈-v7.2-源码.zip",
            "7.1|2026-11-21|棋弈-v7.1-原生版.apk|棋弈-v7.1-源码.zip",
            "7.0|2026-11-21|棋弈-v7.0-原生版.apk|棋弈-v7.0-源码.zip",
            "6.9|2026-11-21|棋弈-v6.9-原生版.apk|棋弈-v6.9-源码.zip",
            "6.8|2026-11-21|棋弈-v6.8-原生版.apk|棋弈-v6.8-源码.zip",
            "6.7|2026-11-21|棋弈-v6.7-原生版.apk|棋弈-v6.7-源码.zip",
            "6.6|2026-11-21|棋弈-v6.6-原生版.apk|棋弈-v6.6-源码.zip",
            "6.5|2026-11-21|棋弈-v6.5-原生版.apk|棋弈-v6.5-源码.zip",
            "6.4|2026-11-07|棋弈-v6.4-原生版.apk|棋弈-v6.4-源码.zip",
            "6.3|2026-11-07|棋弈-v6.3-原生版.apk|棋弈-v6.3-源码.zip",
            "6.2|2026-11-07|棋弈-v6.2-原生版.apk|棋弈-v6.2-源码.zip",
            "6.1|2026-11-07|棋弈-v6.1-原生版.apk|棋弈-v6.1-源码.zip",
            "5.9.1|2026-11-07|棋弈-v5.9.1-原生版.apk|棋弈-v5.9.1-源码.zip",
            "5.9|2026-11-07|棋弈-v5.9-原生版.apk|棋弈-v5.9-源码.zip",
            "5.8|2026-11-07|棋弈-v5.8-原生版.apk|棋弈-v5.8-源码.zip",
            "5.7|2026-11-07|棋弈-v5.7-原生版.apk|棋弈-v5.7-源码.zip",
            "5.6|2026-11-07|棋弈-v5.6-原生版.apk|棋弈-v5.6-源码.zip",
            "5.5|2026-11-01|棋弈-v5.5-原生版.apk|棋弈-v5.5-源码.zip",
            "5.4|2026-11-01|棋弈-v5.4-原生版.apk|棋弈-v5.4-源码.zip",
            "5.3|2026-11-01|棋弈-v5.3-原生版.apk|棋弈-v5.3-源码.zip",
            "5.2|2026-10-31|棋弈-v5.2-原生版.apk|棋弈-v5.2-源码.zip",
            "5.1|2026-10-31|棋弈-v5.1-原生版.apk|棋弈-v5.1-源码.zip",
            "5.0|2026-10-31|棋弈-v5.0-原生版.apk|棋弈-v5.0-源码.zip",
            "3.1|2026-10-24|棋弈-v3.1.apk|",
            "3.0|2026-10-24|棋弈-v3.0.apk|",
            "2.1|2026-10-24|棋弈-v2.1.apk|",
            "2.0|2026-10-18|棋弈-v2.0.apk|",
            "1.8|2026-10-24|棋弈-v1.8.apk|",
            "1.7beta3|2026-10-24|棋弈-v1.7beta3.apk|",
    };

    private static ArrayList<V> cache;

    private Vers() {
    }

    public static synchronized ArrayList<V> all() {
        if (cache != null) return cache;
        ArrayList<V> list = new ArrayList<>();
        for (String row : RAW) {
            String[] p = row.split("\\|", -1);
            if (p.length < 3) continue;
            list.add(new V(p[0], p[1], p[2], p.length > 3 ? p[3] : ""));
        }
        cache = list;
        return list;
    }

    /** 某版本对应的安装包文件名：已知版本查表，未知的新版本按当前品牌名拼。 */
    public static String apkName(String ver) {
        for (V v : all()) {
            if (v.ver.equals(ver)) return v.file;
        }
        return "棋丸-v" + ver + "-原生版.apk";
    }

    public static String latest() {
        ArrayList<V> a = all();
        return a.isEmpty() ? "0.0.0" : a.get(0).ver;
    }
}
