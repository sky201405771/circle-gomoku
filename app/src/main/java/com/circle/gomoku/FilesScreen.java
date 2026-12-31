package com.circle.gomoku;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.widget.EditText;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 文件管理器：浏览、排序、搜索、新建、重命名、复制、移动、删除、详情、打开。
 *
 * <p>手表屏幕小，工具栏只放四个常用动作（上级 / 新建 / 搜索 / 更多），
 * 排序和粘贴收在「更多」里；长按条目弹出操作单。</p>
 */
public class FilesScreen extends ListScreen {

    private File dir;
    private final ArrayList<File> files = new ArrayList<>();
    private List<File> roots = new ArrayList<>();
    private int rootIdx = 0;

    private int sort = 0;          // 0 名称 1 大小 2 时间
    private boolean asc = true;
    private boolean showHidden = false;

    private File clip;
    private boolean clipCut = false;

    private boolean searchMode = false;
    private String query = "";
    private boolean busy = false;
    private String busyText = "";

    private static boolean askedPerm = false;

    private final RectF[] tools = {new RectF(), new RectF(), new RectF(), new RectF()};
    private static final int T_UP = 0, T_NEW = 1, T_SEARCH = 2, T_MORE = 3;

    private final Sheet menu = new Sheet();
    private final Sheet more = new Sheet();

    private long pressAt = 0;
    private int pressIdx = -1;
    private boolean pressMoved = false;
    private final Runnable longPress = new Runnable() {
        @Override
        public void run() {
            if (pressMoved || pressIdx < 0 || pressIdx >= items.size()) return;
            Btn b = items.get(pressIdx);
            if (!(b.tag instanceof File)) return;
            showFileMenu((File) b.tag);
        }
    };

    public FilesScreen(RootView app) {
        super(app, "文件", "");
        roots = FileUtil.roots(app.getContext());
        dir = pickStart();
        refresh();
    }

    private File pickStart() {
        try {
            File em = Environment.getExternalStorageDirectory();
            if (em != null && em.canRead()) return em;
        } catch (Throwable ignored) {
        }
        return roots.isEmpty() ? new File("/") : roots.get(0);
    }

    private Activity act() {
        Context c = app.getContext();
        return c instanceof Activity ? (Activity) c : null;
    }

    @Override
    public void onExternal() {
        refresh();
    }

    @Override
    public void onShow() {
        if (!Perm.allFiles(app.getContext()) && !askedPerm) {
            askedPerm = true;
            final Activity a = act();
            if (a != null) {
                app.postDelayed(() -> Perm.askAllFiles(a), 350);
            }
        }
        refresh();
    }

    // ---------------- 内容 ----------------

    @Override
    protected void computeContent() {
        super.computeContent();
        if (Perm.allFiles(app.getContext())) listTop += toolH();
    }

    private float toolH() {
        return dp(52) * ui();
    }

    private void enter(File d) {
        if (d == null || !d.isDirectory() || !d.canRead()) {
            app.toast("打不开这个文件夹");
            return;
        }
        dir = d;
        searchMode = false;
        query = "";
        scrollY = 0;
        crownVel = 0;
        velocity = 0;
        refresh();
    }

    private void refresh() {
        items.clear();
        Context c = app.getContext();
        subtitle = dir == null ? "" : prettyPath(dir);

        if (!Perm.allFiles(c)) {
            title = "文件";
            subtitle = "需要「所有文件访问」权限";
            add("授予文件访问权限", AppIcons.GEAR, () -> {
                Activity a = act();
                if (a != null) Perm.askAllFiles(a);
            }).accent(true);
            note("Android 11 起，读取其他应用的文件需要单独打开「所有文件访问」开关。"
                    + "点上面的按钮会跳到系统设置页，找到「棋弈」并允许即可。"
                    + "权限只用于本机文件浏览和音乐扫描，不会上传任何内容。");
            note("授权后回到这里会自动刷新；如果列表还是空的，退出重进一次。");
            layoutItems();
            return;
        }

        List<File> src;
        if (searchMode) {
            src = new ArrayList<>(searchResults);
            title = "搜索";
            subtitle = "“" + query + "” · " + src.size() + " 个结果";
        } else {
            src = list(dir);
            title = dir == null ? "文件" : nameOf(dir);
            String free = "";
            try {
                if (dir != null) free = " · 可用 " + FileUtil.size(dir.getUsableSpace());
            } catch (Throwable ignored) {
            }
            subtitle = src.size() + " 项" + free;
        }

        if (src.isEmpty()) {
            note(searchMode ? "没有匹配的文件" : "这个文件夹是空的");
        }
        for (File f : src) {
            Btn b = add(nameOf(f), iconOf(f), () -> open(f));
            b.tag = f;
            if (f.isDirectory()) {
                File[] kids = f.listFiles();
                b.value = (kids == null ? 0 : kids.length) + " 项";
            } else {
                b.value = FileUtil.size(f.length());
            }
            b.sub = null;
        }
        if (src.size() >= 1000) note("只显示前 1000 项，用搜索找更具体的文件。");
        if (clip != null) note((clipCut ? "待移动：" : "待复制：") + clip.getName());
        layoutItems();
    }

    /** 结果列表单独存一份：refresh 会重建 items，不能直接拿它当数据源。 */
    private final ArrayList<File> searchResults = new ArrayList<>();

    private List<File> list(File d) {
        ArrayList<File> out = new ArrayList<>();
        if (d == null) {
            out.addAll(roots);
            return out;
        }
        File[] arr;
        try {
            arr = d.listFiles();
        } catch (Throwable t) {
            arr = null;
        }
        if (arr == null) return out;
        for (File f : arr) {
            if (!showHidden && f.getName().startsWith(".")) continue;
            out.add(f);
        }
        final int so = sort;
        final boolean up = asc;
        Collections.sort(out, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                boolean da = a.isDirectory(), db = b.isDirectory();
                if (da != db) return da ? -1 : 1;
                int r;
                if (so == 1) {
                    long la = da ? 0 : a.length(), lb = db ? 0 : b.length();
                    r = la < lb ? -1 : la > lb ? 1 : 0;
                } else if (so == 2) {
                    long ta = a.lastModified(), tb = b.lastModified();
                    r = ta < tb ? -1 : ta > tb ? 1 : 0;
                } else {
                    r = a.getName().compareToIgnoreCase(b.getName());
                }
                if (r == 0) r = a.getName().compareToIgnoreCase(b.getName());
                return up ? r : -r;
            }
        });
        if (out.size() > 1000) out = new ArrayList<>(out.subList(0, 1000));
        return out;
    }

    private String nameOf(File f) {
        try {
            if (f.equals(Environment.getExternalStorageDirectory())) return "内部存储";
        } catch (Throwable ignored) {
        }
        String n = f.getName();
        if (n.length() == 0) return f.getAbsolutePath();
        // 外置卡根一般是 4 位十六进制，前面补个「存储卡」
        if (isRoot(f) && f.getParentFile() != null
                && "/storage".equals(f.getParentFile().getAbsolutePath())) {
            return "存储卡 " + n;
        }
        return n;
    }

    private int iconOf(File f) {
        switch (FileUtil.kind(f)) {
            case FileUtil.DIR: return AppIcons.FOLDER;
            case FileUtil.AUDIO: return AppIcons.MUSIC;
            case FileUtil.IMAGE: return AppIcons.IMAGE;
            case FileUtil.APK: return AppIcons.APK;
            case FileUtil.VIDEO: return AppIcons.VIDEO;
            default: return AppIcons.FILE;
        }
    }

    private void open(File f) {
        if (f.isDirectory()) {
            if (dir == null) {
                rootIdx = Math.max(0, roots.indexOf(f));
                enter(f);
            } else enter(f);
            return;
        }
        switch (FileUtil.kind(f)) {
            case FileUtil.AUDIO: {
                int i = Music.adopt(f);
                if (i < 0) {
                    app.toast("这个音频打不开");
                    return;
                }
                Music.play(app.getContext(), i);
                app.push(new PlayerScreen(app));
                break;
            }
            case FileUtil.IMAGE:
                app.push(new ImageScreen(app, f));
                break;
            case FileUtil.TEXT: {
                String s = FileUtil.readText(f, 256 * 1024);
                if (s == null) {
                    app.toast("读不了这个文件");
                    return;
                }
                app.push(new TextScreen(app, f.getName(), s));
                break;
            }
            case FileUtil.APK:
                install(f);
                break;
            default:
                openExternal(f);
                break;
        }
    }

    private void openExternal(File f) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(FileProviderX.uriFor(f), mime(f));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            app.getContext().startActivity(i);
        } catch (Throwable t) {
            app.toast("没有能打开这种文件的应用");
        }
    }

    private String mime(File f) {
        String e = FileUtil.ext(f.getName());
        if ("apk".equals(e)) return "application/vnd.android.package-archive";
        String m = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(e);
        return m == null ? "application/octet-stream" : m;
    }

    private void install(final File apk) {
        final Context c = app.getContext();
        if (Build.VERSION.SDK_INT >= 26 && !Perm.install(c)) {
            app.toast("先允许「安装未知应用」");
            Activity a = act();
            if (a != null) Perm.askInstall(a);
            return;
        }
        busy = true;
        busyText = "正在准备安装…";
        invalidate();
        new Thread(() -> {
            String err = null;
            try {
                PackageInstaller pi = c.getPackageManager().getPackageInstaller();
                PackageInstaller.SessionParams sp =
                        new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                sp.setSize(apk.length());
                int id = pi.createSession(sp);
                PackageInstaller.Session s = pi.openSession(id);
                InputStream in = new FileInputStream(apk);
                OutputStream out = s.openWrite(apk.getName(), 0, apk.length());
                try {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    out.flush();
                } finally {
                    try {
                        in.close();
                    } catch (Throwable ignored) {
                    }
                    try {
                        out.close();
                    } catch (Throwable ignored) {
                    }
                }
                Intent done = new Intent("com.circle.gomoku.INSTALL_DONE").setPackage(c.getPackageName());
                int fl = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
                PendingIntent pend = PendingIntent.getBroadcast(c, id, done,
                        fl | PendingIntent.FLAG_UPDATE_CURRENT);
                s.commit(pend.getIntentSender());
                s.close();
            } catch (Throwable t) {
                err = t.getMessage() == null ? "安装失败" : t.getMessage();
            }
            final String e2 = err;
            app.post(() -> {
                busy = false;
                app.toast(e2 == null ? "已交给系统安装" : "安装失败：" + e2);
                invalidate();
            });
        }).start();
    }

    // ---------------- 操作 ----------------

    private void showFileMenu(final File f) {
        String openLabel = f.isDirectory() ? "打开文件夹" : "打开";
        menu.show(f.getName(), new String[]{openLabel, "重命名", "复制", "移动", "删除", "详情"},
                new Runnable[]{
                        () -> open(f),
                        () -> askRename(f),
                        () -> {
                            clip = f;
                            clipCut = false;
                            app.toast("已复制到剪贴板");
                            refresh();
                        },
                        () -> {
                            clip = f;
                            clipCut = true;
                            app.toast("已剪切，去目标文件夹粘贴");
                            refresh();
                        },
                        () -> askDelete(f),
                        () -> showDetail(f)
                });
        invalidate();
    }

    private void showMore() {
        final String sortName = new String[]{"名称", "大小", "时间"}[sort];
        more.show("更多", new String[]{
                        "排序：" + sortName + (asc ? " ↑" : " ↓"),
                        asc ? "改为降序" : "改为升序",
                        showHidden ? "隐藏 dot 文件" : "显示隐藏文件",
                        clip == null ? "粘贴（剪贴板为空）" : "粘贴 " + clip.getName(),
                        roots.size() > 1 ? "切换存储位置" : "回到根目录",
                        "刷新"
                },
                new Runnable[]{
                        () -> {
                            sort = (sort + 1) % 3;
                            refresh();
                        },
                        () -> {
                            asc = !asc;
                            refresh();
                        },
                        () -> {
                            showHidden = !showHidden;
                            refresh();
                        },
                        () -> paste(),
                        () -> {
                            if (roots.size() > 1) {
                                rootIdx = (rootIdx + 1) % roots.size();
                                enter(roots.get(rootIdx));
                            } else {
                                enter(pickStart());
                            }
                        },
                        () -> {
                            app.toast("已刷新");
                            refresh();
                        }
                });
        invalidate();
    }

    private void paste() {
        if (clip == null) {
            app.toast("剪贴板是空的");
            return;
        }
        if (dir == null) {
            app.toast("先进入一个文件夹");
            return;
        }
        if (clip.getParentFile() != null && clip.getParentFile().equals(dir) && !clipCut) {
            app.toast("已经在这个文件夹里了");
            return;
        }
        final File src = clip;
        final boolean cut = clipCut;
        final File target = FileUtil.unique(dir, src.getName());
        if (src.isDirectory() && dir.getAbsolutePath().startsWith(src.getAbsolutePath() + "/")) {
            app.toast("不能把文件夹粘到它自己里面");
            return;
        }
        busy = true;
        busyText = (cut ? "正在移动…" : "正在复制…");
        invalidate();
        new Thread(() -> {
            boolean ok = cut ? FileUtil.moveRec(src, target) : FileUtil.copyRec(src, target);
            final boolean ok2 = ok;
            app.post(() -> {
                busy = false;
                if (ok2) {
                    clip = null;
                    clipCut = false;
                    app.toast(cut ? "已移动" : "已复制");
                } else {
                    app.toast("操作失败，可能没有写入权限");
                }
                refresh();
            });
        }).start();
    }

    private void askDelete(final File f) {
        new AlertDialog.Builder(app.getContext(), android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("删除")
                .setMessage(f.getName() + (f.isDirectory() ? "\n文件夹里的内容会一起删除。" : "")
                        + "\n删除后无法恢复。")
                .setPositiveButton("删除", (d, w) -> {
                    busy = true;
                    busyText = "正在删除…";
                    invalidate();
                    new Thread(() -> {
                        final boolean ok = FileUtil.deleteRec(f);
                        app.post(() -> {
                            busy = false;
                            app.toast(ok ? "已删除" : "删除失败");
                            refresh();
                        });
                    }).start();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void askRename(final File f) {
        boolean dirF = f.isDirectory();
        String init = f.getName();
        askText("重命名", init, !dirF, name -> {
            if (name.trim().length() == 0 || name.equals(f.getName())) return;
            File r = FileUtil.rename(f, name);
            if (r == null) app.toast("改名失败：重名或名字非法");
            else app.toast("已重命名为 " + r.getName());
            refresh();
        });
    }

    private void askNewFolder() {
        if (dir == null) {
            app.toast("先进入一个文件夹");
            return;
        }
        askText("新建文件夹", "新建文件夹", true, name -> {
            File f = FileUtil.mkdir(dir, name);
            if (f == null) app.toast("创建失败：重名或名字非法");
            else {
                app.toast("已创建 " + f.getName());
                refresh();
            }
        });
    }

    private void askText(String title, String initial, boolean selectAll, final TextCb cb) {
        Context c = app.getContext();
        try {
            final EditText e = new EditText(c);
            e.setSingleLine(true);
            e.setText(initial);
            if (selectAll) e.setSelectAllOnFocus(true);
            e.setSelection(0, e.getText().length());
            new AlertDialog.Builder(c, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle(title)
                    .setView(e)
                    .setPositiveButton("确定", (d, w) -> cb.run(e.getText().toString()))
                    .setNegativeButton("取消", null)
                    .show();
        } catch (Throwable t) {
            app.toast("打不开输入框");
        }
    }

    private interface TextCb {
        void run(String s);
    }

    private void showDetail(final File f) {
        busy = true;
        busyText = "正在统计…";
        invalidate();
        new Thread(() -> {
            final long size = f.isDirectory() ? FileUtil.dirSize(f) : f.length();
            final int[] cnt = new int[1];
            final String path = f.getAbsolutePath();
            final String time = FileUtil.time(f.lastModified());
            final boolean rd = f.canRead(), wr = f.canWrite(), dirF = f.isDirectory();
            app.post(() -> {
                busy = false;
                invalidate();
                String msg = "路径\n" + path
                        + "\n\n类型\n" + (dirF ? "文件夹" : FileUtil.ext(f.getName()).toUpperCase(Locale.US) + " 文件")
                        + "\n\n大小\n" + FileUtil.size(size)
                        + "\n\n修改时间\n" + time
                        + "\n\n权限\n" + (rd ? "可读 " : "不可读 ") + (wr ? "可写" : "只读");
                try {
                    new AlertDialog.Builder(app.getContext(), android.R.style.Theme_Material_Dialog_Alert)
                            .setTitle(f.getName())
                            .setMessage(msg)
                            .setPositiveButton("知道了", null)
                            .show();
                } catch (Throwable ignored) {
                }
            });
        }).start();
    }

    private void doSearch(String q) {
        final String query2 = q == null ? "" : q.trim();
        if (query2.length() == 0) return;
        query = query2;
        searchMode = true;
        busy = true;
        busyText = "正在搜索…";
        invalidate();
        final File start = dir;
        new Thread(() -> {
            final ArrayList<File> res = FileUtil.search(start, query2, 300);
            app.post(() -> {
                busy = false;
                searchResults.clear();
                searchResults.addAll(res);
                scrollY = 0;
                refresh();
            });
        }).start();
    }

    // ---------------- 返回 ----------------

    @Override
    public boolean onBack() {
        if (menu.open || more.open) {
            menu.hide();
            more.hide();
            invalidate();
            return true;
        }
        if (searchMode) {
            searchMode = false;
            query = "";
            refresh();
            return true;
        }
        if (dir != null) {
            File p = dir.getParentFile();
            File em = null;
            try {
                em = Environment.getExternalStorageDirectory();
            } catch (Throwable ignored) {
            }
            if (p != null && p.canRead() && !isRoot(dir)) {
                enter(p);
                return true;
            }
            if (em != null && dir.equals(em)) {
                // 内部存储的上一级是 /storage，没意义，直接退栈
                app.pop();
                return true;
            }
        }
        app.pop();
        return true;
    }

    private String prettyPath(File d) {
        String p = d.getAbsolutePath();
        try {
            String em = Environment.getExternalStorageDirectory().getAbsolutePath();
            if (p.equals(em)) return "内部存储";
            if (p.startsWith(em + "/")) return "内部存储" + p.substring(em.length());
        } catch (Throwable ignored) {
        }
        return p;
    }

    private boolean isRoot(File f) {
        for (File r : roots) if (r.equals(f)) return true;
        try {
            if (f.equals(Environment.getExternalStorageDirectory())) return true;
        } catch (Throwable ignored) {
        }
        return false;
    }

    // ---------------- 绘制 ----------------

    @Override
    public void draw(Canvas c) {
        super.draw(c);
        drawTools(c);
        if (busy) drawBusy(c);
        more.draw(c);
        menu.draw(c);
    }

    private void drawTools(Canvas c) {
        if (!Perm.allFiles(app.getContext())) return;
        float top = headerH() + dp(2) * ui();
        float h = toolH();
        float gap = dp(6) * ui();
        float d = Math.min(dp(36) * ui(), (contentW - gap * 3) / 4f - dp(1));
        float step = contentW / 4f;
        int[] icons = {AppIcons.UP, AppIcons.PLUS, AppIcons.SEARCH, AppIcons.MORE};
        String[] names = {"上级", "新建", "搜索", "更多"};
        for (int i = 0; i < 4; i++) {
            float cx = contentX + step * (i + 0.5f);
            float cy = top + h * 0.5f;
            tools[i].set(cx - d / 2f, cy - d / 2f, cx + d / 2f, cy + d / 2f);
            boolean paste = (i == T_MORE && clip != null);
            T.circle(c, cx, cy, d / 2f, paste ? 0x33E3C08A : 0x1FFFFFFF);
            AppIcons.draw(c, icons[i], cx, cy, d * 0.50f, paste ? 0xFFE3C08A : 0xFFD8D8DC);
            float ts = Math.min(dp(9.5f) * ui(), d * 0.30f);
            T.text(c, names[i], cx, cy + d / 2f + ts * 1.5f, ts, T.DIM, false, Paint.Align.CENTER);
        }
    }

    private void drawBusy(Canvas c) {
        float ts = dp(13) * ui();
        float w = T.textWidth(busyText, ts, false) + ts * 2.6f;
        float h = ts * 2.4f;
        RectF r = new RectF(W() / 2f - w / 2f, H() - bottomInset() - h - dp(10),
                W() / 2f + w / 2f, H() - bottomInset() - dp(10));
        T.pill(c, r, 0xE62A2A30);
        T.text(c, busyText, r.centerX(), T.baseline(r, ts), ts, T.TEXT, false, Paint.Align.CENTER);
    }

    // ---------------- 触摸 ----------------

    @Override
    public boolean onTouch(int action, float x, float y) {
        if (menu.touch(action, x, y)) return true;
        if (more.touch(action, x, y)) return true;

        if (action == 0 && y >= headerH() && y <= headerH() + toolH()
                && Perm.allFiles(app.getContext())) {
            for (int i = 0; i < 4; i++) {
                if (tools[i].contains(x, y)) {
                    Sfx.tap();
                    switch (i) {
                        case T_UP:
                            onBack();
                            break;
                        case T_NEW:
                            askNewFolder();
                            break;
                        case T_SEARCH:
                            askText("搜索当前目录", "", false, this::doSearch);
                            break;
                        case T_MORE:
                            showMore();
                            break;
                        default:
                            break;
                    }
                    return true;
                }
            }
        }

        if (action == 0) {
            pressAt = System.currentTimeMillis();
            pressMoved = false;
            pressIdx = hitIndex(x, y);
            app.removeCallbacks(longPress);
            if (pressIdx >= 0) app.postDelayed(longPress, 540);
        } else if (action == 1) {
            if (Math.abs(x - downX) > dp(7) || Math.abs(y - downY) > dp(7)) {
                pressMoved = true;
                app.removeCallbacks(longPress);
            }
        } else {
            app.removeCallbacks(longPress);
            if (action == 2 && pressIdx >= 0 && !pressMoved
                    && System.currentTimeMillis() - pressAt > 520) {
                // 长按已经触发，这一下抬手不再当作点击
                pressIdx = -1;
                return true;
            }
            pressIdx = -1;
        }
        return super.onTouch(action, x, y);
    }

    private int hitIndex(float x, float y) {
        if (y < listTop || y > H() - bottomInset()) return -1;
        for (int i = 0; i < items.size(); i++) {
            Btn b = items.get(i);
            if (b.tag instanceof File && b.rect.contains(x, y)) return i;
        }
        return -1;
    }

    // ---------------- 底部操作单 ----------------

    private class Sheet {
        boolean open;
        String title = "";
        final ArrayList<String> labels = new ArrayList<>();
        final ArrayList<Runnable> acts = new ArrayList<>();
        final RectF card = new RectF();
        final ArrayList<RectF> rows = new ArrayList<>();
        int pressed = -1;

        void show(String t, String[] ls, Runnable[] as) {
            title = t == null ? "" : t;
            labels.clear();
            acts.clear();
            rows.clear();
            for (int i = 0; i < ls.length; i++) {
                labels.add(ls[i]);
                acts.add(as == null || i >= as.length ? null : as[i]);
            }
            open = true;
            pressed = -1;
        }

        void hide() {
            open = false;
            pressed = -1;
            rows.clear();
        }

        void draw(Canvas c) {
            if (!open) return;
            c.drawColor(0xB8000000);
            float pad = dp(10) * ui();
            float w = Math.min(contentW, W() * 0.90f);
            float titleH = dp(34) * ui();
            int n = labels.size() + 1;
            float rowH = Math.min(dp(44) * ui(),
                    (H() * 0.70f - titleH - pad * 2) / Math.max(1, n));
            float h = titleH + n * rowH + pad * 2;
            card.set(W() / 2f - w / 2f, H() / 2f - h / 2f,
                    W() / 2f + w / 2f, H() / 2f + h / 2f);
            T.roundRect(c, card, dp(20) * ui(), 0xFF232328);

            float ts = dp(13.5f) * ui();
            T.text(c, T.ellipsize(title, ts, true, w - pad * 2), card.centerX(),
                    card.top + pad + ts * 1.15f, ts, T.SUB, true, Paint.Align.CENTER);

            rows.clear();
            float y = card.top + pad + titleH;
            for (int i = 0; i < n; i++) {
                RectF r = new RectF(card.left + pad, y, card.right - pad, y + rowH);
                rows.add(r);
                boolean cancel = i == labels.size();
                String label = cancel ? "取消" : labels.get(i);
                if (i == pressed) T.roundRect(c, r, rowH * 0.32f, 0x33FFFFFF);
                float fs = Math.min(dp(14.5f) * ui(), rowH * 0.40f);
                int col = cancel ? T.DIM : (i == 0 ? T.ACCENT : T.TEXT);
                boolean bold = i == 0 && !cancel;
                T.text(c, T.ellipsize(label, fs, bold, r.width() - dp(14) * ui()),
                        r.left + dp(14) * ui(), T.baseline(r, fs), fs, col, bold, Paint.Align.LEFT);
                if (cancel) {
                    T.hairline(c, card.left + pad, r.top, card.right - pad, r.top, 0xFF323238);
                }
                y += rowH;
            }
        }

        boolean touch(int action, float x, float y) {
            if (!open) return false;
            if (action == 0) {
                pressed = -1;
                for (int i = 0; i < rows.size(); i++) {
                    if (rows.get(i).contains(x, y)) {
                        pressed = i;
                        break;
                    }
                }
                return true;
            }
            if (action == 1) return true;
            if (action == 2) {
                int hit = pressed;
                pressed = -1;
                if (hit >= 0 && hit < rows.size() && rows.get(hit).contains(x, y)) {
                    Sfx.tap();
                    boolean cancel = hit == labels.size();
                    hide();
                    if (!cancel && hit < acts.size() && acts.get(hit) != null) {
                        acts.get(hit).run();
                    }
                    invalidate();
                } else if (!card.contains(x, y)) {
                    hide();
                    invalidate();
                }
                return true;
            }
            // cancel
            pressed = -1;
            return true;
        }
    }
}
