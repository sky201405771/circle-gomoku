package com.circle.gomoku;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 2048 界面。 */
public class Screen2048 extends Screen {

    private G2048 g;
    private final Handler H = new Handler(Looper.getMainLooper());
    private static final ExecutorService AI = Executors.newSingleThreadExecutor();

    private boolean hosted = false;
    private boolean thinking = false;
    private boolean showResult = false;
    private int session = 0;
    private int deltaPts = 0;

    private final ArrayList<G2048> undoStack = new ArrayList<>();
    private final ArrayList<Long> undoScore = new ArrayList<>();

    private float downX, downY;
    private boolean tracking = false;
    private long startAt = System.currentTimeMillis();

    private final RectF boardRect = new RectF();
    private final RectF backRect = new RectF();
    private final RectF cardA = new RectF(), cardB = new RectF();
    private final ArrayList<Btn> ctl = new ArrayList<>();

    private float layW = -1, layH = -1, layUi = -1;

    public Screen2048(RootView app) {
        super(app);
        this.title = "2048";
        this.subtitle = "";
        g = new G2048(Settings.board2048);
    }

    private int best() {
        return Store.getInt("best2048_" + g.N, 0);
    }

    private void saveBest() {
        if (g.score > best()) Store.setInt("best2048_" + g.N, (int) g.score);
    }

    private float topH() {
        return timeH() + Math.min(dp(70) * ui(), H() * 0.145f);
    }

    private float topRowY() {
        return timeH() + (topH() - timeH()) * 0.52f;
    }

    private float bottomH() {
        return dp(74) * ui();
    }

    private void layout() {
        computeContent();
        if (layW == W() && layH == H() && layUi == ui() && !ctl.isEmpty()) return;
        layW = W();
        layH = H();
        layUi = ui();

        float top = topH();
        float avail = H() - top - bottomH();
        float side = Math.min(W() - dp(28) * ui(), avail);
        float cx = W() / 2f, cy = top + avail / 2f;
        boardRect.set(cx - side / 2f, cy - side / 2f, cx + side / 2f, cy + side / 2f);

        ctl.clear();
        float gap = dp(9) * ui();
        float h = Math.min(dp(44) * ui(), H() * 0.095f);
        float y = H() - bottomH() + (bottomH() - h) / 2f;
        float rowW = rowWidthAt(y + h / 2f, contentW);
        float x = (W() - rowW) / 2f;
        float right = x + rowW;
        // 返回键固定在底栏最左端
        backRect.set(x, y, x + h, y + h);
        x += h + gap;
        float w = Math.max(dp(34) * ui(), (right - x - gap * 2) / 3f);
        ctl.add(new Btn("悔棋", 0, this::undo));
        ctl.add(new Btn("托管", 0, this::toggleHost));
        ctl.add(new Btn("重开", 0, this::reset));
        for (Btn b : ctl) {
            b.small = true;
            b.rect.set(x, y, x + w, y + h);
            x += w + gap;
        }
    }

    private void pushUndo() {
        undoStack.add(g.clone2());
        undoScore.add(g.score);
        if (undoStack.size() > 30) {
            undoStack.remove(0);
            undoScore.remove(0);
        }
    }

    private void undo() {
        if (thinking) return;
        if (undoStack.isEmpty()) {
            app.toast("没有可悔的步");
            return;
        }
        g = undoStack.remove(undoStack.size() - 1);
        undoScore.remove(undoScore.size() - 1);
        showResult = false;
        deltaPts = 0;
        Sfx.tap();
        invalidate();
    }

    private void reset() {
        if (confirmTwice("r2048")) {
            session++;
            hosted = false;
            thinking = false;
            showResult = false;
            g.restart();
            undoStack.clear();
            startAt = System.currentTimeMillis();
            Sfx.tap();
            invalidate();
        } else {
            app.toast("再点一次以重开");
        }
    }

    private void toggleHost() {
        hosted = !hosted;
        Sfx.tap();
        if (hosted) stepAI(120);
        invalidate();
    }

    private void stepAI(long delay) {
        if (!hosted || thinking || g.over) return;
        thinking = true;
        final int sess = session;
        final G2048 snapshot = g.clone2();
        AI.execute(() -> {
            int dir = G2048.bestMove(snapshot, 3);
            H.post(() -> {
                thinking = false;
                if (sess != session || !hosted) return;
                if (dir < 0) {
                    hosted = false;
                    return;
                }
                pushUndo();
                g.move(dir);
                afterMove();
                if (hosted && !g.over) stepAI(110);
            });
        });
        invalidate();
    }

    private void afterMove() {
        saveBest();
        if (g.over) finish();
        invalidate();
    }

    private void finish() {
        hosted = false;
        showResult = true;
        Sfx.lose();
        String live = Store.getStr("live.2048", null);
        if (live != null) Store.remove("live.2048");
    }

    /** 表冠：上转向上合、下转向下合，和手指滑动一致。 */
    @Override
    public void onCrown(float notches) {
        if (showResult || hosted || g.over) return;
        if (Math.abs(notches) < 0.5f) return;
        swipe(notches > 0 ? 2 : 0);
        invalidate();
    }

    private void swipe(int dir) {        if (g.over || thinking || hosted) return;
        pushUndo();
        if (g.move(dir)) {
            Sfx.slide();
            afterMove();
        } else {
            undoStack.remove(undoStack.size() - 1);
            undoScore.remove(undoScore.size() - 1);
        }
    }

    @Override
    public boolean onTouch(int action, float x, float y) {
        layout();
        if (action == 0) {
            tracking = true;
            downX = x;
            downY = y;
            pressed = null;
            if (showResult) {
                if (cardA.contains(x, y)) {
                    showResult = false;
                    resetDirect();
                } else if (cardB.contains(x, y)) {
                    app.pop();
                }
                return true;
            }
            if (backRect.contains(x, y)) {
                pressed = new Btn("", 0, null);
                pressed.rect.set(backRect);
                return true;
            }
            for (Btn b : ctl) if (b.rect.contains(x, y)) pressed = b;
            return true;
        }
        if (action == 2) {
            if (showResult) return true;
            if (pressed != null) {
                Btn b = pressed;
                pressed = null;
                if (b.rect.equals(backRect)) {
                    app.pop();
                    return true;
                }
                if (b.rect.contains(x, y)) b.action.run();
                return true;
            }
            if (!tracking) return true;
            tracking = false;
            float dx = x - downX, dy = y - downY;
            float th = dp(22);
            if (Math.abs(dx) < th && Math.abs(dy) < th) return true;
            if (Math.abs(dx) > Math.abs(dy)) swipe(dx > 0 ? 1 : 3);
            else swipe(dy > 0 ? 2 : 0);
            return true;
        }
        if (action == 3) {
            tracking = false;
            pressed = null;
        }
        return true;
    }

    private void resetDirect() {
        session++;
        hosted = false;
        thinking = false;
        g.restart();
        undoStack.clear();
        startAt = System.currentTimeMillis();
        Sfx.tap();
        invalidate();
    }

    @Override
    public boolean onBack() {
        if (g.score > best()) saveBest();
        return false;
    }

    // ---------------- 绘制 ----------------

    private static int tileColor(int v) {
        switch (v) {
            case 2: return 0xFF35353A;
            case 4: return 0xFF3F3F46;
            case 8: return 0xFF6E5B3E;
            case 16: return 0xFF8A5A38;
            case 32: return 0xFF9B4632;
            case 64: return 0xFFA83626;
            case 128: return 0xFF8E7A2E;
            case 256: return 0xFF9C8A31;
            case 512: return 0xFF8F9C31;
            case 1024: return 0xFF5E8F45;
            case 2048: return 0xFF3E8F6B;
            default: return 0xFF2F6E8F;
        }
    }

    @Override
    public void draw(Canvas c) {
        if (Bg.has(true)) Bg.draw(c, true, W(), H());
        else c.drawColor(T.BG);
        layout();

        float ts = Math.min(dp(19) * ui(), H() * 0.042f);
        float row = topRowY();
        T.text(c, "2048", W() / 2f, row + ts * 0.34f, ts, T.TEXT, true, Paint.Align.CENTER);
        float ss = Math.min(dp(12) * ui(), H() * 0.028f);
        T.text(c, "分数 " + g.score + " · 最高 " + Math.max(best(), (int) g.score), W() / 2f,
                row + ts * 0.34f + ss * 1.72f, ss, T.SUB, false, Paint.Align.CENTER);

        // 棋盘底
        float pad = boardRect.width() * 0.025f;
        RectF bg = new RectF(boardRect);
        T.roundRect(c, bg, dp(16) * ui(), 0xFF141416);

        int n = g.N;
        float cell = (bg.width() - pad * 2) / n;
        float gapPx = cell * 0.055f;
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                float l = bg.left + pad + x * cell + gapPx / 2;
                float t = bg.top + pad + y * cell + gapPx / 2;
                RectF r = new RectF(l, t, l + cell - gapPx, t + cell - gapPx);
                int v = g.c[y][x];
                T.roundRect(c, r, cell * 0.13f, v == 0 ? 0xFF212125 : tileColor(v));
                if (v == 0) continue;
                String s = String.valueOf(v);
                float fs = cell * (s.length() <= 2 ? 0.40f : s.length() == 3 ? 0.32f : 0.25f);
                int col = v <= 4 ? 0xFFB9B9C0 : 0xFFFFFFFF;
                T.text(c, s, r.centerX(), T.baseline(r, fs), fs, col, true, Paint.Align.CENTER);
            }
        }

        for (Btn b : ctl) {
            boolean on = "托管".equals(b.text) && hosted;
            T.pill(c, b.rect, on ? 0xFF2B3F62 : (b == pressed ? T.CARD_DOWN : T.CARD_SOFT));
            float cfs = Math.min(dp(13) * ui(), b.rect.width() * 0.42f / Math.max(0.8f, T.fontScale));
            T.text(c, T.ellipsize(b.text, cfs, on, b.rect.width() - dp(4) * ui()),
                    b.rect.centerX(), T.baseline(b.rect, cfs), cfs,
                    on ? T.ACCENT : 0xFFDDDDE2, on, Paint.Align.CENTER);
        }

        boolean bd = pressed != null && pressed.rect.equals(backRect);
        T.circle(c, backRect.centerX(), backRect.centerY(), backRect.width() / 2f,
                bd ? 0x55FFFFFF : 0x33FFFFFF);
        T.icon(c, T.Icons.BACK, backRect.centerX(), backRect.centerY(), backRect.width() * 0.46f,
                bd ? 0xFFFFFFFF : 0xFFE6E6E6);

        if (showResult) drawOverlay(c);
    }

    private void drawOverlay(Canvas c) {
        c.drawColor(0xC4000000);
        boolean round = roundLayout();
        float w = Math.min(contentW, dp(340) * ui());
        float h = round ? Math.min(dp(206) * ui(), Math.min(W(), H()) * 0.66f)
                : dp(206) * ui();
        float cx = W() / 2f, cy = H() / 2f;
        RectF card = new RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f);
        T.roundRect(c, card, dp(round ? 34 : 26) * ui(), 0xFF232326);

        boolean newBest = g.score >= best() && g.score > 0;
        T.text(c, "无路可走", cx, card.top + h * 0.30f, dp(24) * ui(), T.TEXT, true, Paint.Align.CENTER);
        String sub = "本局 " + g.score + " 分" + (newBest ? " · 新纪录" : "");
        T.text(c, sub, cx, card.top + h * 0.47f, dp(12.5f) * ui(), T.SUB, false, Paint.Align.CENTER);

        float bw = w * 0.40f, bh = dp(46) * ui();
        float gap = w * 0.05f;
        cardA.set(cx - gap / 2f - bw, card.bottom - dp(22) * ui() - bh, cx - gap / 2f, card.bottom - dp(22) * ui());
        cardB.set(cx + gap / 2f, cardA.top, cx + gap / 2f + bw, cardA.bottom);
        T.pill(c, cardA, 0xFF2B3F62);
        T.text(c, "再来一局", cardA.centerX(), T.baseline(cardA, dp(14) * ui()), dp(14) * ui(),
                T.ACCENT, true, Paint.Align.CENTER);
        T.pill(c, cardB, 0xFF2E2E33);
        T.text(c, "返回", cardB.centerX(), T.baseline(cardB, dp(14) * ui()), dp(14) * ui(),
                0xFFDDDDE2, false, Paint.Align.CENTER);
    }

    @Override
    public boolean animating() {
        return hosted || thinking;
    }
}
