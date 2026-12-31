package com.circle.gomoku;

import android.content.Context;

/**
 * 自动检测版本更新（非强制）。
 *
 * <p>只在应用启动时做一件事：开关开着、且距上次成功检查超过
 * {@link #INTERVAL_MS} 时，后台静默拉一次 latest release。发现新版本只提示一次，
 * 并在首页 / 检查更新页标出「有新版本」；不自动下载、不自动安装、不阻断使用，
 * 用户想装再自己去点。断网、限流、接口报错全部静默吞掉，不弹错误。</p>
 */
public final class AutoUpdate {

    /** 两次自动检查的最小间隔：12 小时。 */
    public static final long INTERVAL_MS = 12L * 3600L * 1000L;

    private static final String K_AT = "autoUpdateAt";         // 上次成功检查（秒）
    private static final String K_FOUND = "autoUpdateFound";   // 最近发现的新版本
    private static final String K_NOTIFIED = "autoUpdateNotified"; // 已经提示过的版本

    /** 结果分类。 */
    static final int IGNORED = 0, UP_TO_DATE = 1, FOUND_NEW = 2, FOUND_AGAIN = 3;

    private AutoUpdate() {
    }

    public interface Found {
        /**
         * 自动检测发现新版本。
         *
         * @param tag   远端版本号（不带 v）
         * @param fresh true 表示这个版本还没提示过，值得弹一条提示；
         *              false 表示之前已经提示过，这次只刷新界面标记
         */
        void onFound(String tag, boolean fresh);
    }

    /** 上次成功检查的时间（秒，0 表示从没查过）。 */
    public static long lastAt() {
        return Store.getInt(K_AT, 0);
    }

    /** 现在是否该自动查一次：开关开着，且距上次检查已经过了间隔。 */
    public static boolean due(long nowMs) {
        if (!Settings.autoUpdate) return false;
        long last = lastAt() * 1000L;
        return last <= 0 || nowMs - last >= INTERVAL_MS;
    }

    /** 自动检查发现、用户还没装上的新版本号；没有（或已经升上来）返回空串。 */
    public static String newer(Context c) {
        String tag = Store.getStr(K_FOUND, "");
        if (tag == null || tag.length() == 0) return "";
        if (Updater.cmp(tag, Ver.name(c)) <= 0) return "";
        return tag;
    }

    /**
     * 启动时调用：满足条件就后台查一次。
     *
     * <p>失败不记时间、不回调 —— 下次启动网络好了还能再试；发现新版本才回调，
     * 是否弹提示由调用方按 fresh 决定。</p>
     */
    public static void check(final Context c, final Found cb) {
        if (!due(System.currentTimeMillis())) return;
        final String cur = Ver.name(c);
        Updater.fetchLatest(new Updater.LatestCb() {
            @Override
            public void done(Updater.Latest l, String err) {
                int r = handle(cur, l, err, System.currentTimeMillis());
                if ((r == FOUND_NEW || r == FOUND_AGAIN) && cb != null) {
                    cb.onFound(l.tag, r == FOUND_NEW);
                }
            }
        });
    }

    /** 手动检查成功后也记一笔：刷新缓存结果，并推迟下一次自动检查。 */
    public static void noteManual(String cur, Updater.Latest l) {
        handle(cur, l, null, System.currentTimeMillis());
    }

    /**
     * 处理一次检查结果。抽成纯逻辑便于单元测试，不碰网络。
     *
     * @return {@link #IGNORED} / {@link #UP_TO_DATE} / {@link #FOUND_NEW} / {@link #FOUND_AGAIN}
     */
    static int handle(String cur, Updater.Latest l, String err, long nowMs) {
        if (err != null || l == null || l.tag == null || l.tag.length() == 0) return IGNORED;
        Store.setInt(K_AT, (int) (nowMs / 1000L));
        if (Updater.cmp(l.tag, cur) <= 0) {
            // 已经是最新（或用户自己装了更新的包）：清掉旧标记
            Store.setStr(K_FOUND, "");
            return UP_TO_DATE;
        }
        Store.setStr(K_FOUND, l.tag);
        boolean fresh = !l.tag.equals(Store.getStr(K_NOTIFIED, ""));
        if (fresh) Store.setStr(K_NOTIFIED, l.tag);
        return fresh ? FOUND_NEW : FOUND_AGAIN;
    }

    /** 仅测试用：清空自动检测留下的记录。 */
    static void reset() {
        Store.remove(K_AT);
        Store.remove(K_FOUND);
        Store.remove(K_NOTIFIED);
    }
}
