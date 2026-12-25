package com.circle.gomoku;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import java.io.InputStream;
import java.util.ArrayList;

/** 关于页：作者、简介、交流群与捐赠二维码。 */
public class AboutScreen extends Screen {

    private static final String INTRO =
            "「棋丸」取自《淮南子·齐俗训》「譬若播棋丸于地，员者走泽，方者处高」——圆的棋子滚得顺，方的棋局站得稳。"
                    + "棋丸是一个安静的棋类合集：五子棋、围棋、中国象棋、井字棋、2048 和人生重开。"
                    + "全部逻辑在本机运行，不联网、不收集任何数据。\n"
                    + "界面按 Wear OS 的小屏重做过，按钮避开了圆屏弧边，支持表冠滚动与棋盘缩放。";

    private Bitmap qr;
    private final ArrayList<String> introLines = new ArrayList<>();
    private float introW = -1;
    private float totalH = 0;

    private static final String QQ = "1129603220";
    private static final String QQ_LABEL = "QQ交流群：" + QQ;

    /** QQ 群号一行的可点区域（屏幕坐标，随滚动变化）。 */
    private final RectF qqHit = new RectF();
    private boolean qqDown = false;
    private float qqW = -1, qqWs = -1;
    private float downX = 0, downY = 0;

    private float dY = 0, lastY = 0;
    private long lastT = 0;
    private boolean moved2 = false;

    private final RectF card1 = new RectF(), card2 = new RectF(), card3 = new RectF();
    /** 二维码的可点区域（屏幕坐标），也用来数彩蛋的连点次数。 */
    private final RectF qrHit = new RectF();
    private int qrTaps = 0;
    private long qrTapAt = 0;
    private long eggAt = 0;

    public AboutScreen(RootView app) {
        super(app);
        this.title = "关于";
        this.subtitle = "";
        this.showBack = true;
        loadQr();
    }

    private void loadQr() {
        try {
            InputStream in = app.getContext().getAssets().open("qr.png");
            qr = BitmapFactory.decodeStream(in);
            in.close();
        } catch (Throwable t) {
            qr = null;
        }
    }

    @Override
    public boolean animating() {
        if (eggAt > 0 && System.currentTimeMillis() - eggAt < 3400) return true;
        return Math.abs(velocity) > 0.4f || scrollAlpha > 0;
    }

    /** 卡片底：开了毛玻璃就透出背景，否则维持原来的不透明色。 */
    private void glassCard(Canvas c, RectF r) {
        float rad = dp(22) * ui();
        if (Settings.glassOn) Bg.glass(c, r, rad);
        else T.roundRect(c, r, rad, T.CARD);
    }

    @Override
    public void draw(Canvas c) {
        drawBase(c);
        computeContent();

        float pad = dp(16) * ui();
        float is = dp(13.5f) * ui();
        float lh = is * 1.72f;
        float wText = contentW - pad * 2;
        if (introW != wText) {
            introLines.clear();
            introLines.addAll(T.wrap(INTRO, is, wText));
            introW = wText;
        }

        float h1 = dp(126) * ui();
        float h2 = introLines.size() * lh + dp(30) * ui();
        float qrSide = Math.min(contentW * 0.60f, dp(168) * ui());
        float h3 = qrSide + dp(78) * ui();
        float gap = dp(12) * ui();
        totalH = h1 + gap + h2 + gap + h3 + dp(18) * ui();

        float viewH = H() - listTop - dp(10) * ui() - bottomInset();
        maxScroll = Math.max(0, totalH - viewH);
        if (scrollY > maxScroll) scrollY = maxScroll;
        if (scrollY < 0) scrollY = 0;

        int sv = c.save();
        c.clipRect(0, listTop, W(), H() - bottomInset());
        float y = listTop - scrollY;

        // ---- 名片 ----（圆屏时按所在高度的弦宽收窄，避免卡进弧边）
        float w1 = rowWidthAt(y + h1 / 2f, contentW);
        card1.set(W() / 2f - w1 / 2f, y, W() / 2f + w1 / 2f, y + h1);
        glassCard(c, card1);
        T.text(c, "棋丸", W() / 2f, y + dp(46) * ui(), dp(30) * ui(), T.ACCENT, true, Paint.Align.CENTER);
        T.text(c, Ver.label(app.getContext()) + " · 原生版", W() / 2f, y + dp(70) * ui(), dp(11) * ui(), T.SUB, false,
                Paint.Align.CENTER);
        T.text(c, "作者：sky小羲 + WorkBuddy", W() / 2f, y + dp(92) * ui(), dp(11) * ui(), T.SUB, false,
                Paint.Align.CENTER);
        // QQ 群号：点一下复制
        float qs = dp(11) * ui();
        float qBase = y + dp(111) * ui();
        if (qqWs != qs) {
            qqW = T.textWidth(QQ_LABEL, qs, false);
            qqWs = qs;
        }
        qqHit.set(W() / 2f - qqW / 2f - dp(8) * ui(), qBase - qs * 1.5f,
                W() / 2f + qqW / 2f + dp(8) * ui(), qBase + qs * 0.9f);
        T.text(c, QQ_LABEL, W() / 2f, qBase, qs, qqDown ? T.ACCENT : T.SUB, false, Paint.Align.CENTER);
        float ul = qs * 0.42f;
        T.roundRect(c, new RectF(W() / 2f - qqW / 2f, qBase + ul, W() / 2f + qqW / 2f, qBase + ul + dp(1) * ui()),
                dp(0.5f) * ui(), 0x30FFFFFF);
        y += h1 + gap;

        // ---- 简介 ----
        float w2 = rowWidthAt(y + h2 / 2f, contentW);
        float x2 = W() / 2f - w2 / 2f;
        card2.set(x2, y, x2 + w2, y + h2);
        glassCard(c, card2);
        float tx2 = Math.max(x2 + pad, W() / 2f - (contentW - pad * 2) / 2f);
        float ty = y + dp(15) * ui() + is;
        for (String ln : introLines) {
            T.text(c, ln, tx2, ty, is, 0xFFD5D5DA, false, Paint.Align.LEFT);
            ty += lh;
        }
        y += h2 + gap;

        // ---- 捐赠 ----
        float w3 = rowWidthAt(y + h3 / 2f, contentW);
        card3.set(W() / 2f - w3 / 2f, y, W() / 2f + w3 / 2f, y + h3);
        glassCard(c, card3);
        T.text(c, "如果喜欢，请作者喝杯咖啡", W() / 2f, y + dp(24) * ui(), dp(12) * ui(), T.SUB, false,
                Paint.Align.CENTER);

        float qx = W() / 2f - qrSide / 2f;
        float qy = y + dp(38) * ui();
        RectF box = new RectF(qx - dp(7) * ui(), qy - dp(7) * ui(),
                qx + qrSide + dp(7) * ui(), qy + qrSide + dp(7) * ui());
        T.roundRect(c, box, dp(10) * ui(), 0xFFFFFFFF);
        if (qr != null) {
            Paint p = new Paint();
            p.setFilterBitmap(false);
            p.setAntiAlias(false);
            c.drawBitmap(qr, null, new RectF(qx, qy, qx + qrSide, qy + qrSide), p);
        } else {
            T.text(c, "二维码缺失", W() / 2f, qy + qrSide / 2f, dp(12) * ui(), T.DIM, false,
                    Paint.Align.CENTER);
        }
        T.text(c, "扫码请作者喝一杯", W() / 2f, y + h3 - dp(12) * ui(), dp(11) * ui(), T.DIM, false,
                Paint.Align.CENTER);
        qrHit.set(box);

        c.restoreToCount(sv);
        drawEgg(c);

        drawScrollBar(c);
        layoutHeader(c);
        drawBack(c);
    }

    @Override
    public boolean onTouch(int action, float x, float y) {
        if (action == 0) {
            dY = lastY = y;
            downX = x;
            downY = y;
            lastT = evTime > 0 ? evTime : android.os.SystemClock.uptimeMillis();
            moved2 = false;
            velocity = 0;
            dragging = false;
            backDown = hitBack(x, y);
            qqDown = !backDown && qqHit.contains(x, y);
            if (backDown || qqDown) invalidate();
            return true;
        }
        if (action == 1) {
            if (backDown) {
                if (!hitBack(x, y)) {
                    backDown = false;
                    invalidate();
                }
                return true;
            }
            if (qqDown && (Math.abs(x - downX) > dp(6) * ui() || Math.abs(y - downY) > dp(6) * ui())) {
                qqDown = false;
                invalidate();
            }
            float d = y - lastY;
            // 横着划一大段再抬手，也不能算成"点到了二维码"
            if (!moved2 && (Math.abs(y - dY) > dp(5) || Math.abs(x - downX) > dp(5))) {
                moved2 = true;
                dragging = maxScroll > 0;
            }
            if (dragging) {
                long now = evTime > 0 ? evTime : android.os.SystemClock.uptimeMillis();
                // 单帧跳三分之一个屏：换手指导致的坐标突变，重新锚定
                if (Math.abs(d) > H() * 0.34f) {
                    lastY = y;
                    lastT = now;
                    velocity = 0;
                    return true;
                }
                scrollY -= d;
                if (scrollY < 0) scrollY = 0;
                if (scrollY > maxScroll) scrollY = maxScroll;
                if (Math.abs(d) >= 0.5f) {
                    float dt = Math.max(4f, Math.min(48f, now - lastT));
                    velocity = -(d / dt) * 16f;
                    if (Math.abs(velocity) > 90f) velocity = velocity > 0 ? 90f : -90f;
                    lastT = now;
                } else if (now - lastT > 40) {
                    velocity *= 0.5f;
                }
                scrollAlpha = 255;
            }
            lastY = y;
            return true;
        }
        if (action == 2) {
            if (backDown) {
                backDown = false;
                if (hitBack(x, y)) {
                    goBack();
                    return true;
                }
                invalidate();
                return true;
            }
            if (qqDown) {
                boolean hit = !moved2 && qqHit.contains(x, y);
                qqDown = false;
                invalidate();
                if (hit) {
                    copyQq();
                    return true;
                }
            }
            if (!moved2 && qrHit.contains(x, y)) {
                tapQr();
            }
            dragging = false;
            // 停手超过 80ms 才抬手：按住不动然后松开，不该再飘一段
            long upT = evTime > 0 ? evTime : android.os.SystemClock.uptimeMillis();
            if (upT - lastT > 80) velocity = 0;
            if (Math.abs(velocity) < 0.8f) velocity = 0;
            return true;
        }
        if (action == 3) {
            backDown = false;
            qqDown = false;
            dragging = false;
            velocity = 0;
        }
        return true;
    }

    private void copyQq() {
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager)
                    app.getContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            if (cm == null) {
                app.toast("剪贴板不可用");
                return;
            }
            cm.setPrimaryClip(android.content.ClipData.newPlainText("QQ群号", QQ));
            app.toast("已复制群号 " + QQ);
        } catch (Throwable t) {
            app.toast("复制失败，群号 " + QQ);
        }
    }

    // ---------------- 彩蛋：连点五下捐款码 ----------------

    private void tapQr() {
        long now = System.currentTimeMillis();
        if (now - qrTapAt > 1200) qrTaps = 1;
        else qrTaps++;
        qrTapAt = now;
        if (qrTaps >= 5) {
            qrTaps = 0;
            eggAt = now;
            Sfx.win();
            invalidate();
        }
    }

    private void drawEgg(Canvas c) {
        if (eggAt <= 0) return;
        long dt = System.currentTimeMillis() - eggAt;
        if (dt > 3400) return;
        float fade = dt < 2500 ? 1f : 1f - (dt - 2500) / 900f;
        int a = Math.max(0, Math.min(255, Math.round(fade * 255f)));
        float u = ui();

        float ts = dp(17) * u;
        float ss = dp(10.5f) * u;
        String msg = "被你发现啦😘";
        float w = Math.min(contentW, Math.max(dp(190) * u, T.textWidth(msg, ts, true) + dp(46) * u));
        float h = dp(74) * u;
        float cx = W() / 2f, cy = H() / 2f;

        // 背后压暗一层，卡片才跳出来
        c.drawColor((int) (a * 0.76f) << 24);
        RectF box = new RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f);
        T.roundRect(c, box, dp(22) * u, (a << 24) | 0x3A1B2A);
        T.roundRect(c, new RectF(box.left, box.top, box.right, box.top + dp(3) * u),
                dp(2) * u, (a << 24) | 0xFF5C7A);

        T.text(c, msg, cx, box.top + h * 0.46f, ts, (a << 24) | 0xFFE9C6, true, Paint.Align.CENTER);
        T.text(c, "别扫啦，这里只有一句谢谢", cx, box.top + h * 0.74f, ss,
                (a << 24) | 0xFFB98BA6, false, Paint.Align.CENTER);
    }
}
