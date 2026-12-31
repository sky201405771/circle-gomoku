package com.circle.gomoku;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.Locale;

/**
 * 直连 GitHub 的更新器：查最新版、下载 APK、调用系统安装器、导出到 Download。
 *
 * <p>不引第三方库，HttpURLConnection + org.json 就够。所有网络与磁盘动作都在
 * 后台线程，回调统一 post 回主线程——画布那边不用自己同步。</p>
 */
public final class Updater {

    public static final String OWNER = "sky201405771";
    public static final String REPO = "circle-gomoku";
    private static final String API = "https://api.github.com/repos/" + OWNER + "/" + REPO;
    private static final String UA = "circle-gomoku-updater";

    /** 仓库网页地址：检查更新页里"跳转至 GitHub"用。 */
    public static final String WEB = "https://github.com/" + OWNER + "/" + REPO;

    private Updater() {
    }

    // ---------------- 数据结构 ----------------

    public static class Latest {
        public String tag = "";
        public String notes = "";
        public String url = "";
        public String file = "";
        public long size = 0;
    }

    public interface LatestCb {
        void done(Latest l, String err);
    }

    public interface Prog {
        /** pct 0..100；total 未知时为 -1。 */
        void progress(int pct, long got, long total);

        void done(File f, String err);
    }

    // ---------------- 版本比较 ----------------

    /**
     * 比较两个版本号，a 比 b 新返回正数。
     * 支持 "8.0.0" / "7.9.2" / "1.7beta3" 这几种写法：逐段取前导数字。
     */
    public static int cmp(String a, String b) {
        if (a == null) a = "";
        if (b == null) b = "";
        a = strip(a);
        b = strip(b);
        String[] x = a.trim().split("[.\\-_ ]+");
        String[] y = b.trim().split("[.\\-_ ]+");
        int n = Math.max(x.length, y.length);
        for (int i = 0; i < n; i++) {
            int xi = lead(x, i), yi = lead(y, i);
            if (xi != yi) return xi > yi ? 1 : -1;
        }
        return 0;
    }

    private static String strip(String v) {
        String s = v.trim();
        if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
        return s;
    }

    private static int lead(String[] arr, int i) {
        if (i >= arr.length) return 0;
        String s = arr[i];
        int v = 0, k = 0;
        while (k < s.length() && Character.isDigit(s.charAt(k))) {
            v = v * 10 + (s.charAt(k) - '0');
            k++;
            if (v > 10000000) break;
        }
        return v;
    }

    // ---------------- 网络 ----------------

    /** 拉取 latest release。没有 release 时返回 404 文案，不当成崩溃。 */
    public static void fetchLatest(final LatestCb cb) {
        final Handler h = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                Latest l = null;
                String err = null;
                try {
                    JSONObject o = getJson(API + "/releases/latest");
                    l = new Latest();
                    l.tag = o.optString("tag_name", "").replaceFirst("^v", "");
                    l.notes = o.optString("body", "");
                    JSONArray assets = o.optJSONArray("assets");
                    if (assets != null) {
                        for (int i = 0; i < assets.length(); i++) {
                            JSONObject a = assets.getJSONObject(i);
                            String n = a.optString("name", "");
                            if (n.toLowerCase(Locale.US).endsWith(".apk")) {
                                l.url = a.optString("browser_download_url", "");
                                l.size = a.optLong("size", 0);
                                l.file = n;
                                break;
                            }
                        }
                    }
                    if (l.tag.length() == 0) err = "返回里没有版本号";
                } catch (Throwable t) {
                    err = describe(t);
                }
                final Latest fl = l;
                final String fe = err;
                h.post(new Runnable() {
                    @Override
                    public void run() {
                        cb.done(fl, fe);
                    }
                });
            }
        }, "updater-check").start();
    }

    private static JSONObject getJson(String url) throws Exception {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(12000);
            c.setReadTimeout(15000);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept", "application/vnd.github+json");
            int code = c.getResponseCode();
            if (code == 404) throw new IllegalStateException("仓库还没有发布版本");
            if (code == 403) throw new IllegalStateException("GitHub 限流了，过一会儿再试");
            if (code < 200 || code >= 300) throw new IllegalStateException("HTTP " + code);
            String body = readAll(c.getInputStream());
            return new JSONObject(body);
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static String readAll(InputStream in) throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[4096];
        int n;
        while ((n = r.read(buf)) > 0) sb.append(buf, 0, n);
        r.close();
        return sb.toString();
    }

    /** 任意版本 APK 的下载地址（走 raw，不用 API，省配额）。 */
    public static String apkUrl(String file) {
        try {
            String enc = URLEncoder.encode(file, "UTF-8").replace("+", "%20");
            return "https://github.com/" + OWNER + "/" + REPO + "/raw/main/apk/" + enc;
        } catch (Throwable t) {
            return "";
        }
    }

    // ---------------- 下载 ----------------

    /** 下载目录：优先外部私有目录，没有就退到内部。 */
    public static File dir(Context c) {
        File d = null;
        try {
            d = c.getExternalFilesDir("apk");
        } catch (Throwable ignored) {
        }
        if (d == null) d = new File(c.getFilesDir(), "apk");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    /** 已下载的安装包（不存在返回 null）。 */
    public static File cached(Context c, String apkName) {
        File f = new File(dir(c), apkName);
        return f.isFile() && f.length() > 20000 ? f : null;
    }

    public static void download(final Context c, final String url, final String apkName,
                                final Prog cb) {
        final Handler h = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                File part = new File(dir(c), apkName + ".part");
                File out = new File(dir(c), apkName);
                String err = null;
                HttpURLConnection conn = null;
                try {
                    conn = (HttpURLConnection) new URL(url).openConnection();
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(30000);
                    conn.setInstanceFollowRedirects(true);
                    conn.setRequestProperty("User-Agent", UA);
                    int code = conn.getResponseCode();
                    if (code < 200 || code >= 300) throw new IllegalStateException("HTTP " + code);
                    final long total = conn.getContentLength();
                    InputStream in = conn.getInputStream();
                    FileOutputStream fo = new FileOutputStream(part);
                    byte[] buf = new byte[16384];
                    long got = 0;
                    int lastPct = -1;
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        fo.write(buf, 0, n);
                        got += n;
                        final int pct = total > 0 ? (int) (got * 100 / total) : -1;
                        if (pct != lastPct) {
                            lastPct = pct;
                            final long fg = got;
                            final long ft = total;
                            h.post(new Runnable() {
                                @Override
                                public void run() {
                                    cb.progress(pct, fg, ft);
                                }
                            });
                        }
                    }
                    fo.close();
                    in.close();
                    if (part.length() < 20000) throw new IllegalStateException("文件不完整");
                    if (out.exists()) out.delete();
                    if (!part.renameTo(out)) throw new IllegalStateException("无法写入安装包");
                } catch (Throwable t) {
                    err = describe(t);
                    try {
                        part.delete();
                    } catch (Throwable ignored) {
                    }
                } finally {
                    if (conn != null) conn.disconnect();
                }
                final String fe = err;
                h.post(new Runnable() {
                    @Override
                    public void run() {
                        cb.done(fe == null ? out : null, fe);
                    }
                });
            }
        }, "updater-download").start();
    }

    // ---------------- 安装与导出 ----------------

    /** 调系统安装器。返回 null 表示已拉起，否则是给用户看的原因。 */
    public static String install(Context c, File f) {
        if (f == null || !f.isFile()) return "安装包不存在";
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                if (!c.getPackageManager().canRequestPackageInstalls()) {
                    try {
                        Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + c.getPackageName()));
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        c.startActivity(i);
                        return "请先允许「安装未知应用」，回来再点一次";
                    } catch (Throwable t) {
                        return "请在系统设置里允许安装未知应用";
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(FileProviderX.uriFor(f), "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            return null;
        } catch (Throwable t) {
            return "没有可用的安装器：" + describe(t);
        }
    }

    /**
     * 把安装包复制到公共 Download 目录，方便用数据线拷出来。
     * 返回目标文件；失败返回 null。
     */
    public static File exportToDownloads(Context c, File src) {
        if (src == null || !src.isFile()) return null;
        File dir = null;
        try {
            dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        } catch (Throwable ignored) {
        }
        if (dir == null) {
            try {
                dir = new File(Environment.getExternalStorageDirectory(), "Download");
            } catch (Throwable ignored) {
            }
        }
        if (dir == null) return null;
        try {
            if (!dir.exists() && !dir.mkdirs()) return null;
            File dst = new File(dir, src.getName());
            int k = 1;
            while (dst.exists() && dst.length() != src.length()) {
                dst = new File(dir, FileUtil.baseName(src.getName()) + "(" + k++ + ").apk");
                if (k > 50) break;
            }
            if (dst.exists() && dst.length() == src.length()) return dst;
            InputStream in = new java.io.FileInputStream(src);
            OutputStream out = new FileOutputStream(dst);
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.close();
            in.close();
            return dst.length() > 20000 ? dst : null;
        } catch (Throwable t) {
            return null;
        }
    }

    public static void clearCache(Context c) {
        File d = dir(c);
        File[] kids = d.listFiles();
        if (kids == null) return;
        for (File k : kids) {
            try {
                k.delete();
            } catch (Throwable ignored) {
            }
        }
    }

    /** 用系统浏览器打开仓库；返回 null 表示成功，否则返回提示语。 */
    public static String openWeb(Context c) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(WEB));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            return null;
        } catch (Throwable t) {
            return "没有可用的浏览器";
        }
    }

    /** 复制文本到剪贴板。 */
    public static boolean copy(Context c, String label, String text) {
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager)
                    c.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null) return false;
            cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text));
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static String describe(Throwable t) {
        if (t == null) return "未知错误";
        String m = t.getMessage();
        if (m == null || m.trim().length() == 0) m = t.getClass().getSimpleName();
        if (m.contains("Unable to resolve host") || m.contains("Failed to connect")
                || m.contains("timeout") || m.contains("timed out")) {
            return "连不上 GitHub，检查网络后重试";
        }
        return m;
    }
}
