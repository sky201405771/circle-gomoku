package com.circle.gomoku;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;

/**
 * 更新页：检查最新版、按版本下载、装新包、导出安装包。
 *
 * <p>版本表来自内置的 {@link Vers}，所以断网也能看到全部历史版本；
 * 只有「检查更新」这一步真的走 GitHub API。下载走 raw，不消耗 API 配额。</p>
 */
public class UpdateScreen extends ListScreen {

    private final HashMap<String, Btn> rows = new HashMap<>();

    private String latestTag = "";
    private String latestUrl = "";
    private String checkMsg = "还没检查";
    private boolean checking = false;

    /** 正在下载的版本号；null 表示空闲。 */
    private String dlVer = null;
    private int dlPct = 0;

    public UpdateScreen(RootView app) {
        super(app, "检查更新", "直连 GitHub · 可下载任意历史版本");
    }

    private String curName() {
        return Ver.name(app.getContext());
    }

    @Override
    protected void build() {
        rows.clear();

        // 自动检测发现过新版本（还没装）就先把结论带进来，省得页面显示"还没检查"
        if (latestTag.length() == 0) {
            String auto = AutoUpdate.newer(app.getContext());
            if (auto.length() > 0) {
                latestTag = auto;
                checkMsg = "自动检测发现新版本";
            }
        }

        String cur = curName();
        boolean newer = latestTag.length() > 0 && Updater.cmp(latestTag, cur) > 0;

        if (newer) {
            add("发现新版本 v" + latestTag, AppIcons.CLOUD, () -> startDownload(latestTag, "棋弈-v" + latestTag + "-原生版.apk"))
                    .value("立即更新").accent(true);
        }

        Btn c = add(checking ? "正在检查…" : "检查 GitHub 更新", AppIcons.REFRESH, this::check);
        c.value = newestLabel();
        if (checking) c.enabled = false;

        // 自动检测：只管"发现"，下载/安装永远由用户自己点
        add("自动检测更新", AppIcons.CLOUD, this::toggleAuto)
                .value(Settings.autoUpdate ? "开" : "关");

        // 仓库入口：点按跳浏览器，长按复制链接（手表上常常没有浏览器）
        add("跳转至 GitHub", AppIcons.GITHUB, this::openRepo)
                .value("复制链接")
                .hold(this::copyRepo);

        note("当前 " + Ver.label(app.getContext())
                + (checking ? " · 正在连接 GitHub" : " · " + checkMsg));
        note("自动检测开启后，每次启动静默查一次（最短间隔 12 小时）。"
                + "发现新版本只提示，不会自动下载、安装，也不影响继续用当前版本。");
        note("仓库：" + Updater.WEB);

        ArrayList<Vers.V> all = Vers.all();
        for (int i = 0; i < all.size(); i++) {
            final Vers.V v = all.get(i);
            final boolean isLatest = i == 0;
            Btn b = add("v" + v.ver, isLatest ? AppIcons.STAR : AppIcons.FILE, () -> onRow(v));
            b.value = rowValue(v);
            if (isLatest) b.sub = "最新";
            rows.put(v.ver, b);
        }

        addSmall("导出已下载的安装包", AppIcons.EXPORT, this::exportCached);
        addSmall("清空下载缓存", AppIcons.TRASH, this::clearCache);
    }

    private String newestLabel() {
        if (checking) return "连接中";
        return latestTag.length() > 0 ? "v" + latestTag : "未检查";
    }

    @Override
    public void onExternal() {
        // 自动检测完成或从别处回来时刷新本页
        if (app.current == this && !checking) rebuild();
    }

    private void toggleAuto() {
        Settings.autoUpdate = !Settings.autoUpdate;
        Settings.save();
        Sfx.tap();
        rebuild();
        app.toast(Settings.autoUpdate
                ? "已开启 · 启动时静默检测，只提示不强制更新"
                : "已关闭自动检测 · 仍可手动检查");
    }

    private void openRepo() {
        String err = Updater.openWeb(app.getContext());
        if (err != null) {
            copyRepo();
        }
    }

    private void copyRepo() {
        if (Updater.copy(app.getContext(), "GitHub", Updater.WEB)) {
            app.toast("已复制 " + Updater.WEB);
        } else {
            app.toast("复制失败：" + Updater.WEB);
        }
    }

    private String rowValue(Vers.V v) {
        if (v.ver.equals(dlVer)) return dlPct + "%";
        if (Updater.cached(app.getContext(), v.file) != null) return "安装";
        return "下载";
    }

    private void onRow(Vers.V v) {
        if (v.ver.equals(dlVer)) {
            app.toast("正在下载 " + v.ver + "，" + dlPct + "%");
            return;
        }
        File f = Updater.cached(app.getContext(), v.file);
        if (f != null) {
            String err = Updater.install(app.getContext(), f);
            if (err != null) app.toast(err);
            return;
        }
        startDownload(v.ver, v.file);
    }

    private void startDownload(final String ver, final String file) {
        if (dlVer != null) {
            app.toast("还在下载 v" + dlVer);
            return;
        }
        if (file == null || file.length() == 0) {
            app.toast("这个版本没有 APK");
            return;
        }
        dlVer = ver;
        dlPct = 0;
        if (rows.containsKey(ver)) {
            Btn b = rows.get(ver);
            b.value = "0%";
        }
        invalidate();

        String url = ver.equals(latestTag) && latestUrl.length() > 0
                ? latestUrl : Updater.apkUrl(file);

        Updater.download(app.getContext(), url, file, new Updater.Prog() {
            @Override
            public void progress(int pct, long got, long total) {
                dlPct = Math.max(0, Math.min(100, pct));
                Btn b = rows.get(ver);
                if (b != null) b.value = dlPct + "%";
            }

            @Override
            public void done(File f, String err) {
                dlVer = null;
                Btn b = rows.get(ver);
                if (err != null) {
                    if (b != null) b.value = "重试";
                    app.toast("下载失败：" + err);
                } else {
                    if (b != null) b.value = "安装";
                    app.toast("v" + ver + " 下载完成，点一下安装");
                }
                invalidate();
            }
        });
    }

    private void check() {
        if (checking) return;
        checking = true;
        rebuild();
        Updater.fetchLatest(new Updater.LatestCb() {
            @Override
            public void done(Updater.Latest l, String err) {
                checking = false;
                if (err != null) {
                    checkMsg = err;
                    app.toast(err);
                } else {
                    latestTag = l.tag;
                    latestUrl = l.url;
                    AutoUpdate.noteManual(curName(), l);
                    int c = Updater.cmp(l.tag, curName());
                    if (c > 0) {
                        checkMsg = "发现新版本 " + l.tag;
                        app.toast("发现新版本 v" + l.tag);
                    } else {
                        checkMsg = "已是最新";
                        app.toast("已是最新版本");
                    }
                }
                rebuild();
            }
        });
    }

    private File cachedAny() {
        ArrayList<Vers.V> all = Vers.all();
        for (Vers.V v : all) {
            File f = Updater.cached(app.getContext(), v.file);
            if (f != null) return f;
        }
        return null;
    }

    private void exportCached() {
        File f = cachedAny();
        if (f == null) {
            app.toast("还没有下载过安装包，先点一个版本下载");
            return;
        }
        File dst = Updater.exportToDownloads(app.getContext(), f);
        if (dst == null) {
            app.toast("导出失败，检查「所有文件访问」权限");
        } else {
            app.toast("已导出到 Download/" + dst.getName());
        }
    }

    private void clearCache() {
        if (!confirmTwice("clearApk")) {
            app.toast("再点一次清空下载缓存");
            return;
        }
        Updater.clearCache(app.getContext());
        app.toast("已清空下载缓存");
        rebuild();
    }
}
