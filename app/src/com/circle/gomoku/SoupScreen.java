package com.circle.gomoku;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import java.util.ArrayList;
import java.util.Random;

/** 海龟汤：一张卡片读汤面，逐层给提示，最后揭汤底。 */
public class SoupScreen extends Screen {

    private static final Random RND = new Random();

    private int idx;
    private int hintLevel = 0;      // 0 无 1 提示一 2 提示二
    private boolean revealed = false;

    private final RectF backRect = new RectF();
    private final RectF btnHint = new RectF(), btnReveal = new RectF(), btnNext = new RectF();
    private final RectF card = new RectF();
    private boolean pressedBack, pressedHint, pressedReveal, pressedNext;

    private float scroll = 0, scrollMax = 0, vel = 0;
    private boolean dragging = false;
    private float downY = 0, lastY = 0;

    private static class Line {
        String s;
        float size;
        int color;
        boolean bold;
        float gap;      // 行前额外间距
        float h;

        Line(String s, float size, int color, boolean bold, float gap) {
            this.s = s;
            this.size = size;
            this.color = color;
            this.bold = bold;
            this.gap = gap;
        }
    }

    private final ArrayList<Line> lines = new ArrayList<>();
    private float contentH = 0;
    /** 汤底标题在内容里的纵向偏移，揭晓后直接滚到这里，而不是滚到最底。 */
    private float revealY = 0;
    private String sig = "";

    public SoupScreen(RootView app) {
        super(app);
        title = "海龟汤";
        subtitle = "读汤面 · 猜真相";
        showBack = true;
        idx = Store.getInt("soupIdx", 0);
    }

    private Soup.Q q() {
        return Soup.get(idx);
    }

    // ---------------- 布局 ----------------

    private float topH() {
        return timeH() + Math.min(dp(56) * ui(), H() * 0.135f);
    }

    private float bottomH() {
        return dp(58) * ui() + Math.min(bottomInset(), dp(18) * ui());
    }

    private void layout() {
        // 同 PoolScreen：没有这一步 contentW 是 0，底栏会算成负宽
        computeContent();
        float top = topH();
        float bottom = H() - bottomH();
        float gap = dp(8) * ui();
        float h = Math.min(dp(40) * ui(), (bottom - top) * 0.22f);
        float cy = bottom - h / 2f - dp(9) * ui();
        float rowW = rowWidthAt(cy, contentW);
        float x = (W() - rowW) / 2f;
        backRect.set(x, cy - h / 2f, x + h, cy + h / 2f);
        x += h + gap;
        float w = (W() / 2f + rowW / 2f - x - gap * 2f) / 3f;
        btnHint.set(x, cy - h / 2f, x + w, cy + h / 2f);
        btnReveal.set(x + w + gap, cy - h / 2f, x + w * 2 + gap, cy + h / 2f);
        btnNext.set(x + w * 2 + gap * 2, cy - h / 2f, x + w * 3 + gap * 2, cy + h / 2f);

        float cardTop = top + dp(4) * ui();
        float cardBot = cy - h / 2f - dp(10) * ui();
        float cw = rowWidthAt((cardTop + cardBot) / 2f, contentW);
        card.set(W() / 2f - cw / 2f, cardTop, W() / 2f + cw / 2f, cardBot);

        buildLines();
        // 内容不满一屏就把卡片收到底：一块大半是空的深色面板很难看
        float pad = cardPad();
        float need = contentH + pad * 2f;
        if (need < card.height()) {
            float nh = Math.max(Math.min(dp(120) * ui(), card.height()), need);
            // 纵向居中：否则卡片贴在顶部，和下面的按钮之间空出一大块
            float shift = (card.height() - nh) / 2f;
            card.top += shift;
            card.bottom = card.top + nh;
        }
    }

    /** 把当前状态（汤面 / 提示 / 汤底）排成行，尺寸不变就复用。 */
    private void buildLines() {
        float fsBody = Math.min(dp(13.5f) * ui(), card.width() * 0.050f);
        float fsHead = Math.min(dp(11) * ui(), card.width() * 0.044f);
        float pad = cardPad();
        float wrapW = card.width() - pad * 2f;
        String s = idx + "|" + hintLevel + "|" + revealed + "|" + Math.round(fsBody)
                + "|" + Math.round(wrapW) + "|" + Math.round(T.fontScale * 100);
        if (s.equals(sig)) return;
        sig = s;
        lines.clear();

        Soup.Q it = q();
        if (it == null) return;

        // 题名就是「海龟汤」的那一题（第一题）不再重复一遍，其余都显示出来
        String head = it.title.equals("海龟汤") ? "第 " + (idx + 1) + " 汤" : it.title;
        lines.add(new Line(head, fsHead, T.ACCENT, true, 0));
        for (String l : T.wrap(it.face, fsBody, wrapW)) {
            lines.add(new Line(l, fsBody, T.TEXT, false, 0));
        }

        if (hintLevel >= 1) {
            lines.add(new Line("", fsHead, T.SUB, false, fsHead * 0.9f));
            lines.add(new Line("提示 1", fsHead, T.WARN, true, 0));
            for (String l : T.wrap(it.hint1, fsBody, wrapW)) {
                lines.add(new Line(l, fsBody, 0xFFE8E8EC, false, 0));
            }
        }
        if (hintLevel >= 2) {
            lines.add(new Line("", fsHead, T.SUB, false, fsHead * 0.9f));
            lines.add(new Line("提示 2", fsHead, T.WARN, true, 0));
            for (String l : T.wrap(it.hint2, fsBody, wrapW)) {
                lines.add(new Line(l, fsBody, 0xFFE8E8EC, false, 0));
            }
        }
        if (revealed) {
            lines.add(new Line("", fsHead, T.SUB, false, fsHead * 1.1f));
            revealY = contentHOf(lines);
            lines.add(new Line("汤底", fsHead, T.GOOD, true, 0));
            for (String para : it.truth.split("\n")) {
                if (para.isEmpty()) {
                    lines.add(new Line("", fsBody, T.SUB, false, 0));
                    continue;
                }
                for (String l : T.wrap(para, fsBody, wrapW)) {
                    lines.add(new Line(l, fsBody, 0xFFD6E4D8, false, 0));
                }
            }
        }

        float y = 0;
        for (Line l : lines) {
            float lh = T.fs(l.size) * 1.70f;
            l.h = lh + l.gap;
            y += l.h;
        }
        contentH = y;
    }

    /** 当前累计高度（buildLines 里给汤底定位用）。 */
    private float contentHOf(ArrayList<Line> ls) {
        float y = 0;
        for (Line l : ls) y += T.fs(l.size) * 1.70f + l.gap;
        return y;
    }

    private float cardPad() {
        // 圆屏高度紧，内边距收一档，否则正文最后一行的下缘会被卡片底边切掉
        float base = roundLayout() ? dp(12) : dp(16);
        return Math.min(base * ui(), card.width() * 0.062f);
    }

    // ---------------- 交互 ----------------

    @Override
    public boolean onTouch(int action, float x, float y) {
        layout();
        if (action == 0) {
            pressedBack = backRect.contains(x, y);
            pressedHint = btnHint.contains(x, y);
            pressedReveal = btnReveal.contains(x, y);
            pressedNext = btnNext.contains(x, y);
            if (!pressedBack && !pressedHint && !pressedReveal && !pressedNext
                    && card.contains(x, y)) {
                dragging = true;
                moved = false;
                downY = lastY = y;
                vel = 0;
            }
            invalidate();
            return true;
        }
        if (action == 1) {
            if (dragging) {
                float dy = y - lastY;
                lastY = y;
                if (Math.abs(y - downY) > dp(6)) moved = true;
                if (moved) {
                    scroll -= dy;
                    clampScroll();
                    invalidate();
                }
            }
            return true;
        }
        if (action == 2) {
            if (pressedBack) {
                pressedBack = false;
                if (backRect.contains(x, y)) app.pop();
                return true;
            }
            if (pressedHint) {
                pressedHint = false;
                if (btnHint.contains(x, y)) {
                    if (hintLevel < 2) {
                        hintLevel++;
                        Sfx.tap();
                    } else {
                        app.toast("两道提示都给过了");
                    }
                    scroll = scrollMax = 0;
                    invalidate();
                }
                return true;
            }
            if (pressedReveal) {
                pressedReveal = false;
                if (btnReveal.contains(x, y)) {
                    if (!revealed) {
                        revealed = true;
                        Soup.markSeen(idx);
                        Sfx.place(false);
                        // 滚到汤底开头：长题面（加了提示之后尤其长）不会让人以为没反应
                        scroll = Math.max(0, revealY - dp(6) * ui());
                    } else {
                        revealed = false;
                        scroll = 0;
                    }
                    invalidate();
                }
                return true;
            }
            if (pressedNext) {
                pressedNext = false;
                if (btnNext.contains(x, y)) {
                    idx = Soup.next(idx, RND);
                    Store.setInt("soupIdx", idx);
                    hintLevel = 0;
                    revealed = false;
                    scroll = vel = 0;
                    Sfx.tap();
                    invalidate();
                }
                return true;
            }
            if (dragging) {
                dragging = false;
                if (moved) {
                    vel = (y - lastY) * 0.6f;
                }
            }
            return true;
        }
        if (action == 3) {
            dragging = false;
            pressedBack = pressedHint = pressedReveal = pressedNext = false;
        }
        return true;
    }

    private void clampScroll() {
        if (scroll < 0) {
            scroll = 0;
            vel = 0;
        }
        if (scroll > scrollMax) {
            scroll = scrollMax;
            vel = 0;
        }
    }

    @Override
    public void update() {
        if (Math.abs(vel) > 0.3f) {
            scroll += vel * 0.32f;
            vel *= 0.90f;
            if (Math.abs(vel) < 0.6f) vel = 0;
            clampScroll();
        }
    }

    @Override
    public boolean animating() {
        return Math.abs(vel) > 0.5f;
    }

    // ---------------- 绘制 ----------------

    @Override
    public void draw(Canvas c) {
        if (Bg.has(true)) Bg.draw(c, true, W(), H());
        else c.drawColor(T.BG);
        layout();

        float ts = Math.min(dp(18) * ui(), H() * 0.040f);
        float ss = Math.min(dp(11.5f) * ui(), H() * 0.026f);
        float row = timeH() + (topH() - timeH()) * 0.52f;
        T.text(c, "海龟汤", W() / 2f, row - ss * 0.9f, ts, T.TEXT, true, Paint.Align.CENTER);
        String sub = "第 " + (idx + 1) + "/" + Soup.count() + " 汤 · 已读 " + Soup.seenCount();
        T.text(c, sub, W() / 2f, row + ss * 1.05f, ss, T.SUB, false, Paint.Align.CENTER);

        drawCard(c);
        drawButtons(c);
    }

    private void drawCard(Canvas c) {
        T.roundRect(c, card, dp(roundLayout() ? 26 : 20) * ui(), 0xFF1B1B1E);
        T.strokeRoundRect(c, card, dp(roundLayout() ? 26 : 20) * ui(), 0x14FFFFFF,
                Math.max(1f, dp(0.8f)));

        float pad = cardPad();
        float viewTop = card.top + pad;
        float viewBot = card.bottom - pad;
        float viewH = viewBot - viewTop;

        // 先量再夹：内容短于视口时不该出现能拖的假象
        scrollMax = Math.max(0, contentH - viewH);
        if (scroll > scrollMax) scroll = scrollMax;
        if (scroll < 0) scroll = 0;

        int sv = c.save();
        c.clipRect(card.left + pad * 0.2f, viewTop, card.right - pad * 0.2f, viewBot);
        float y = viewTop - scroll;
        for (Line l : lines) {
            y += l.gap;
            if (y > viewBot + 4) break;
            if (!l.s.isEmpty() && y + l.h > viewTop - l.h) {
                T.text(c, l.s, card.left + pad, y + T.fs(l.size) * 1.06f,
                        l.size, l.color, l.bold, Paint.Align.LEFT);
            }
            y += T.fs(l.size) * 1.70f;
        }
        c.restoreToCount(sv);

        // 上下渐隐：暗示还能滚，又不割裂
        if (scroll > 1) fade(c, viewTop, card.top + pad * 0.2f, false);
        if (scroll < scrollMax - 1) fade(c, viewBot, card.bottom - pad * 0.2f, true);

        // 滚动条（内容超长时才出现）
        if (scrollMax > 1) {
            float frac = viewH / (viewH + scrollMax);
            float barH = Math.max(dp(28), viewH * frac);
            float p = scroll / scrollMax;
            float bx = card.right - dp(3.4f);
            T.roundRect(c, new RectF(bx, viewTop + (viewH - barH) * p, bx + dp(2.6f),
                    viewTop + (viewH - barH) * p + barH), dp(1.3f), 0x55FFFFFF);
        }
    }

    private void fade(Canvas c, float from, float to, boolean down) {
        int c0 = down ? 0x001B1B1E : 0xFF1B1B1E;
        int c1 = down ? 0xFF1B1B1E : 0x001B1B1E;
        android.graphics.LinearGradient g = new android.graphics.LinearGradient(
                0, from, 0, to, c0, c1, android.graphics.Shader.TileMode.CLAMP);
        Paint p = new Paint();
        p.setShader(g);
        c.drawRect(card.left, Math.min(from, to), card.right, Math.max(from, to), p);
        p.setShader(null);
    }

    private void drawButtons(Canvas c) {
        float fs = Math.min(dp(12.5f) * ui(), btnHint.width() * 0.42f / Math.max(0.8f, T.fontScale));

        T.circle(c, backRect.centerX(), backRect.centerY(), backRect.width() / 2f,
                pressedBack ? 0x55FFFFFF : 0x33FFFFFF);
        T.icon(c, T.Icons.BACK, backRect.centerX(), backRect.centerY(),
                backRect.width() * 0.46f, pressedBack ? 0xFFFFFFFF : 0xFFE6E6E6);

        String hintTxt = hintLevel >= 2 ? "提示 2/2" : "提示 " + (hintLevel + 1) + "/2";
        T.pill(c, btnHint, pressedHint ? T.CARD_DOWN : T.CARD_SOFT);
        T.text(c, hintTxt, btnHint.centerX(), T.baseline(btnHint, fs), fs,
                hintLevel >= 2 ? T.DIM : 0xFFDDDDE2, false, Paint.Align.CENTER);

        T.pill(c, btnReveal, revealed ? 0xFF2E3F35 : T.ACCENT_BG);
        T.text(c, revealed ? "收起" : "揭晓", btnReveal.centerX(), T.baseline(btnReveal, fs),
                fs, revealed ? T.GOOD : T.ACCENT, true, Paint.Align.CENTER);

        T.pill(c, btnNext, pressedNext ? T.CARD_DOWN : T.CARD_SOFT);
        T.text(c, "换一题", btnNext.centerX(), T.baseline(btnNext, fs), fs, 0xFFDDDDE2,
                false, Paint.Align.CENTER);
    }
}
