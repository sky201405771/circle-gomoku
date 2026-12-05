package com.circle.gomoku;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;

/** 台球：拖出杆方向与力度，松手击球。 */
public class PoolScreen extends Screen {

    private Pool g = new Pool();

    private final RectF table = new RectF();      // 台面（不含木框）
    private final RectF backRect = new RectF();
    private final RectF btnNew = new RectF();
    private final RectF btnHelp = new RectF();
    private final RectF cardA = new RectF(), cardB = new RectF();

    private float layW = -1, layH = -1, layUi = -1;

    private boolean aiming = false;
    private float aimX0, aimY0, aimX, aimY;
    private boolean pressedBack = false, pressedNew = false, pressedHelp = false;

    private boolean showResult = false;
    private boolean askRestart = false;
    private int bestShots = 0;

    private long lastTick = 0;
    private final Path tmpPath = new Path();
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dash = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float flashAt = -10000;
    private float flashX, flashY;

    public PoolScreen(RootView app) {
        super(app);
        title = "台球";
        subtitle = "拖出方向与力度 · 松手击球";
        showBack = true;
        bestShots = Store.getInt("bestPool", 0);
    }

    // ---------------- 布局 ----------------

    private float topH() {
        return timeH() + Math.min(dp(64) * ui(), H() * 0.15f);
    }

    private float bottomH() {
        // 自定义底栏已经自己避开了屏幕弧边，再整条叠 backStripH 会把桌面压扁
        return dp(62) * ui() + Math.min(bottomInset(), dp(18) * ui());
    }

    private void layout() {
        // contentW / contentX 由基类算，不调这一步 rowWidthAt 会拿到 0，底栏宽度算成负数
        computeContent();
        if (layW == W() && layH == H() && layUi == ui() && table.width() > 0) return;
        layW = W();
        layH = H();
        layUi = ui();

        float top = topH();
        float avail = H() - top - bottomH();
        float maxW;
        if (roundLayout()) {
            // 圆屏：整块矩形（含木框）的四角都要落在圆内
            maxW = Math.min(W(), H()) * 0.84f;
        } else {
            maxW = W() - dp(26);
        }
        float tw = Math.min(maxW, avail * 2f * 0.94f);
        float th = tw / 2f;
        float cx = W() / 2f;
        float cy = top + avail / 2f;
        table.set(cx - tw / 2f, cy - th / 2f, cx + tw / 2f, cy + th / 2f);

        // 底栏：返回 + 重开 + 规则
        float gap = dp(8) * ui();
        float h = Math.min(dp(42) * ui(), H() * 0.09f);
        float y = H() - bottomH() + (bottomH() - h) / 2f;
        float rowW = rowWidthAt(y + h / 2f, contentW);
        float x = (W() - rowW) / 2f;
        backRect.set(x, y, x + h, y + h);
        x += h + gap;
        // 两个功能键各占一半会宽得离谱，按上限收一下更接近列表页的比例
        float w = Math.min(dp(132) * ui(), (W() / 2f + rowW / 2f - x - gap) / 2f);
        btnNew.set(x, y, x + w, y + h);
        btnHelp.set(x + w + gap, y, x + w + gap + w, y + h);
    }

    /** 拖满力度所需的手腕行程。太长的话满力很费劲，轻重之间也分不开档。 */
    private float maxDrag() {
        return dp(76) * ui();
    }

    // ---------------- 交互 ----------------

    @Override
    public boolean onTouch(int action, float x, float y) {
        layout();
        if (action == 0) {
            if (showResult) {
                if (cardA.contains(x, y)) {
                    showResult = false;
                    restart();
                } else if (cardB.contains(x, y)) {
                    app.pop();
                }
                return true;
            }
            if (askRestart) {
                if (cardA.contains(x, y)) {          // 左：取消
                    askRestart = false;
                } else if (cardB.contains(x, y)) {   // 右：重开
                    askRestart = false;
                    restart();
                }
                invalidate();
                return true;
            }
            pressedBack = backRect.contains(x, y);
            pressedNew = btnNew.contains(x, y);
            pressedHelp = btnHelp.contains(x, y);
            if (!pressedBack && !pressedNew && !pressedHelp && g.idle()) {
                aiming = true;
                aimX0 = aimX = x;
                aimY0 = aimY = y;
            }
            invalidate();
            return true;
        }
        if (action == 1) {
            if (aiming) {
                aimX = x;
                aimY = y;
                invalidate();
            }
            return true;
        }
        if (action == 2) {
            if (pressedBack) {
                pressedBack = false;
                if (backRect.contains(x, y)) app.pop();
                return true;
            }
            if (pressedNew) {
                pressedNew = false;
                if (btnNew.contains(x, y)) {
                    if (askRestart) {
                        askRestart = false;
                        restart();
                    } else if (g.shots > 0 && !g.won) {
                        askRestart = true;
                        app.toast("再点一次以重开");
                    } else {
                        restart();
                    }
                }
                invalidate();
                return true;
            }
            if (pressedHelp) {
                pressedHelp = false;
                if (btnHelp.contains(x, y)) {
                    app.push(new TextScreen(app, "台球 · 玩法", Rules.pool()));
                }
                return true;
            }
            if (aiming) {
                aiming = false;
                float dx = x - aimX0, dy = y - aimY0;
                float len = (float) Math.sqrt(dx * dx + dy * dy);
                float maxDrag = maxDrag();
                if (len > dp(14) && g.idle()) {
                    float p = Math.min(1f, len / maxDrag);
                    g.shoot((float) Math.atan2(dy, dx), p);
                    Sfx.tap();
                    lastTick = 0;
                }
                invalidate();
            }
            return true;
        }
        if (action == 3) {
            aiming = false;
            pressedBack = pressedNew = pressedHelp = false;
            invalidate();
        }
        return true;
    }

    private void restart() {
        g.restart();
        showResult = false;
        aiming = false;
        Sfx.tap();
        invalidate();
    }

    @Override
    public void update() {
        long now = SystemClock.uptimeMillis();
        float dt = lastTick == 0 ? 0.0167f : Math.max(0.004f, Math.min(0.05f, (now - lastTick) / 1000f));
        lastTick = now;
        if (g.moving) {
            boolean pocket = g.step(dt);
            if (pocket) {
                Sfx.place(false);
                flashAt = now;
                flashX = sx(g.pocketX);
                flashY = sy(g.pocketY);
            }
            if (!g.moving && g.won) {
                showResult = true;
                Sfx.win();
                if (bestShots == 0 || g.shots < bestShots) {
                    bestShots = g.shots;
                    Store.setInt("bestPool", bestShots);
                }
            }
        }
    }

    @Override
    public boolean animating() {
        return g.moving;
    }

    /**
     * 台球页关掉右滑返回：在桌面上横向拖动就是出杆，两者抢手势必然误触。
     * 返回走左上角的圆键或系统返回键。
     */
    @Override
    public boolean swipeBackSupported() {
        return false;
    }

    // ---------------- 绘制 ----------------

    private float sx(float wx) {
        return table.left + wx / Pool.W * table.width();
    }

    private float sy(float wy) {
        return table.top + wy / Pool.H * table.height();
    }

    private float rr() {
        return Pool.R / Pool.W * table.width();
    }

    @Override
    public void draw(Canvas c) {
        if (Bg.has(true)) Bg.draw(c, true, W(), H());
        else c.drawColor(T.BG);
        layout();

        float ts = Math.min(dp(18) * ui(), H() * 0.040f);
        float ss = Math.min(dp(11.5f) * ui(), H() * 0.026f);
        float row = timeH() + (topH() - timeH()) * 0.50f;
        T.text(c, "台球", W() / 2f, row - ss * 0.9f, ts, T.TEXT, true, Paint.Align.CENTER);
        String sub = g.won ? "全部清台 · " + g.shots + " 杆"
                : "剩 " + g.targetsLeft() + "/" + g.targetsTotal() + " 球 · " + g.shots + " 杆"
                + (g.fouls > 0 ? " · 犯规 " + g.fouls : "");
        T.text(c, sub, W() / 2f, row + ss * 1.05f, ss, T.SUB, false, Paint.Align.CENTER);

        drawTable(c);
        drawBalls(c);
        if (aiming && g.idle()) drawAim(c);
        drawBottom(c);

        if (askRestart && !showResult) drawAskRestart(c);
        if (showResult) drawResult(c);
    }

    private void drawTable(Canvas c) {
        float pad = table.width() * 0.028f;
        RectF frame = new RectF(table);
        frame.inset(-pad, -pad);
        // 木框：外深内浅两道，暗角靠一层轻微渐变糊过去
        T.roundRect(c, frame, dp(10) * ui(), 0xFF3B2A1D);
        RectF lip = new RectF(frame);
        lip.inset(dp(1.2f), dp(1.2f));
        T.strokeRoundRect(c, lip, dp(9) * ui(), 0x33FFFFFF, Math.max(1f, dp(0.8f)));

        T.roundRect(c, table, dp(4) * ui(), 0xFF14512F);
        // 台面暗角
        glow.setShader(new RadialGradient(table.centerX(), table.centerY(),
                table.width() * 0.72f, 0x00000000, 0x55000000, Shader.TileMode.CLAMP));
        glow.setStyle(Paint.Style.FILL);
        c.drawRect(table, glow);
        glow.setShader(null);

        // 袋
        float pr = Pool.POCKET / Pool.W * table.width();
        int ap = aimedPocket();
        for (int i = 0; i < Pool.POCKETS.length; i++) {
            float[] p = Pool.POCKETS[i];
            float px = sx(p[0]), py = sy(p[1]);
            T.circle(c, px, py, pr * 1.12f, 0xFF2A1B10);
            T.circle(c, px, py, pr, 0xFF060606);
            // 对准了的袋会亮一圈，告诉玩家"这一杆能进"
            if (i == ap) {
                dash.setStyle(Paint.Style.STROKE);
                dash.setStrokeWidth(Math.max(1.5f, dp(1.8f)));
                dash.setColor(0xE6FFD98A);
                dash.setPathEffect(null);
                c.drawCircle(px, py, pr * 1.16f, dash);
            }
        }
        // 开球线
        float lineX = sx(Pool.CUE_X);
        T.hairline(c, lineX, table.top + dp(1), lineX, table.bottom - dp(1), 0x22FFFFFF);
    }

    private void drawBalls(Canvas c) {
        float r = rr();
        long now = SystemClock.uptimeMillis();
        for (Pool.Ball b : g.balls) {
            if (b.in) continue;
            float x = sx(b.x), y = sy(b.y);
            if (b.id == 0) {
                T.circle(c, x, y, r, 0xFFF7F7F2);
            } else {
                T.circle(c, x, y, r, g.colorOf(b.id));
                // 号码白心
                if (r > dp(7)) {
                    T.circle(c, x, y, r * 0.52f, 0xFFF7F7F2);
                    float fs = r * 0.86f;
                    T.text(c, String.valueOf(b.id), x, y + fs * 0.36f, fs, 0xFF1A1A1A,
                            true, Paint.Align.CENTER);
                }
            }
            // 顶部高光
            glow.setShader(new RadialGradient(x - r * 0.34f, y - r * 0.38f, r * 1.15f,
                    0x88FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            glow.setStyle(Paint.Style.FILL);
            c.drawCircle(x, y, r, glow);
            glow.setShader(null);
        }

        // 落袋闪光
        if (now - flashAt < 260) {
            float k = 1f - (now - flashAt) / 260f;
            T.circle(c, flashX, flashY, r * (1.2f + 1.4f * (1 - k)), (int) (0x66 * k) << 24);
        }
    }

    private void drawAim(Canvas c) {
        float dx = aimX - aimX0, dy = aimY - aimY0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < dp(10)) return;
        float ux = dx / len, uy = dy / len;
        float p = Math.min(1f, len / maxDrag());

        float ang = (float) Math.atan2(dy, dx);
        Pool.Aim pr = g.predict(ang);
        float x0 = sx(g.cue.x), y0 = sy(g.cue.y);
        float gx = sx(pr.gx), gy = sy(pr.gy);
        float r = rr();

        // 主射线：从母球边沿一直画到真正会撞上的位置，而不是画一条固定长度的虚线
        tmpPath.reset();
        tmpPath.moveTo(x0 + ux * r * 1.4f, y0 + uy * r * 1.4f);
        tmpPath.lineTo(gx, gy);
        dash.setStyle(Paint.Style.STROKE);
        dash.setStrokeWidth(Math.max(1.2f, dp(1.4f)));
        dash.setColor(0xCCFFFFFF);
        dash.setPathEffect(new DashPathEffect(new float[]{dp(5), dp(4)}, 0));
        dash.setStrokeCap(Paint.Cap.ROUND);
        c.drawPath(tmpPath, dash);
        dash.setPathEffect(null);

        // 幽灵球：母球撞上去时球心所在的位置，圈出来才知道"该瞄哪儿"
        dash.setColor(0x99FFFFFF);
        dash.setStrokeWidth(Math.max(1f, dp(1.1f)));
        if (pr.hitBall) {
            c.drawCircle(gx, gy, r, dash);
            c.drawCircle(gx, gy, r * 0.18f, dash);
        } else {
            // 没撞上球就只留一个端点，别把库边画成一个"假球"
            c.drawCircle(gx, gy, Math.max(2.4f, dp(2.8f)), dash);
        }

        // 目标球去向：沿两球连心线，长度跟力度走
        if (pr.hitBall) {
            float tl = table.width() * (0.13f + 0.09f * p);
            float bx = sx(pr.bx), by = sy(pr.by);
            dash.setColor(0xCCFFD98A);
            dash.setStrokeWidth(Math.max(1.2f, dp(1.5f)));
            dash.setPathEffect(new DashPathEffect(new float[]{dp(4), dp(4)}, 0));
            c.drawLine(bx, by, bx + pr.tx * tl, by + pr.ty * tl, dash);
            dash.setPathEffect(null);
            c.drawCircle(bx + pr.tx * tl, by + pr.ty * tl, Math.max(1.8f, dp(2f)), dash);
        }

        // 杆身：从母球反方向伸出来，长度随力度。裁到桌面内，
        // 母球贴库时杆不会横穿木框和背景，看着像画错了
        float back = table.width() * (0.08f + 0.14f * p);
        dash.setStrokeWidth(Math.max(2.2f, dp(2.6f)));
        dash.setColor(0xFFC9A468);
        int sc = c.save();
        c.clipRect(table);
        c.drawLine(x0 - ux * (r * 1.6f), y0 - uy * (r * 1.6f),
                x0 - ux * (r * 1.6f + back), y0 - uy * (r * 1.6f + back), dash);
        c.restoreToCount(sc);

        // 母球上的虚线圆，提示"这一颗是母球"
        dash.setStyle(Paint.Style.STROKE);
        dash.setColor(0x88FFFFFF);
        dash.setStrokeWidth(Math.max(1f, dp(1.1f)));
        c.drawCircle(x0, y0, r * 1.45f, dash);

        drawPower(c, p);
    }

    /**
     * 这一杆能不能直接进袋：从被撞球中心沿去向找最近的袋，夹角够小就把那个袋点亮。
     * 这是"太难进球"最直接的解法——看得见机会，手才知道往哪送。
     */
    private int aimedPocket() {
        if (!aiming || !g.idle()) return -1;
        float dx = aimX - aimX0, dy = aimY - aimY0;
        if (dx * dx + dy * dy < dp(10) * dp(10)) return -1;
        Pool.Aim pr = g.predict((float) Math.atan2(dy, dx));
        if (!pr.hitBall) return -1;
        int best = -1;
        float bestDot = 0.985f;      // 约 10° 以内算"对准了"
        for (int i = 0; i < Pool.POCKETS.length; i++) {
            float px = Pool.POCKETS[i][0] - pr.bx;
            float py = Pool.POCKETS[i][1] - pr.by;
            float d = (float) Math.sqrt(px * px + py * py);
            if (d < 1e-3f) continue;
            float dot = (px * pr.tx + py * pr.ty) / d;
            if (dot > bestDot) {
                bestDot = dot;
                best = i;
            }
        }
        return best;
    }

    private void drawPower(Canvas c, float p) {
        float h = Math.max(dp(3f), table.height() * 0.035f);
        float w = table.width() * 0.46f;
        float x = table.centerX() - w / 2f;
        float y = table.bottom + dp(13) * ui();
        T.roundRect(c, new RectF(x, y, x + w, y + h), h / 2f, 0x33FFFFFF);
        int col = p < 0.45f ? 0xFF81C995 : p < 0.78f ? 0xFFFDD663 : 0xFFF28B82;
        T.roundRect(c, new RectF(x, y, x + w * p, y + h), h / 2f, col);
    }

    private void drawBottom(Canvas c) {
        boolean bd = pressedBack;
        T.circle(c, backRect.centerX(), backRect.centerY(), backRect.width() / 2f,
                bd ? 0x55FFFFFF : 0x33FFFFFF);
        T.icon(c, T.Icons.BACK, backRect.centerX(), backRect.centerY(),
                backRect.width() * 0.46f, bd ? 0xFFFFFFFF : 0xFFE6E6E6);

        pill(c, btnNew, "重开", pressedNew, false);
        pill(c, btnHelp, "玩法", pressedHelp, false);
    }

    private void pill(Canvas c, RectF r, String s, boolean down, boolean accent) {
        T.pill(c, r, down ? T.CARD_DOWN : (accent ? T.ACCENT_BG : T.CARD_SOFT));
        float fs = Math.min(dp(13) * ui(), r.width() * 0.44f / Math.max(0.8f, T.fontScale));
        T.text(c, s, r.centerX(), T.baseline(r, fs), fs,
                accent ? T.ACCENT : 0xFFDDDDE2, accent, Paint.Align.CENTER);
    }

    private void drawAskRestart(Canvas c) {
        c.drawColor(0xC0000000);
        float w = Math.min(contentW, dp(300) * ui());
        float h = Math.min(dp(150) * ui(), Math.min(W(), H()) * 0.52f);
        float cx = W() / 2f, cy = H() / 2f;
        RectF card = new RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f);
        T.roundRect(c, card, dp(roundLayout() ? 30 : 22) * ui(), 0xFF232326);
        T.text(c, "重新开球？", cx, card.top + h * 0.32f, dp(17) * ui(), T.TEXT, true,
                Paint.Align.CENTER);
        T.text(c, "这一局的杆数会清空", cx, card.top + h * 0.48f, dp(11.5f) * ui(), T.SUB,
                false, Paint.Align.CENTER);
        float pad = dp(14) * ui(), bh = dp(38) * ui();
        float bw = (w - pad * 3f) / 2f;
        float by = card.bottom - pad - bh;
        cardA.set(card.left + pad, by, card.left + pad + bw, by + bh);
        cardB.set(card.right - pad - bw, by, card.right - pad, by + bh);
        T.pill(c, cardA, 0x3DFFFFFF);
        T.text(c, "取消", cardA.centerX(), T.baseline(cardA, dp(13) * ui()), dp(13) * ui(),
                T.TEXT, false, Paint.Align.CENTER);
        T.pill(c, cardB, T.ACCENT_BG);
        T.text(c, "重开", cardB.centerX(), T.baseline(cardB, dp(13) * ui()), dp(13) * ui(),
                T.ACCENT, true, Paint.Align.CENTER);
    }

    private void drawResult(Canvas c) {
        c.drawColor(0xC4000000);
        float w = Math.min(contentW, dp(320) * ui());
        float h = Math.min(dp(190) * ui(), Math.min(W(), H()) * 0.62f);
        float cx = W() / 2f, cy = H() / 2f;
        RectF card = new RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f);
        T.roundRect(c, card, dp(roundLayout() ? 32 : 24) * ui(), 0xFF232326);

        float ts = dp(20) * ui(), ss = dp(11.5f) * ui();
        T.text(c, "清台", cx, card.top + h * 0.30f, ts, T.TEXT, true, Paint.Align.CENTER);
        String line = g.shots + " 杆 · 犯规 " + g.fouls;
        T.text(c, line, cx, card.top + h * 0.47f, ss, T.SUB, false, Paint.Align.CENTER);
        if (bestShots > 0 && g.shots <= bestShots) {
            T.text(c, "最少杆纪录 " + bestShots, cx, card.top + h * 0.60f, ss, T.WARN,
                    false, Paint.Align.CENTER);
        }

        float bw = w * 0.40f, bh = dp(42) * ui(), gap = w * 0.05f;
        float by = card.bottom - dp(20) * ui() - bh;
        cardA.set(cx - gap / 2f - bw, by, cx - gap / 2f, by + bh);
        cardB.set(cx + gap / 2f, by, cx + gap / 2f + bw, by + bh);
        T.pill(c, cardA, T.ACCENT_BG);
        T.text(c, "再来一局", cardA.centerX(), T.baseline(cardA, dp(13) * ui()), dp(13) * ui(),
                T.ACCENT, true, Paint.Align.CENTER);
        T.pill(c, cardB, 0xFF2E2E33);
        T.text(c, "返回", cardB.centerX(), T.baseline(cardB, dp(13) * ui()), dp(13) * ui(),
                0xFFDDDDE2, false, Paint.Align.CENTER);
    }
}
