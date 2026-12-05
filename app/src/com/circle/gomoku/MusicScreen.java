package com.circle.gomoku;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;

/** 音乐库：正在播放 + 全部曲目。 */
public class MusicScreen extends ListScreen {

    private boolean scanning = false;
    private static boolean autoTried = false;

    private final Music.Listener listener = new Music.Listener() {
        @Override
        public void onMusicChanged() {
            if (app.current == MusicScreen.this) rebuild();
        }
    };

    public MusicScreen(RootView app) {
        super(app, "音乐", "");
    }

    @Override
    public void onShow() {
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

    @Override
    protected void build() {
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
        Btn now = add(cur == null ? "还没有播放" : "正在播放 · " + cur.title,
                cur == null ? AppIcons.MUSIC : AppIcons.PLAY,
                () -> app.push(new PlayerScreen(app)));
        now.accent = cur != null;
        if (cur != null) now.value = Music.playing() ? "播放中" : "已暂停";

        add(scanning ? "正在扫描…" : "扫描本机音乐", AppIcons.REFRESH, () -> {
            if (!scanning) scan();
        }).value(Music.size() + " 首");

        add("播放模式", AppIcons.REPEAT, () -> {
            Music.cycleMode();
            rebuild();
        }).value(Music.MODE_T[Music.mode()]);

        if (Music.size() == 0) {
            note("曲库是空的。点上面的「扫描本机音乐」，或者去「文件」页找一个音频文件直接播放。"
                    + "扫描会读取系统媒体库，只认时长超过 20 秒的音频，铃声和提示音不会混进来。");
            if (Music.scannedAt() != null) {
                note("上次扫描：" + Music.scannedAt());
            }
            return;
        }

        subtitle = Music.size() + " 首 · 点按播放";
        for (int i = 0; i < Music.size(); i++) {
            final int idx = i;
            Music.Track t = Music.tracks().get(i);
            boolean on = i == Music.index();
            Btn b = add(t.title, on ? (Music.playing() ? AppIcons.PLAY : AppIcons.PAUSE)
                    : AppIcons.MUSIC, () -> {
                Music.play(app.getContext(), idx);
                app.push(new PlayerScreen(app));
            });
            b.tag = idx;
            b.value = Music.durText(t.duration);
            b.iconColor = on ? T.ACCENT : 0;
            if (on) b.accent = true;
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

/** 播放页：封面、歌名、进度、上一首 / 播放 / 下一首、播放模式。 */
class PlayerScreen extends Screen {

    private final Music.Listener listener = new Music.Listener() {
        @Override
        public void onMusicChanged() {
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
    private final RectF btnMode = new RectF();

    PlayerScreen(RootView app) {
        super(app);
        title = "正在播放";
        showBack = true;
    }

    @Override
    public void onShow() {
        Music.addListener(listener);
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
    protected float headerH() {
        return timeH() + dp(28) * ui();
    }

    @Override
    public boolean animating() {
        // 不用 60fps：进度每 200ms 刷一次就够，省电
        return false;
    }

    @Override
    public void draw(Canvas c) {
        drawBase(c);
        // 播放页不是列表页，contentW / contentX 得自己算，否则所有横向尺寸都是 0
        computeContent();
        Music.Track t = Music.current();
        float top = headerH();
        float bottom = H() - backStripH() - dp(2) * ui();
        float cx = W() / 2f;

        float ts = dp(10.5f) * ui();
        T.text(c, "正在播放", cx, timeH() + dp(19) * ui(), ts, T.DIM, false, Paint.Align.CENTER);

        float rBig = dp(25) * ui();
        float rSml = dp(18) * ui();
        float modeY, ctrlCy, barY, artistY, titleY, coverCy, coverD;
        // 手表竖向空间紧，从底部反推、封面填剩下的空档；
        // 高屏则把整组内容当成一列居中，封面跟着放大，避免封面与控件中间空一大段。
        boolean tall = H() / Math.max(1f, T.density) > 520f;
        if (tall) {
            float avail = bottom - top;
            float rest = dp(90) * ui() + rBig * 2f;
            coverD = Math.min(contentW * 0.72f,
                    Math.max(dp(120) * ui(), avail - rest));
            float group = coverD + rest;
            float y0 = top + Math.max(0f, (avail - group) / 2f);
            coverCy = y0 + coverD / 2f;
            titleY = y0 + coverD + dp(26) * ui();
            artistY = titleY + dp(22) * ui();
            barY = artistY + dp(26) * ui();
            ctrlCy = barY + dp(30) * ui() + rBig;
            modeY = ctrlCy + rBig + dp(18) * ui();
        } else {
            modeY = bottom - dp(10) * ui();
            ctrlCy = bottom - dp(42) * ui();
            barY = ctrlCy - dp(44) * ui();
            artistY = barY - dp(20) * ui();
            titleY = artistY - dp(21) * ui();
            float coverTop = top + dp(2) * ui();
            float coverSpace = titleY - dp(20) * ui() - coverTop;
            coverD = Math.min(contentW * 0.60f, coverSpace);
            if (coverD < dp(56) * ui()) coverD = Math.min(contentW * 0.60f, dp(56) * ui());
            coverCy = coverTop + coverSpace / 2f;
        }
        drawCover(c, cx, coverCy, coverD / 2f);

        if (t == null) {
            float es = dp(13) * ui();
            T.text(c, "还没有播放", cx, titleY, es, T.SUB, false, Paint.Align.CENTER);
            float hs = dp(10) * ui();
            T.text(c, "去音乐库选一首", cx, artistY, hs, T.DIM, false, Paint.Align.CENTER);
            btnMode.setEmpty();
            drawBack(c);
            return;
        }

        float ns = Math.min(dp(15.5f) * ui(), contentW * 0.075f);
        T.text(c, T.ellipsize(t.title, ns, true, contentW * 0.94f), cx, titleY,
                ns, T.TEXT, true, Paint.Align.CENTER);
        float as = dp(10.5f) * ui();
        String sub = Music.error() != null ? Music.error() : t.sub();
        T.text(c, T.ellipsize(sub, as, false, contentW * 0.90f), cx, artistY,
                as, Music.error() != null ? T.BAD : T.SUB, false, Paint.Align.CENTER);

        // 进度条
        int dur = Math.max(1, Music.duration());
        int pos = dragBar ? (int) dragMs : Music.position();
        pos = Math.max(0, Math.min(dur, pos));
        bar.set(contentX + dp(2) * ui(), barY - dp(2) * ui(),
                contentX + contentW - dp(2) * ui(), barY + dp(2) * ui());
        T.roundRect(c, bar, bar.height() / 2f, 0xFF3A3A40);
        float p = pos / (float) dur;
        RectF fill = new RectF(bar.left, bar.top, bar.left + bar.width() * p, bar.bottom);
        if (fill.width() > 1f) T.roundRect(c, fill, fill.height() / 2f, T.ACCENT);
        T.circle(c, bar.left + bar.width() * p, barY, dp(4.2f) * ui(), T.ACCENT);

        float small = dp(9) * ui();
        T.text(c, Music.durText(pos), bar.left, bar.top - dp(5) * ui(), small, T.DIM, false,
                Paint.Align.LEFT);
        T.text(c, Music.durText(dur), bar.right, bar.top - dp(5) * ui(), small, T.DIM, false,
                Paint.Align.RIGHT);

        // 控制键
        float off = Math.min(contentW * 0.26f, dp(72) * ui());
        btnPlay.set(cx - rBig, ctrlCy - rBig, cx + rBig, ctrlCy + rBig);
        btnPrev.set(cx - off - rSml, ctrlCy - rSml, cx - off + rSml, ctrlCy + rSml);
        btnNext.set(cx + off - rSml, ctrlCy - rSml, cx + off + rSml, ctrlCy + rSml);

        T.circle(c, cx, ctrlCy, rBig, T.ACCENT_BG);
        AppIcons.draw(c, Music.playing() ? AppIcons.PAUSE : AppIcons.PLAY,
                cx, ctrlCy, rBig * 0.76f, 0xFFDDEBFF);
        T.circle(c, cx - off, ctrlCy, rSml, 0x22FFFFFF);
        AppIcons.draw(c, AppIcons.PREV, cx - off, ctrlCy, rSml * 0.96f, 0xFFDADAE0);
        T.circle(c, cx + off, ctrlCy, rSml, 0x22FFFFFF);
        AppIcons.draw(c, AppIcons.NEXT, cx + off, ctrlCy, rSml * 0.96f, 0xFFDADAE0);

        // 播放模式
        String mt = Music.MODE_T[Music.mode()];
        float mts = dp(9.5f) * ui();
        float mw = T.textWidth(mt, mts, false) + dp(26) * ui();
        float mh = dp(20) * ui();
        btnMode.set(cx - mw / 2f, modeY - mh / 2f, cx + mw / 2f, modeY + mh / 2f);
        T.pill(c, btnMode, 0x1FFFFFFF);
        T.text(c, mt, cx, T.baseline(btnMode, mts), mts, T.SUB, false, Paint.Align.CENTER);

        drawBack(c);

        if (Music.playing() || Music.preparing()) app.postInvalidateDelayed(200);
    }

    private void drawCover(Canvas c, float cx, float cy, float r) {
        if (r <= 1f) return;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(cx - r * 0.2f, cy - r * 0.28f, r * 1.25f,
                new int[]{0xFF39445C, 0xFF1E2333, 0xFF0C0E15},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, p);
        p.setShader(null);

        // 缓慢旋转的细环：暂停时停住，播放时才转
        long now = SystemClock.uptimeMillis();
        float deg = Music.playing() ? (now % 24000L) / 24000f * 360f : 0f;
        Paint s = new Paint(Paint.ANTI_ALIAS_FLAG);
        s.setStyle(Paint.Style.STROKE);
        s.setStrokeWidth(Math.max(1f, dp(0.9f)));
        s.setColor(0x33E3C08A);
        s.setStrokeCap(Paint.Cap.ROUND);
        RectF ring = new RectF(cx - r * 0.90f, cy - r * 0.90f, cx + r * 0.90f, cy + r * 0.90f);
        c.drawArc(ring, deg, 70, false, s);
        c.drawArc(ring, deg + 180, 34, false, s);
        s.setColor(0x66E3C08A);
        c.drawCircle(cx, cy, r, s);

        AppIcons.draw(c, AppIcons.MUSIC, cx, cy, r * 0.62f, 0xB3E3C08A);

        // 进度弧：贴着封面外缘，顺手当第二处进度显示
        int dur = Music.duration();
        if (dur > 0) {
            int pos = dragBar ? (int) dragMs : Music.position();
            float pr = Math.max(0f, Math.min(1f, pos / (float) dur));
            Paint pa = new Paint(Paint.ANTI_ALIAS_FLAG);
            pa.setStyle(Paint.Style.STROKE);
            pa.setStrokeWidth(Math.max(1.5f, dp(1.6f)));
            pa.setColor(T.ACCENT);
            pa.setStrokeCap(Paint.Cap.ROUND);
            RectF rr = new RectF(cx - r - dp(3) * ui(), cy - r - dp(3) * ui(),
                    cx + r + dp(3) * ui(), cy + r + dp(3) * ui());
            c.drawArc(rr, -90, 360f * pr, false, pa);
        }
    }

    // ---------------- 触摸 ----------------

    @Override
    public boolean onTouch(int action, float x, float y) {
        if (action == 0) {
            downX = x;
            downY = y;
            moved = false;
            pressed = -1;
            if (btnPlay.contains(x, y)) pressed = 1;
            else if (btnPrev.contains(x, y)) pressed = 2;
            else if (btnNext.contains(x, y)) pressed = 3;
            else if (btnMode.contains(x, y)) pressed = 4;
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
                if (p == 1) Music.toggle(app.getContext());
                else if (p == 2) Music.prev(app.getContext());
                else if (p == 3) Music.next(app.getContext());
                else if (p == 4) {
                    Music.cycleMode();
                    app.toast(Music.MODE_T[Music.mode()]);
                }
                app.invalidate();
                return true;
            }
            return super.onTouch(action, x, y);
        }
        if (action == 3) {
            dragBar = false;
            pressed = -1;
        }
        return super.onTouch(action, x, y) || pressed > 0;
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
