package com.circle.gomoku;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

/**
 * 扫雷页：方阵自绘，点按翻开、长按插旗、双击数字和弦。
 *
 * <p>圆屏上棋盘按弦宽收窄，状态条（雷数 / 计时 / 重开）固定在棋盘上方，
 * 不会被底部返回键压住。</p>
 */
public class MinesScreen extends Screen {

    private static final int[] LEVEL_N = {8, 10, 12};
    private static final int[] LEVEL_M = {10, 18, 28};
    private static final String[] LEVEL_T = {"轻松 8×8", "标准 10×10", "硬核 12×12"};

    private static final int[] NUM_COLOR = {
            0, 0xFF7EA6FF, 0xFF7BD88F, 0xFFFF8A80, 0xFFC79CFF,
            0xFFFFC46B, 0xFF6FD3E0, 0xFFFF9BD2, 0xFFB0B0B8
    };

    private Mines m;
    private int level;
    private float boardX, boardY, side, cell;
    private final RectF barRect = new RectF();
    private final RectF resetRect = new RectF();
    private final RectF levelRect = new RectF();

    private int pressR = -1, pressC = -1;
    private long downAt = 0;
    private boolean longDone = false;
    private boolean resetDown = false, levelDown = false;

    private long startAt = 0, endAt = 0;
    private long nowMs = 0;

    public MinesScreen(RootView app) {
        super(app);
        this.title = "扫雷";
        this.showBack = true;
        level = Math.max(0, Math.min(2, Settings.mineLevel));
        newGame();
    }

    private void newGame() {
        m = new Mines(LEVEL_N[level], LEVEL_N[level], LEVEL_M[level]);
        startAt = 0;
        endAt = 0;
        pressR = pressC = -1;
        longDone = false;
        subtitle = LEVEL_T[level] + " · " + bestText();
    }

    private String bestText() {
        int b = Store.getInt("mineBest" + level, 0);
        return b > 0 ? "最佳 " + time(b) : "还没有记录";
    }

    @Override
    public void onShow() {
        super.onShow();
        subtitle = LEVEL_T[level] + " · " + bestText();
    }

    @Override
    public boolean animating() {
        return pressR >= 0 || (startAt > 0 && !m.over()) || m.over();
    }

    private void layoutBoard() {
        computeContent();
        float barH = dp(34) * ui();
        float top = listTop + barH + dp(10) * ui();
        float bottom = H() - bottomInset() - dp(4) * ui();
        float availH = Math.max(dp(80) * ui(), bottom - top);

        float s = Math.min(contentW, availH);
        if (roundLayout()) {
            // 棋盘是正方形，只能按"最窄处"取，也就是中间那一行的弦宽
            float allow = circleHalfWidth(H() / 2f) * 2f - dp(8) * ui();
            s = Math.min(s, allow);
        }
        side = Math.max(dp(90) * ui(), s);
        cell = side / m.cols;
        boardX = (W() - side) / 2f;
        // 圆屏上 availH 本来就贴着 side，居中和贴顶一样；手机上如果居中，
        // 棋盘上方会空出一大片，所以按圆屏居中、方屏贴顶处理
        boardY = roundLayout() ? top + (availH - side) / 2f : top + dp(6) * ui();

        barRect.set(contentX, listTop + dp(2) * ui(), contentX + contentW, listTop + barH);
        float third = barRect.width() / 3f;
        levelRect.set(barRect.left, barRect.top, barRect.left + third, barRect.bottom);
        resetRect.set(barRect.right - third, barRect.top, barRect.right, barRect.bottom);
    }

    @Override
    public void update() {
        nowMs = android.os.SystemClock.uptimeMillis();
        // 长按 350ms 就把旗插上，不必等抬手——手表上等抬手太难受
        if (pressR >= 0 && !longDone && !m.over()
                && nowMs - downAt >= 350) {
            longDone = true;
            if (m.state[m.idx(pressR, pressC)] == Mines.OPEN) {
                m.chord(pressR, pressC);
            } else {
                m.toggleFlag(pressR, pressC);
                Sfx.tap();
            }
            invalidate();
        }
        if (m.over() && endAt == 0) endAt = nowMs;
    }

    @Override
    public void draw(Canvas c) {
        drawBase(c);
        layoutBoard();

        drawStatus(c);
        drawBoard(c);
        drawResult(c);

        drawScrollBar(c);
        layoutHeader(c);
        drawBack(c);
    }

    private void drawStatus(Canvas c) {
        float u = ui();
        T.pill(c, barRect, 0xCC1C1C20);

        float ts = dp(12.5f) * u;
        float base = T.baseline(barRect, ts);

        // 左：剩余雷数
        float ix = barRect.left + dp(12) * u;
        drawMineIcon(c, ix + ts * 0.34f, barRect.centerY(), ts * 0.78f, 0xFFF28B82);
        T.text(c, "" + m.remainMines(), ix + ts * 0.86f, base, ts, 0xFFF2B8B5, true, Paint.Align.LEFT);

        // 中：计时
        String t = time(elapsed());
        T.text(c, t, barRect.centerX(), base, ts, m.over() ? T.DIM : T.TEXT, true, Paint.Align.CENTER);

        // 右：重开
        T.text(c, "重开", resetRect.centerX(), base, ts, resetDown ? T.ACCENT : T.SUB, false,
                Paint.Align.CENTER);
    }

    private long elapsed() {
        if (startAt == 0) return 0;
        long now = endAt > 0 ? endAt : android.os.SystemClock.uptimeMillis();
        return Math.max(0, now - startAt);
    }

    private void drawBoard(Canvas c) {
        float u = ui();
        RectF frame = new RectF(boardX, boardY, boardX + side, boardY + side);
        T.roundRect(c, frame, dp(12) * u, 0xE6141417);

        float pad = Math.max(1f, cell * 0.05f);
        float rad = Math.max(2f, cell * 0.16f);
        float ns = Math.min(cell * 0.54f, dp(20) * u);

        for (int r = 0; r < m.rows; r++) {
            for (int col = 0; col < m.cols; col++) {
                int i = m.idx(r, col);
                float x0 = boardX + col * cell + pad;
                float y0 = boardY + r * cell + pad;
                RectF cr = new RectF(x0, y0, x0 + cell - pad * 2f, y0 + cell - pad * 2f);
                int st = m.state[i];
                boolean isPress = (r == pressR && col == pressC);

                if (st == Mines.FLAG) {
                    T.roundRect(c, cr, rad, 0xFF3A2B2F);
                    drawFlag(c, cr.centerX(), cr.centerY(), cell * 0.50f, 0xFFF28B82);
                } else if (st == Mines.OPEN) {
                    if (m.mine[i]) {
                        T.roundRect(c, cr, rad, m.boom ? 0xFF5A2024 : 0xFF242428);
                        drawMineIcon(c, cr.centerX(), cr.centerY(), cell * 0.46f, 0xFF1A1A1C);
                    } else {
                        T.roundRect(c, cr, rad, 0xFF1B1B1F);
                        int n = m.num[i];
                        if (n > 0) {
                            T.text(c, "" + n, cr.centerX(), T.baseline(cr, ns), ns, NUM_COLOR[n],
                                    true, Paint.Align.CENTER);
                        }
                    }
                } else {
                    // 失败时把没翻开的雷也亮出来，玩家才知道踩的是哪颗
                    if (m.boom && m.mine[i]) {
                        T.roundRect(c, cr, rad, 0xFF332022);
                        drawMineIcon(c, cr.centerX(), cr.centerY(), cell * 0.46f, 0xFF8A3A3E);
                    } else {
                        T.roundRect(c, cr, rad, isPress ? 0xFF3E3E46 : 0xFF2A2A30);
                    }
                }
            }
        }
    }

    private void drawFlag(Canvas c, float cx, float cy, float s, int color) {
        RectF pole = new RectF(cx - s * 0.05f, cy - s * 0.20f, cx + s * 0.05f, cy + s * 0.34f);
        T.roundRect(c, pole, s * 0.05f, color);
        android.graphics.Path p = new android.graphics.Path();
        p.moveTo(cx + s * 0.04f, cy - s * 0.34f);
        p.lineTo(cx + s * 0.40f, cy - s * 0.18f);
        p.lineTo(cx + s * 0.04f, cy - s * 0.02f);
        p.close();
        Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        pt.setColor(color);
        pt.setStyle(Paint.Style.FILL);
        c.drawPath(p, pt);
    }

    private void drawMineIcon(Canvas c, float cx, float cy, float s, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(cx, cy, s * 0.34f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, s * 0.10f));
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 4; i++) {
            double a = Math.PI / 4 * i;
            float dx = (float) Math.cos(a) * s * 0.52f;
            float dy = (float) Math.sin(a) * s * 0.52f;
            c.drawLine(cx - dx, cy - dy, cx + dx, cy + dy, p);
        }
    }

    private void drawResult(Canvas c) {
        if (!m.over()) return;
        float u = ui();
        String msg = m.win ? "清场 · " + time(elapsed()) : "踩雷了";
        float ts = dp(13) * u;
        float w = Math.min(contentW, Math.max(dp(130) * u, T.textWidth(msg, ts, true) + dp(40) * u));
        float h = dp(40) * u;
        RectF box = new RectF(W() / 2f - w / 2f, boardY + side / 2f - h / 2f,
                W() / 2f + w / 2f, boardY + side / 2f + h / 2f);
        T.pill(c, box, m.win ? 0xF02A4A34 : 0xF05A2428);
        T.text(c, msg, box.centerX(), T.baseline(box, ts), ts,
                m.win ? 0xFFA8E6B8 : 0xFFFFB3B0, true, Paint.Align.CENTER);
        if (m.win) {
            float ss = dp(10.5f) * u;
            T.text(c, "点「重开」再来一局", box.centerX(), box.bottom + ss * 1.9f, ss,
                    0xFFA8E6B8, false, Paint.Align.CENTER);
        }
    }

    // ---------------- 触摸 ----------------

    private int cellAt(float x, float y) {
        if (cell <= 0) return -1;
        if (x < boardX || y < boardY || x >= boardX + side || y >= boardY + side) return -1;
        int col = (int) ((x - boardX) / cell);
        int r = (int) ((y - boardY) / cell);
        if (!m.inside(r, col)) return -1;
        return r * m.cols + col;
    }

    @Override
    public boolean onTouch(int action, float x, float y) {
        if (action == 0) {
            downX = x;
            downY = y;
            resetDown = resetRect.contains(x, y);
            levelDown = levelRect.contains(x, y);
            if (resetDown || levelDown) {
                invalidate();
                return true;
            }
            backDown = hitBack(x, y);
            if (backDown) {
                invalidate();
                return true;
            }
            int i = cellAt(x, y);
            pressR = i < 0 ? -1 : i / m.cols;
            pressC = i < 0 ? -1 : i % m.cols;
            downAt = android.os.SystemClock.uptimeMillis();
            longDone = false;
            invalidate();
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
            if (pressR >= 0) {
                int i = cellAt(x, y);
                int r = i < 0 ? -1 : i / m.cols;
                int col = i < 0 ? -1 : i % m.cols;
                if (r != pressR || col != pressC) {
                    // 手指滑出格子：取消这次按压，避免误翻
                    pressR = pressC = -1;
                    invalidate();
                }
            }
            return true;
        }
        if (action == 2) {
            if (resetDown) {
                resetDown = false;
                if (resetRect.contains(x, y)) {
                    newGame();
                    Sfx.tap();
                    invalidate();
                    return true;
                }
            }
            if (levelDown) {
                levelDown = false;
                if (levelRect.contains(x, y)) {
                    level = (level + 1) % 3;
                    Settings.mineLevel = level;
                    Store.setInt("mineLevel", level);
                    newGame();
                    Sfx.tap();
                    invalidate();
                    return true;
                }
            }
            if (backDown) {
                backDown = false;
                if (hitBack(x, y)) {
                    goBack();
                    return true;
                }
                invalidate();
                return true;
            }
            if (pressR >= 0) {
                int i = cellAt(x, y);
                boolean same = i >= 0 && i / m.cols == pressR && i % m.cols == pressC;
                if (same && !longDone && !m.over()) {
                    if (startAt == 0) startAt = android.os.SystemClock.uptimeMillis();
                    boolean changed = m.reveal(pressR, pressC);
                    if (changed) {
                        if (m.boom) {
                            Sfx.lose();
                        } else if (m.win) {
                            Sfx.win();
                            endAt = android.os.SystemClock.uptimeMillis();
                            int ms = (int) Math.max(0, endAt - startAt);
                            int best = Store.getInt("mineBest" + level, 0);
                            if (best <= 0 || ms < best) {
                                Store.setInt("mineBest" + level, ms);
                                app.toast("新纪录 " + time(ms));
                            }
                            subtitle = LEVEL_T[level] + " · " + bestText();
                        } else {
                            Sfx.tap();
                        }
                    }
                }
                pressR = pressC = -1;
                invalidate();
            }
            dragging = false;
            if (Math.abs(velocity) < 0.8f) velocity = 0;
            return true;
        }
        if (action == 3) {
            pressR = pressC = -1;
            resetDown = levelDown = false;
            backDown = false;
            invalidate();
        }
        return true;
    }

    /** 表冠在这页不滚列表，改成什么都不做——扫雷没有纵向内容。 */
    @Override
    public void onCrown(float notches) {
    }

    private static String time(long ms) {
        long s = Math.max(0, ms / 1000);
        return String.format(java.util.Locale.US, "%02d:%02d", s / 60, s % 60);
    }
}
