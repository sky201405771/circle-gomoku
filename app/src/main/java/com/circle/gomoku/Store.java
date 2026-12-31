package com.circle.gomoku;

import android.content.Context;
import android.content.SharedPreferences;

/** 轻量持久化：设置、战绩、残局。 */
public class Store {

    private static SharedPreferences sp;

    public static void init(Context c) {
        sp = c.getSharedPreferences("qi", Context.MODE_PRIVATE);
    }

    /** 兜底初始化：入口没调 init 时也不会把设置写丢。 */
    public static void initIfNeeded(Context c) {
        if (sp == null) init(c);
    }

    public static boolean ready() {
        return sp != null;
    }

    public static int getInt(String k, int d) {
        return sp == null ? d : sp.getInt(k, d);
    }

    public static void setInt(String k, int v) {
        if (sp != null) sp.edit().putInt(k, v).apply();
    }

    public static boolean getBool(String k, boolean d) {
        return sp == null ? d : sp.getBoolean(k, d);
    }

    public static void setBool(String k, boolean v) {
        if (sp != null) sp.edit().putBoolean(k, v).apply();
    }

    public static String getStr(String k, String d) {
        return sp == null ? d : sp.getString(k, d);
    }

    public static void setStr(String k, String v) {
        if (sp != null) sp.edit().putString(k, v).apply();
    }

    public static void remove(String k) {
        if (sp != null) sp.edit().remove(k).apply();
    }
}
