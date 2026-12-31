package com.circle.gomoku;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.text.InputType;
import android.widget.EditText;

/** 音乐库：正在播放 + 全部曲目 / 收藏 / 最近播放 / 搜索。 */
public class MusicScreen extends ListScreen {

    public static final int ALL = 0;
    public static final int FAV = 1;
    public static final int RECENT = 2;
    public static final int SEARCH = 3;

    private final int kind;
    private String query = "";
    private boolean scanning = false;
    private static boolean autoTried = false;

    private int lastSig = Integer.MIN_VALUE;

    private final Music.Listener listener = new Music.Listener() {
        @Override
        public void onMusicChanged() {
            if (Music.takeSleepNotice()) app.toast("定时结束，已暂停");
            if (app.current != MusicScreen.this) return;
            int sig = signature();
            if (sig != lastSig) rebuild();
            else app.invalidate();
        }
    };

    public MusicScreen(RootView app) {
        this(app, ALL, "");
    }

    public MusicScreen(RootView app, int kind, String query) {
        super(app, kind == FAV ? "我的收藏" : kind == RECENT ? "最近播放"
                : kind == SEARCH ? "搜索" : "音乐", "");
        this.kind = kind;
        this.query = query == null ? "" : query;
    }

    @Override
    public void onShow() {
        Music.init(app.getContext());
        Music.addListener(listener);
        if (Music.size() == 0 && Perm.mediaAudio(app.getContext()) && !autoTried) {
            autoTried = true;
            scan();
        }
        rebuild();
    }

    @Override
    public void onHide() {
        Music.removeListener(listener);
        super.onHide();
    }

    @Override
    public void onExternal() {
        if (app.current == this) rebuild();
    }

    @Override
    protected boolean useBg() {
        return true;
    }

    private int signature() {
        return Music.size() * 1000003 + (Music.index() + 1) * 7919
                + (Music.playing() ? 13 : 0) + Music.mode() * 17
                + Music.favCount() * 31 + Music.recentCount() * 37
                + Music.sortMode() * 41 + (scanning ? 1 : 0) * 43
                + kind * 47 + query.hashCode() * 53
                + (Music.hasSession() ? 59 : 0);
    }

    @Override
    protected void build() {
        lastSig = signature();
        if (!Perm.mediaAudio(app.getContext())) {
            subtitle = "需要读取音频的权限";
            add("授予音频权限", AppIcons.MUSIC, () -> {
                android.app.Activity a = app.getContext() instanceof android.app.Activity
                        ? (android.app.Activity) app.getContext() : null;
                if (a != null) Perm.askAudio(a);
            }).accent(true);
            note("允许后会自动扫描本机的音乐文件。也可以直接用「文件」页打开任意音频，"
                    + "不需要曲库。");
            return;
        }

        Music.Track cur = Music.current();
        if (cur != null) {
            Btn now = add("正在播放 · " + cur.title,
                    Music.playing() ? AppIcons.PLAY : AppIcons.PAUSE,
                    () -> app.push(new PlayerScreen(app)));
            now.accent = true;
            now.value = Music.playing() ? "播放中" : "已暂停";
            now.iconColor = T.ACCENT;
        } else if (Music.hasSession()) {
            add("继续上次 · " + Music.sessionTitle(), AppIcons.PLAY, () -> {
                Music.resumeSession(app.getContext());
                app.push(new PlayerScreen(app));
            }).value(Music.posText(Music.sessionPos())).accent(true);
        } else {
            add("还没有播放", AppIcons.MUSIC, () -> app.toast("在下面选一首试试"))
                    .value(Music.size() + " 首");
        }

        // 入口：搜索永远可用；其余只在"全部曲库"里出现，避免层层叠加
        add("搜索", AppIcons.SEARCH, this::askSearch)
                .value(kind == SEARCH && query.length() > 0 ? query : "标题 / 歌手");

        if (kind != ALL) {
            add("返回全部曲库", AppIcons.LIST,
                    () -> app.replace(new MusicScreen(app)));
        } else {
            add("我的收藏", AppIcons.HEART, () -> app.push(new MusicScreen(app, FAV, "")))
                    .value(Music.favCount() + " 首");
            add("最近播放", AppIcons.CLOCK, () -> app.push(new MusicScreen(app, RECENT, "")))
                    .value(Music.recentCount() + " 首");
            add("更多设置", AppIcons.MORE, () -> app.push(new MusicMoreScreen(app)))
                    .value(Music.speedName());
            add("排序", AppIcons.SORT, () -> {
                Music.cycleSort();
                app.toast("按" + Music.sortName() + "排序");
                rebuild();
            }).value(Music.sortName());
            add("播放模式", AppIcons.REPEAT, () -> {
                Music.cycleMode();
                rebuild();
            }).value(Music.MODE_T[Music.mode()]);
            add(scanning ? "正在扫描…" : "扫描本机音乐", AppIcons.REFRESH, () -> {
                if (!scanning) scan();
            }).value(Music.size() + " 首");
        }

        int[] idx = indices();
        if (idx.length == 0) {
            emptyNote();
            return;
        }

        String label = kind == FAV ? "收藏的曲目" : kind == RECENT ? "最近播放"
                : kind == SEARCH ? "搜索结果" : "全部曲目";
        subtitle = idx.length + " 首 · " + label + " · 长按收藏";
        for (int k = 0; k < idx.length; k++) {
            final int i = idx[k];
            final Music.Track t = Music.tracks().get(i);
            boolean on = i == Music.index();
            boolean fav = Music.isFav(t.path);
            int icon = on ? (Music.playing() ? AppIcons.PLAY : AppIcons.PAUSE)
                    : (fav ? AppIcons.HEART : AppIcons.MUSIC);
            Btn b = add(t.title, icon, () -> {
                Music.play(app.getContext(), i);
                app.push(new PlayerScreen(app));
            });
            b.tag = i;
            b.value = Music.durText(t.duration);
            b.iconColor = on ? T.ACCENT : (fav ? 0xFFF08A8A : 0);
            if (on) b.accent = true;
            b.hold(() -> {
                boolean now = Music.toggleFav(t.path);
                app.toast(now ? "已收藏「" + t.title + "」" : "已取消收藏");
                rebuild();
            });
        }
    }

    private void emptyNote() {
        if (kind == FAV) {
            note("还没有收藏。在曲目上长按一下就能收藏，收藏会跟着曲目保存，重新扫描也不会丢。");
        } else if (kind == RECENT) {
            note("最近播放是空的。随便点一首，这里就会记下来。");
        } else if (kind == SEARCH) {
            note("没有找到「" + query + "」。换个关键词，或者清空搜索看全部曲目。");
        } else if (Music.size() == 0) {
            note("曲库是空的。点上面的「扫描本机音乐」，或者去「文件」页找一个音频文件直接播放。"
                    + "扫描会读取系统媒体库，只认时长超过 20 秒的音频，铃声和提示音不会混进来。");
            if (Music.scannedAt() != null) note("上次扫描：" + Music.scannedAt());
        }
    }

    /** 当前视图要显示的曲目下标。 */
    private int[] indices() {
        if (kind == FAV) return Music.favIdx();
        if (kind == RECENT) return Music.recentIdx();
        if (kind == SEARCH) return search(query);
        int[] all = new int[Music.size()];
        for (int i = 0; i < all.length; i++) all[i] = i;
        return all;
    }

    private int[] search(String q) {
        String k = q == null ? "" : q.trim().toLowerCase(java.util.Locale.US);
        if (k.length() == 0) {
            int[] all = new int[Music.size()];
            for (int i = 0; i < all.length; i++) all[i] = i;
            return all;
        }
        java.util.ArrayList<Integer> out = new java.util.ArrayList<>();
        for (int i = 0; i < Music.size(); i++) {
            Music.Track t = Music.tracks().get(i);
            String hay = (t.title + " " + t.artist + " " + t.album).toLowerCase(java.util.Locale.US);
            if (hay.contains(k)) out.add(i);
        }
        int[] r = new int[out.size()];
        for (int i = 0; i < r.length; i++) r[i] = out.get(i);
        return r;
    }

    private void askSearch() {
        Context c = app.getContext();
        try {
            final EditText e = new EditText(c);
            e.setSingleLine(true);
            e.setInputType(InputType.TYPE_CLASS_TEXT);
            e.setHint("歌名 / 歌手 / 专辑");
            e.setText(query);
            e.setSelection(e.getText().length());
            new AlertDialog.Builder(c, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("搜索曲目")
                    .setView(e)
                    .setPositiveButton("搜索", (d, w) -> {
                        String q = e.getText().toString().trim();
                        app.replace(new MusicScreen(app, q.length() == 0 ? ALL : SEARCH, q));
                    })
                    .setNegativeButton("取消", null)
                    .show();
        } catch (Throwable t) {
            app.toast("打不开输入框");
        }
    }

    private void scan() {
        if (scanning) return;
        scanning = true;
        rebuild();
        app.toast("正在扫描…");
        new Thread(() -> {
            final int n = Music.scan(app.getContext());
            app.post(() -> {
                scanning = false;
                if (app.current == this) rebuild();
                if (n < 0) app.toast("扫描失败，检查一下权限");
                else if (n == 0) app.toast("没找到音乐文件");
                else app.toast("扫描到 " + n + " 首");
            });
        }).start();
    }
}

/** 播放页：封面、歌名、进度、上一首 / 播放 / 下一首，收藏 / 模式 / 定时 / 更多。 */
class PlayerScreen extends Screen {

    private final Music.Listener listener = new Music.Listener() {
        @Override
        public void onMusicChanged() {
            if (Music.takeSleepNotice()) app.toast("定时结束，已暂停");
            app.invalidate();
        }
    };

    private boolean dragBar = false;
    private float dragMs = 0;
    private int pressed = -1;
    private boolean moved = false;
    private float downX, downY;

    private final RectF bar = new RectF();
    private final RectF btnPrev = new RectF();
    private final RectF btnPlay = new RectF();
    private final RectF btnNext = new RectF();
    private final RectF btnFav = new RectF();
    private final RectF btnMode = new RectF();
    private final RectF btnSleep = new RectF();
    private final RectF btnMore = new RectF();
    private final RectF disc = new RectF();

    private float cx, discCy, discR, titleY, artistY, barY, ctrlCy, rowY, rBig, rSml, rowR;
    private float discDeg = 0;
    private long lastFrame = 0;
    private boolean laid = false;

    PlayerScreen(RootView app) {
        super(app);
        title = "正在播放";
        showBack = true;
    }

    @Override
    public void onShow() {
        Music.addListener(listener);
        Music.init(app.getContext());
    }

    @Override
    public void onHide() {
        Music.removeListener(listener);
        super.onHide();
    }

    @Override
    public void onExternal() {
        if (app.current == this) {
            rebuild();
            app.invalidate();
        }
    }

    @Override
    protected float headerH() {
        return timeH() + dp(28) * ui();
    }

    @Override
    public boolean animating() {
        // 自己安排重绘节奏：播放时 80ms 一帧（封面转得动，又不至于一直 60fps 费电）
        return false;
    }

    @Override
    public void update() {
        super.update();
        long now = SystemClock.uptimeMillis();
        float dt = lastFrame == 0 ? 16f : Math.min(80f, now - lastFrame);
        lastFrame = now;
        if (Music.playing()) discDeg = (discDeg + dt * 0.011f) % 360f;
    }

    private void layout() {
        computeContent();
        float top = headerH();
        float bottom = H() - backStripH() - dp(2) * ui();
        cx = W() / 2f;
        rBig = dp(23) * ui();
        rSml = dp(17) * ui();
        rowR = dp(9.5f) * ui();

        boolean tall = H() / Math.max(1f, T.density) > 520f;
        if (tall) {
            float avail = bottom - top;
            // 封面以下那一段的真实高度：26+22+26+30 + 两个主键半径 + 22 + 图标行半径
            float rest = dp(126) * ui() + rBig * 2f + rowR;
            float coverD = Math.min(contentW * 0.84f, Math.max(dp(120) * ui(), avail - rest));
            float group = coverD + rest;
            float y0 = top + Math.max(0f, (avail - group) / 2f);
            discCy = y0 + coverD / 2f;
            discR = coverD / 2f;
            titleY = y0 + coverD + dp(26) * ui();
            artistY = titleY + dp(22) * ui();
            barY = artistY + dp(26) * ui();
            ctrlCy = barY + dp(30) * ui() + rBig;
            rowY = ctrlCy + rBig + dp(22) * ui();
        } else {
            // 屏高不到 195dp 的（老款 320px 表）整套缩小一档：
            // 不然封面、歌名和控制键会互相压在一起
            boolean tight = H() / Math.max(1f, T.density) < 195f;
            rBig = dp(tight ? 18.5f : 23f) * ui();
            rSml = dp(tight ? 13.5f : 17f) * ui();
            rowR = dp(tight ? 8f : 9.5f) * ui();
            rowY = bottom - dp(tight ? 7f : 10f) * ui();
            ctrlCy = bottom - dp(tight ? 39f : 45f) * ui();
            barY = ctrlCy - rBig - dp(tight ? 10f : 14f) * ui();
            artistY = barY - dp(tight ? 14f : 18f) * ui();
            titleY = artistY - dp(tight ? 15f : 19f) * ui();
            float coverTop = top + dp(2) * ui();
            // 留出歌名的字高，别让封面压到字上
            float coverSpace = titleY - dp(20) * ui() - coverTop;
            float d = Math.min(contentW * 0.60f, coverSpace);
            if (d < dp(38) * ui()) d = Math.min(contentW * 0.60f, dp(38) * ui());
            discR = d / 2f;
            discCy = coverTop + coverSpace / 2f;
        }

        float off = Math.min(contentW * 0.26f, dp(72) * ui());
        btnPlay.set(cx - rBig, ctrlCy - rBig, cx + rBig, ctrlCy + rBig);
        btnPrev.set(cx - off - rSml, ctrlCy - rSml, cx - off + rSml, ctrlCy + rSml);
        btnNext.set(cx + off - rSml, ctrlCy - rSml, cx + off + rSml, ctrlCy + rSml);

        float gap = dp(8) * ui();
        float total = rowR * 8f + gap * 3f;
        float x0 = cx - total / 2f + rowR;
        float pad = dp(6) * ui();
        for (int i = 0; i < 4; i++) {
            float bx = x0 + i * (rowR * 2f + gap);
            RectF r = i == 0 ? btnFav : i == 1 ? btnMode : i == 2 ? btnSleep : btnMore;
            r.set(bx - rowR - pad * 0.4f, rowY - rowR - pad * 0.4f,
                    bx + rowR + pad * 0.4f, rowY + rowR + pad * 0.4f);
        }

        bar.set(contentX + dp(2) * ui(), barY - dp(2) * ui(),
                contentX + contentW - dp(2) * ui(), barY + dp(2) * ui());
        disc.set(cx - discR, discCy - discR, cx + discR, discCy + discR);
        laid = true;
    }

    @Override
    public void draw(Canvas c) {
        drawBase(c);
        layout();
        Music.Track t = Music.current();

        int tint = 0;
        if (t != null) tint = Music.coverColor(t.path);
        if (tint == 0) tint = T.ACCENT_BG;
        drawBackdrop(c, tint);

        float labelSize = dp(10.5f) * ui();
        String state = Music.playing() ? "正在播放"
                : Music.preparing() ? "缓冲中" : "已暂停";
        String label = state + " · " + Music.MODE_T[Music.mode()];
        T.text(c, T.ellipsize(label, labelSize, false, contentW),
                cx, timeH() + dp(19) * ui(), labelSize, 0xFFB9C0CC, false, Paint.Align.CENTER);

        drawDisc(c, t);

        if (t == null && Music.hasSession()) {
            // 没有在播但记得上次：直接展示上次那首，点中间就开始
            float es = dp(13) * ui();
            T.text(c, "上次听到", cx, titleY, es, T.SUB, false, Paint.Align.CENTER);
            T.text(c, T.ellipsize(Music.sessionTitle(), dp(11) * ui(), false, contentW * 0.9f),
                    cx, artistY, dp(11) * ui(), T.DIM, false, Paint.Align.CENTER);
            drawControls(c, false, false);
            drawRow(c, false, false);
            drawBack(c);
            return;
        }

        if (t == null) {
            float es = dp(13) * ui();
            T.text(c, "还没有播放", cx, titleY, es, T.SUB, false, Paint.Align.CENTER);
            T.text(c, "去音乐库选一首", cx, artistY, dp(10) * ui(), T.DIM, false, Paint.Align.CENTER);
            drawRow(c, false, false);
            drawBack(c);
            return;
        }

        float ns = Math.min(dp(15.5f) * ui(), contentW * 0.075f);
        T.text(c, T.ellipsize(t.title, ns, true, contentW * 0.94f), cx, titleY,
                ns, 0xFFF6F7FA, true, Paint.Align.CENTER);
        float as = dp(10.5f) * ui();
        String sub = Music.error() != null ? Music.error() : t.sub();
        T.text(c, T.ellipsize(sub, as, false, contentW * 0.90f), cx, artistY,
                as, Music.error() != null ? T.BAD : 0xFFAAB1BD, false, Paint.Align.CENTER);

        drawProgress(c, t);
        drawControls(c, true, Music.playing());
        drawRow(c, Music.isFav(t.path), Music.sleepActive());
        drawBack(c);

        if (Music.playing() || Music.preparing()) app.postInvalidateDelayed(80);
    }

    /** 全屏底色：从封面主色渐变到黑。没有封面就用主题色，保持页面不空。 */
    private void drawBackdrop(Canvas c, int tint) {
        int top = argb(0xCC, Theme.blend(tint, 0xFF000000, 0.34f));
        int mid = argb(0xE8, Theme.blend(tint, 0xFF000000, 0.72f));
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new android.graphics.LinearGradient(0, 0, 0, H(),
                new int[]{top, mid, 0xFF000000}, new float[]{0f, 0.46f, 0.94f},
                Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W(), H(), p);

        float r = Math.max(discR * 1.45f, dp(60) * ui());
        p.setShader(new RadialGradient(cx, discCy, r,
                new int[]{argb(0x40, tint), 0x00000000},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, discCy, r, p);
        p.setShader(null);
    }

    private static int argb(int a, int rgb) {
        return (a << 24) | (rgb & 0x00FFFFFF);
    }

    private void drawDisc(Canvas c, Music.Track t) {
        float r = discR;
        if (r <= 2f) return;

        Paint sh = new Paint(Paint.ANTI_ALIAS_FLAG);
        sh.setColor(0x55000000);
        c.drawCircle(cx, discCy + dp(2.5f) * ui(), r * 1.01f, sh);

        android.graphics.Bitmap art = t == null ? null : Music.art(t.path);
        int sv = c.save();
        c.translate(cx, discCy);
        c.rotate(discDeg);
        c.clipPath(circlePath(r));
        if (art != null) {
            Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
            float k = Math.max(2f * r / art.getWidth(), 2f * r / art.getHeight());
            float w = art.getWidth() * k, h = art.getHeight() * k;
            RectF dst = new RectF(-w / 2f, -h / 2f, w / 2f, h / 2f);
            c.drawBitmap(art, null, dst, bp);
        } else {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new RadialGradient(-r * 0.2f, -r * 0.28f, r * 1.3f,
                    new int[]{0xFF39445C, 0xFF1E2333, 0xFF0C0E15},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(0, 0, r, p);
            AppIcons.draw(c, AppIcons.MUSIC, 0, 0, r * 0.62f, 0xB3E3C08A);
        }
        // 唱片高光：斜着的一道柔光，转起来才看得出来
        Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
        g.setShader(new android.graphics.LinearGradient(-r, -r, r * 0.4f, r * 0.6f,
                new int[]{0x33FFFFFF, 0x00FFFFFF, 0x00000000},
                new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(0, 0, r, g);
        c.restoreToCount(sv);

        Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(Math.max(1f, dp(0.8f) * ui()));
        edge.setColor(0x40FFFFFF);
        c.drawCircle(cx, discCy, r - edge.getStrokeWidth() / 2f, edge);

        // 外圈进度弧
        int dur = Music.duration();
        float pr = 0f;
        if (dur > 0) {
            int pos = dragBar ? (int) dragMs : Music.position();
            pr = Math.max(0f, Math.min(1f, pos / (float) dur));
        }
        float ar = r + dp(4.2f) * ui();
        RectF ring = new RectF(cx - ar, discCy - ar, cx + ar, discCy + ar);
        Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeWidth(Math.max(1.5f, dp(2f) * ui()));
        arc.setStrokeCap(Paint.Cap.ROUND);
        arc.setColor(0x33FFFFFF);
        c.drawCircle(cx, discCy, ar, arc);
        if (dur > 0) {
            arc.setColor(T.ACCENT);
            c.drawArc(ring, -90, Math.max(1.5f, 360f * pr), false, arc);
            if (pr > 0.004f) {
                double a = Math.toRadians(-90 + 360 * pr);
                float kx = cx + (float) Math.cos(a) * ar;
                float ky = discCy + (float) Math.sin(a) * ar;
                Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
                knob.setColor(T.ACCENT);
                c.drawCircle(kx, ky, Math.max(1.8f, dp(2.6f) * ui()), knob);
            }
        }
    }

    private final android.graphics.Path CIRCLE = new android.graphics.Path();

    private android.graphics.Path circlePath(float r) {
        CIRCLE.reset();
        CIRCLE.addCircle(0, 0, r, android.graphics.Path.Direction.CW);
        return CIRCLE;
    }

    private void drawProgress(Canvas c, Music.Track t) {
        int dur = Math.max(1, Music.duration());
        int pos = dragBar ? (int) dragMs : Music.position();
        pos = Math.max(0, Math.min(dur, pos));

        Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        track.setColor(0x33FFFFFF);
        c.drawRoundRect(bar, bar.height() / 2f, bar.height() / 2f, track);

        float p = pos / (float) dur;
        RectF fill = new RectF(bar.left, bar.top, bar.left + bar.width() * p, bar.bottom);
        if (fill.width() > 1f) {
            Paint fp = new Paint(Paint.ANTI_ALIAS_FLAG);
            fp.setColor(T.ACCENT);
            c.drawRoundRect(fill, fill.height() / 2f, fill.height() / 2f, fp);
        }
        Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
        knob.setColor(0xFFFFFFFF);
        c.drawCircle(bar.left + bar.width() * p, barY, Math.max(2f, dp(3.4f) * ui()), knob);

        float small = dp(8.8f) * ui();
        T.text(c, Music.posText(pos), bar.left, bar.top - dp(4) * ui(), small, 0xFF9AA2AF, false,
                Paint.Align.LEFT);
        T.text(c, Music.durText(dur), bar.right, bar.top - dp(4) * ui(), small, 0xFF9AA2AF, false,
                Paint.Align.RIGHT);
    }

    private void drawControls(Canvas c, boolean hasTrack, boolean playing) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        // 主键：实心主题色 + 外圈光晕
        p.setColor(argb(0x30, T.ACCENT));
        c.drawCircle(cx, ctrlCy, rBig * 1.14f, p);
        p.setColor(hasTrack ? T.ACCENT : 0xFF3A3F4A);
        c.drawCircle(cx, ctrlCy, rBig, p);
        AppIcons.draw(c, playing ? AppIcons.PAUSE : AppIcons.PLAY,
                cx, ctrlCy, rBig * 0.72f, 0xFF0D1420);

        // 上一首 / 下一首
        p.setColor(0x1FFFFFFF);
        c.drawCircle(btnPrev.centerX(), ctrlCy, rSml, p);
        c.drawCircle(btnNext.centerX(), ctrlCy, rSml, p);
        AppIcons.draw(c, AppIcons.PREV, btnPrev.centerX(), ctrlCy, rSml * 0.94f, 0xFFE2E5EB);
        AppIcons.draw(c, AppIcons.NEXT, btnNext.centerX(), ctrlCy, rSml * 0.94f, 0xFFE2E5EB);
    }

    private void drawRow(Canvas c, boolean fav, boolean sleep) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x1AFFFFFF);
        float[] xs = {btnFav.centerX(), btnMode.centerX(), btnSleep.centerX(), btnMore.centerX()};
        for (float x : xs) c.drawCircle(x, rowY, rowR, p);

        float is = rowR * 1.22f;
        AppIcons.heart(c, xs[0], rowY, is, fav ? 0xFFF0879B : 0xFFD6DAE2, fav);
        AppIcons.draw(c, AppIcons.REPEAT, xs[1], rowY, is,
                Music.mode() == Music.SHUFFLE ? T.ACCENT : 0xFFD6DAE2);
        AppIcons.draw(c, AppIcons.CLOCK, xs[2], rowY, is, sleep ? T.ACCENT : 0xFFD6DAE2);
        AppIcons.draw(c, AppIcons.MORE, xs[3], rowY, is, 0xFFD6DAE2);
    }

    // ---------------- 触摸 ----------------

    @Override
    public boolean onTouch(int action, float x, float y) {
        if (!laid) layout();
        if (action == 0) {
            downX = x;
            downY = y;
            moved = false;
            pressed = -1;
            if (btnPlay.contains(x, y)) pressed = 1;
            else if (btnPrev.contains(x, y)) pressed = 2;
            else if (btnNext.contains(x, y)) pressed = 3;
            else if (btnFav.contains(x, y)) pressed = 4;
            else if (btnMode.contains(x, y)) pressed = 5;
            else if (btnSleep.contains(x, y)) pressed = 6;
            else if (btnMore.contains(x, y)) pressed = 7;
            else if (disc.contains(x, y)) pressed = 8;
            else if (hitBar(x, y)) {
                dragBar = true;
                setDrag(x);
                Sfx.tap();
                return true;
            }
            if (hitBack(x, y)) return super.onTouch(action, x, y);
            return true;
        }
        if (action == 1) {
            if (dragBar) {
                setDrag(x);
                return true;
            }
            if (Math.abs(x - downX) > dp(8) || Math.abs(y - downY) > dp(8)) moved = true;
            return pressed >= 0;
        }
        if (action == 2) {
            if (dragBar) {
                dragBar = false;
                Music.seekTo((int) dragMs);
                app.invalidate();
                return true;
            }
            int p = pressed;
            pressed = -1;
            if (p > 0 && !moved) {
                Sfx.tap();
                if (p == 1) toggle();
                else if (p == 2) Music.prev(app.getContext());
                else if (p == 3) Music.next(app.getContext());
                else if (p == 4) favToggle();
                else if (p == 5) {
                    Music.cycleMode();
                    app.toast(Music.MODE_T[Music.mode()]);
                } else if (p == 6) {
                    int m = Music.cycleSleep();
                    app.toast(m <= 0 ? "睡眠定时已关闭" : "将在 " + m + " 分钟后暂停");
                } else if (p == 7) {
                    app.push(new MusicMoreScreen(app));
                } else if (p == 8) {
                    toggle();
                }
                app.invalidate();
                return true;
            }
            if (p == 8 && moved) {
                // 封面左右划：切歌
                float dx = x - downX;
                if (Math.abs(dx) > dp(30) && Math.abs(y - downY) < dp(36)) {
                    if (dx < 0) Music.next(app.getContext());
                    else Music.prev(app.getContext());
                    return true;
                }
            }
            return super.onTouch(action, x, y);
        }
        if (action == 3) {
            dragBar = false;
            pressed = -1;
        }
        return super.onTouch(action, x, y) || pressed > 0;
    }

    private void toggle() {
        if (Music.current() == null && Music.hasSession()) {
            Music.resumeSession(app.getContext());
            return;
        }
        Music.toggle(app.getContext());
    }

    private void favToggle() {
        Music.Track t = Music.current();
        if (t == null) return;
        boolean now = Music.toggleFav(t.path);
        app.toast(now ? "已收藏" : "已取消收藏");
    }

    private boolean hitBar(float x, float y) {
        return y >= bar.top - dp(18) * ui() && y <= bar.bottom + dp(18) * ui()
                && x >= bar.left - dp(12) * ui() && x <= bar.right + dp(12) * ui()
                && bar.width() > 10f;
    }

    private void setDrag(float x) {
        float p = (x - bar.left) / Math.max(1f, bar.width());
        p = Math.max(0f, Math.min(1f, p));
        dragMs = p * Math.max(1, Music.duration());
        app.invalidate();
    }

    /** 表冠：一格约 3 秒，比拖进度条细。 */
    @Override
    public void onCrown(float notches) {
        int dur = Music.duration();
        if (dur <= 0) return;
        int np = (int) (Music.position() + notches * 3000);
        np = Math.max(0, Math.min(dur - 500, np));
        Music.seekTo(np);
        app.invalidate();
    }
}

/** 播放设置：倍速、音量、睡眠定时、收藏、队列与文件信息。 */
class MusicMoreScreen extends ListScreen {

    private final Music.Listener listener = new Music.Listener() {
        @Override
        public void onMusicChanged() {
            if (app.current == MusicMoreScreen.this) rebuild();
        }
    };

    MusicMoreScreen(RootView app) {
        super(app, "播放设置", "倍速 · 音量 · 定时 · 队列");
    }

    @Override
    public void onShow() {
        Music.init(app.getContext());
        Music.addListener(listener);
        rebuild();
    }

    @Override
    public void onHide() {
        Music.removeListener(listener);
        super.onHide();
    }

    @Override
    protected void build() {
        Music.Track t = Music.current();

        if (t != null) {
            add("正在播放 · " + t.title, Music.playing() ? AppIcons.PLAY : AppIcons.PAUSE,
                    () -> app.push(new PlayerScreen(app)))
                    .value(Music.playing() ? "播放中" : "已暂停").accent(true);
        }

        add("播放倍速", AppIcons.SPARK, () -> {
            Music.cycleSpeed();
            app.toast("倍速 " + Music.speedName());
            rebuild();
        }).value(Music.speedName());

        Btn vol = add("音量", AppIcons.SOUND, null);
        vol.slider = true;
        vol.sMin = 0;
        vol.sMax = 100;
        vol.sVal = Music.volumePct();
        vol.unit = "%";
        vol.onChange = () -> Music.setVolumePct((int) vol.sVal);

        add("睡眠定时", AppIcons.MOON, () -> {
            int m = Music.cycleSleep();
            app.toast(m <= 0 ? "睡眠定时已关闭" : "将在 " + m + " 分钟后暂停");
            rebuild();
        }).value(Music.sleepText());

        if (t != null) {
            boolean fav = Music.isFav(t.path);
            add(fav ? "取消收藏" : "收藏这首", AppIcons.HEART, () -> {
                boolean now = Music.toggleFav(t.path);
                app.toast(now ? "已收藏" : "已取消收藏");
                rebuild();
            }).value(fav ? "已收藏" : "未收藏");
        }

        int ni = Music.nextIndex();
        if (ni >= 0 && ni != Music.index() && Music.size() > 0) {
            Music.Track nt = Music.tracks().get(ni);
            add("下一首 · " + nt.title, AppIcons.NEXT, () -> Music.play(app.getContext(), ni))
                    .value(Music.durText(nt.duration));
        } else if (Music.mode() == Music.SHUFFLE) {
            add("下一首", AppIcons.NEXT, () -> Music.next(app.getContext())).value("随机");
        }

        add("播放模式", AppIcons.REPEAT, () -> {
            Music.cycleMode();
            rebuild();
        }).value(Music.MODE_T[Music.mode()]);

        if (t != null) {
            add("复制文件路径", AppIcons.FILE, () -> {
                if (Updater.copy(app.getContext(), "音频路径", t.path)) app.toast("路径已复制");
                else app.toast("复制失败：" + t.path);
            });
        }

        note("数据都在这台设备上：收藏、最近播放和上次听到的位置会记住，重新扫描曲库也不会丢。"
                + "定时只在应用运行时生效，到点会自动暂停并保留进度。");
    }
}
