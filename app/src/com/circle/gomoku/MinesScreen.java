package com.circle.gomoku;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

/**
 * 扫雷页：方阵自绘，点按翻开、长按插旗、双击数字格和弦。
 *
 * <p>盘面行列与雷数都可以自定义（状态条左侧那一格点开就是设置面板），
 * 也可以切到全屏，把小格子放大看清楚。放大后单指拖动平移、双指捏合缩放，
 * 手表上没有多点触控时用表冠缩放。</p>
 */
public class MinesScreen extends Screen {

    private static final int[] LEVEL_N = {8, 10, 12};
    private static final int[] LEVEL_M = {10, 18, 28};
    private static final String[] LEVEL_T = {"轻松 8×8", "标准 10×10", "硬核 12×12"};

    static final int MIN_DIM = 5, MAX_DIM = 24;

    /** 面板预设：{行, 列, 雷}。 */
    private static final int[][] PRESET = {
            {8, 8, 10}, {10, 10, 18}, {12, 12, 28}, {16, 16, 40}
    };

    private static final int[] NUM_COLOR = {
            0, 0xFF7EA6FF, 0xFF7BD88F, 0xFFFF8A80, 0xFFC79CFF,
            0xFFFFC46B, 0xFF6FD3E0, 0xFFFF9BD2, 0xFFB0B0B8
    };

    private Mines m;
    private int level;

    private float boardX, boardY, boardW, boardH, cell;
    /** 可见区域：非全屏是状态条之下、返回键之上；全屏是整块屏幕。 */
    private final RectF view = new RectF();
    private final RectF barRect = new RectF();
    /** 状态条四格：雷数 / 计时 / 全屏 / 重开，各自一个热区。 */
    private final RectF timeRect = new RectF();
    private final RectF resetRect = new RectF();
    private final RectF fullRect = new RectF();
    private final RectF levelRect = new RectF();
    private final RectF zoomChip = new RectF();
    private final RectF exitChip = new RectF();

    /** 游戏内全屏：去掉标题、状态条和返回键，棋盘铺满。 */
    private boolean full;
    private final Viewport vp = new Viewport();

    private int pressR = -1, pressC = -1;
    private long downAt = 0;
    private boolean longDone = false;
    private boolean resetDown = false, fullDown = false, levelDown = false;
    private float panX0, panY0, startTx, startTy;
    private boolean panning = false;

    private long startAt = 0, endAt = 0;
    private long nowMs = 0;

    // ---- 自定义面板 ----
    private boolean cfgOpen = false;
    private int cfRows, cfCols, cfMines;
    private final RectF cfgBox = new RectF();
    private final RectF[] cfgMinus = {new RectF(), new RectF(), new RectF()};
    private final RectF[] cfgPlus = {new RectF(), new RectF(), new RectF()};
    private final RectF[] cfgPreset = {new RectF(), new RectF(), new RectF(), new RectF()};
    private final RectF cfgOk = new RectF(), cfgCancel = new RectF();

    public MinesScreen(RootView app) {
        super(app);
        this.title = "扫雷";
        this.showBack = true;
        level = Math.max(0, Math.min(2, Settings.mineLevel));
        newGame();
    }

    private void newGame() {
        if (Settings.mineCustom) {
            m = new Mines(Settings.mineRows, Settings.mineCols, Settings.mineMines);
        } else {
            m = new Mines(LEVEL_N[level], LEVEL_N[level], LEVEL_M[level]);
        }
        startAt = 0;
        endAt = 0;
        pressR = pressC = -1;
        longDone = false;
        panning = false;
        zoomChip.setEmpty();
        subtitle = desc() + " · " + bestText();
    }

    /** 当前盘面的一句话描述。 */
    private String desc() {
        return m.cols + "×" + m.rows + " · " + m.mines + " 雷";
    }

    private String bestKey() {
        if (Settings.mineCustom) {
            return "mineBestC" + m.rows + "x" + m.cols + "x" + m.mines;
        }
        return "mineBest" + level;
    }

    private String bestText() {
        int b = Store.getInt(bestKey(), 0);
        return b > 0 ? "最佳 " + time(b) : "还没有记录";
    }

    @Override
    public void onShow() {
        super.onShow();
        subtitle = desc() + " · " + bestText();
    }

    @Override
    public boolean animating() {
        return pressR >= 0 || (startAt > 0 && !m.over()) || m.over() || vp.animating();
    }

    // ---------------- 布局 ----------------

    private void layoutBoard() {
        computeContent();
        float u = ui();
        float barH = dp(34) * u;
        // 全屏时这些热区全部作废，避免拿上一帧的旧矩形误判
        levelRect.setEmpty();
        fullRect.setEmpty();
        resetRect.setEmpty();
        timeRect.setEmpty();

        if (full) {
            float pad = dp(5) * u;
            if (roundLayout()) {
                // 圆屏全屏：取内接正方形，四个角刚好压在圆上，不会被裁掉
                float side = Math.min(W(), H()) * 0.706f;
                view.set(W() / 2f - side / 2f, H() / 2f - side / 2f,
                        W() / 2f + side / 2f, H() / 2f + side / 2f);
            } else {
                view.set(pad, pad, W() - pad, H() - pad);
            }
        } else {
            float top = listTop + barH + dp(10) * u;
            float bottom = H() - bottomInset() - dp(4) * u;
            view.set(contentX, top, contentX + contentW, Math.max(top + dp(40) * u, bottom));

            barRect.set(contentX, listTop + dp(2) * u, contentX + contentW, listTop + barH);
            float q = barRect.width() / 4f;
            levelRect.set(barRect.left, barRect.top, barRect.left + q, barRect.bottom);
            timeRect.set(levelRect.right, barRect.top, levelRect.right + q, barRect.bottom);
            fullRect.set(timeRect.right, barRect.top, timeRect.right + q, barRect.bottom);
            resetRect.set(barRect.right - q, barRect.top, barRect.right, barRect.bottom);
        }

        cell = Math.min(view.width() / m.cols, view.height() / m.rows);
        boardW = cell * m.cols;
        boardH = cell * m.rows;
        boardX = view.centerX() - boardW / 2f;
        // 手机上竖着留一大条空黑没意义，贴顶放；圆屏才居中，视觉重心才稳
        boardY = roundLayout() || full ? view.centerY() - boardH / 2f
                : view.top + dp(6) * ui();

        vp.pivot(boardX + boardW / 2f, boardY + boardH / 2f);
        vp.clamp(boardW / 2f, boardH / 2f, view.left, view.top, view.right, view.bottom);

        // 缩放提示 / 全屏浮钮
        float cs = dp(11) * u;
        String zt = String.format(java.util.Locale.US, "%.1f×", vp.s);
        float zw = T.textWidth(zt, cs, true) + T.textWidth("还原", cs, false) + dp(26) * u;
        float ch = dp(22) * u;
        zoomChip.set(view.right - zw, view.top + dp(3) * u, view.right, view.top + dp(3) * u + ch);

        if (full) {
            float eh = dp(26) * u;
            float ew = dp(74) * u;
            float bw = dp(52) * u;
            float cy = H() - dp(16) * u;
            exitChip.set(W() / 2f - ew / 2f, cy - eh, W() / 2f + ew / 2f, cy);
            resetRect.set(exitChip.left - bw - dp(8) * u, cy - eh,
                    exitChip.left - dp(8) * u, cy);
        }
    }

    // ---------------- 绘制 ----------------

    @Override
    public void draw(Canvas c) {
        drawBase(c);
        layoutBoard();

        if (!full) drawStatus(c);
        drawBoard(c);
        drawResult(c);
        drawZoomChip(c);
        if (full) drawFullChrome(c);

        if (!full) {
            drawScrollBar(c);
            layoutHeader(c);
            drawBack(c);
        }
        if (cfgOpen) drawPanel(c);
    }

    private void drawStatus(Canvas c) {
        float u = ui();
        T.pill(c, barRect, 0xCC1C1C20);

        float ts = dp(12.5f) * u;
        float base = T.baseline(barRect, ts);

        // 左：剩余雷数（点这里开自定义面板）
        float ix = levelRect.left + dp(10) * u;
        drawMineIcon(c, ix + ts * 0.34f, barRect.centerY(), ts * 0.78f, 0xFFF28B82);
        T.text(c, "" + m.remainMines(), ix + ts * 0.86f, base, ts, 0xFFF2B8B5, true, Paint.Align.LEFT);
        float tw = T.textWidth("" + m.remainMines(), ts, true);
        T.text(c, "▾", ix + ts * 0.86f + tw + dp(3) * u, base, ts * 0.82f,
                levelDown ? T.ACCENT : 0x99F2B8B5, false, Paint.Align.LEFT);

        // 中：计时
        String t = time(elapsed());
        T.text(c, t, timeRect.centerX(), base, ts,
                m.over() ? T.DIM : T.TEXT, true, Paint.Align.CENTER);

        // 中右：全屏
        T.text(c, "全屏", fullRect.centerX(), base, ts, fullDown ? T.ACCENT : T.SUB, false,
                Paint.Align.CENTER);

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
        int sv = c.save();
        c.clipRect(view.left, view.top, view.right, view.bottom);
        vp.apply(c);

        RectF frame = new RectF(boardX, boardY, boardX + boardW, boardY + boardH);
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
        c.restoreToCount(sv);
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
        float w = Math.min(view.width() - dp(12) * u,
                Math.max(dp(130) * u, T.textWidth(msg, ts, true) + dp(40) * u));
        float h = dp(40) * u;
        float ccx = boardX + boardW / 2f, ccy = boardY + boardH / 2f;
        RectF box = new RectF(ccx - w / 2f, ccy - h / 2f, ccx + w / 2f, ccy + h / 2f);
        T.pill(c, box, m.win ? 0xF02A4A34 : 0xF05A2428);
        T.text(c, msg, box.centerX(), T.baseline(box, ts), ts,
                m.win ? 0xFFA8E6B8 : 0xFFFFB3B0, true, Paint.Align.CENTER);
        if (m.win) {
            float ss = dp(10.5f) * u;
            T.text(c, "点「重开」再来一局", box.centerX(), box.bottom + ss * 1.9f, ss,
                    0xFFA8E6B8, false, Paint.Align.CENTER);
        }
    }

    private void drawZoomChip(Canvas c) {
        if (!vp.zoomed()) return;
        float u = ui();
        float cs = dp(11) * u;
        T.pill(c, zoomChip, 0xB31C1C20);
        String zt = String.format(java.util.Locale.US, "%.1f×", vp.s);
        float x = zoomChip.left + dp(9) * u;
        T.text(c, zt, x, T.baseline(zoomChip, cs), cs, 0xFFE8E8EE, true, Paint.Align.LEFT);
        T.text(c, "还原", zoomChip.right - dp(8) * u, T.baseline(zoomChip, cs), cs * 0.92f,
                T.ACCENT, false, Paint.Align.RIGHT);
    }

    private void drawFullChrome(Canvas c) {
        float u = ui();
        float ts = dp(11.5f) * u;
        T.pill(c, resetRect, 0xB31C1C20);
        T.text(c, "重开", resetRect.centerX(), T.baseline(resetRect, ts), ts,
                resetDown ? T.ACCENT : 0xFFB9B9C2, false, Paint.Align.CENTER);
        T.pill(c, exitChip, 0xB31C1C20);
        T.text(c, "退出全屏", exitChip.centerX(), T.baseline(exitChip, ts), ts,
                0xFFB9B9C2, false, Paint.Align.CENTER);
    }

    // ---------------- 自定义面板 ----------------

    private void openConfig() {
        cfRows = m.rows;
        cfCols = m.cols;
        cfMines = m.mines;
        cfgOpen = true;
        pressR = pressC = -1;
        invalidate();
    }

    private int maxMines() {
        return Math.max(1, cfRows * cfCols - 1);
    }

    private void fixMines() {
        cfMines = Math.max(1, Math.min(maxMines(), cfMines));
    }

    private void layoutPanel() {
        float u = ui();
        float pw = Math.min(contentW, Math.min(W(), H()) * 0.84f);
        float rh = dp(30) * u;
        float ph = dp(16) * u + dp(20) * u + 3 * rh + dp(8) * u
                + dp(26) * u + dp(10) * u + dp(34) * u + dp(14) * u;
        float cx = W() / 2f, cy = H() / 2f;
        cfgBox.set(cx - pw / 2f, cy - ph / 2f, cx + pw / 2f, cy + ph / 2f);

        float left = cfgBox.left + dp(14) * u;
        float right = cfgBox.right - dp(14) * u;
        float y = cfgBox.top + dp(16) * u + dp(20) * u;

        float cw = dp(24) * u;
        for (int i = 0; i < 3; i++) {
            float ry = y + i * rh;
            cfgPlus[i].set(right - cw, ry + (rh - cw) / 2f, right, ry + (rh + cw) / 2f);
            cfgMinus[i].set(right - cw - dp(46) * u - cw, ry + (rh - cw) / 2f,
                    right - cw - dp(46) * u, ry + (rh + cw) / 2f);
        }

        float py = y + 3 * rh + dp(8) * u;
        float gap = dp(6) * u;
        float chipW = (right - left - gap * 3) / 4f;
        for (int i = 0; i < 4; i++) {
            float x = left + i * (chipW + gap);
            cfgPreset[i].set(x, py, x + chipW, py + dp(26) * u);
        }

        float by = cfgBox.bottom - dp(14) * u - dp(34) * u;
        float bw = (right - left - dp(10) * u) / 2f;
        cfgCancel.set(left, by, left + bw, by + dp(34) * u);
        cfgOk.set(left + bw + dp(10) * u, by, right, by + dp(34) * u);
    }

    private void drawPanel(Canvas c) {
        layoutPanel();
        float u = ui();
        c.drawColor(0xCC000000);

        T.roundRect(c, cfgBox, dp(18) * u, 0xF217171B);

        float ts = dp(13) * u;
        T.text(c, "自定义盘面", cfgBox.centerX(), cfgBox.top + dp(16) * u + ts, ts,
                0xFFEDEDF2, true, Paint.Align.CENTER);

        float label = dp(12) * u;
        float val = dp(14) * u;
        String[] names = {"列", "行", "雷"};
        int[] values = {cfCols, cfRows, cfMines};
        for (int i = 0; i < 3; i++) {
            RectF mb = cfgMinus[i], pb = cfgPlus[i];
            float cy = mb.centerY();
            T.text(c, names[i], cfgBox.left + dp(14) * u, cy + label * 0.36f, label, T.SUB,
                    false, Paint.Align.LEFT);

            T.circle(c, mb.centerX(), mb.centerY(), mb.width() / 2f, 0xFF2A2A31);
            T.text(c, "−", mb.centerX(), mb.centerY() + label * 0.38f, label * 1.15f,
                    0xFFDDDDE2, false, Paint.Align.CENTER);

            T.circle(c, pb.centerX(), pb.centerY(), pb.width() / 2f, 0xFF2A2A31);
            T.text(c, "+", pb.centerX(), pb.centerY() + label * 0.38f, label * 1.15f,
                    0xFFDDDDE2, false, Paint.Align.CENTER);

            T.text(c, "" + values[i], pb.centerX() - pb.width() / 2f - dp(24) * u,
                    cy + val * 0.36f, val, T.TEXT, true, Paint.Align.RIGHT);
        }

        // 预设
        float cs = dp(10.5f) * u;
        for (int i = 0; i < 4; i++) {
            RectF r = cfgPreset[i];
            boolean sel = cfRows == PRESET[i][0] && cfCols == PRESET[i][1]
                    && cfMines == PRESET[i][2];
            T.pill(c, r, sel ? 0x33F28B82 : 0xFF23232A);
            T.text(c, PRESET[i][0] + "×" + PRESET[i][1], r.centerX(),
                    T.baseline(r, cs), cs, sel ? 0xFFF2B8B5 : 0xFFC9C9D2, false,
                    Paint.Align.CENTER);
        }

        float bs = dp(12.5f) * u;
        T.pill(c, cfgCancel, 0xFF23232A);
        T.text(c, "取消", cfgCancel.centerX(), T.baseline(cfgCancel, bs), bs, 0xFFC9C9D2,
                false, Paint.Align.CENTER);
        T.pill(c, cfgOk, T.ACCENT_BG);
        T.text(c, "开始", cfgOk.centerX(), T.baseline(cfgOk, bs), bs, T.ACCENT, true,
                Paint.Align.CENTER);

        // 雷数上限提示
        if (cfMines >= maxMines() - 8) {
            float ss = dp(9.5f) * u;
            T.text(c, "雷太多了，第一下可能无处可落", cfgBox.centerX(),
                    cfgPreset[0].bottom + dp(8) * u, ss, T.DIM, false, Paint.Align.CENTER);
        }
    }

    private boolean panelTouch(int action, float x, float y) {
        if (action == 0) {
            return true;
        }
        if (action != 2) return true;
        for (int i = 0; i < 3; i++) {
            if (cfgMinus[i].contains(x, y)) {
                if (i == 0) cfCols = Math.max(MIN_DIM, cfCols - 1);
                if (i == 1) cfRows = Math.max(MIN_DIM, cfRows - 1);
                if (i == 2) cfMines = Math.max(1, cfMines - (cfMines > 40 ? 5 : 1));
                fixMines();
                Sfx.tap();
                invalidate();
                return true;
            }
            if (cfgPlus[i].contains(x, y)) {
                if (i == 0) cfCols = Math.min(MAX_DIM, cfCols + 1);
                if (i == 1) cfRows = Math.min(MAX_DIM, cfRows + 1);
                if (i == 2) cfMines = Math.min(maxMines(), cfMines + (cfMines >= 40 ? 5 : 1));
                fixMines();
                Sfx.tap();
                invalidate();
                return true;
            }
        }
        for (int i = 0; i < 4; i++) {
            if (cfgPreset[i].contains(x, y)) {
                cfRows = PRESET[i][0];
                cfCols = PRESET[i][1];
                cfMines = PRESET[i][2];
                Sfx.tap();
                invalidate();
                return true;
            }
        }
        if (cfgCancel.contains(x, y)) {
            cfgOpen = false;
            invalidate();
            return true;
        }
        if (cfgOk.contains(x, y)) {
            Settings.mineCustom = !(cfRows == cfCols && cfCols == LEVEL_N[level]
                    && cfMines == LEVEL_M[level]);
            Settings.mineRows = cfRows;
            Settings.mineCols = cfCols;
            Settings.mineMines = cfMines;
            Settings.save();
            cfgOpen = false;
            vp.reset();
            newGame();
            Sfx.tap();
            invalidate();
            return true;
        }
        // 点面板外面也关掉，免得挡住棋盘
        if (!cfgBox.contains(x, y)) cfgOpen = false;
        invalidate();
        return true;
    }

    // ---------------- 更新 ----------------

    @Override
    public void update() {
        super.update();
        vp.tick();
        nowMs = android.os.SystemClock.uptimeMillis();
        // 长按 350ms 就把旗插上，不必等抬手——手表上等抬手太难受
        if (pressR >= 0 && !longDone && !m.over() && !moved && !panning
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

    // ---------------- 触摸 ----------------

    private int cellAt(float x, float y) {
        if (cell <= 0) return -1;
        float bx = vp.mapX(x), by = vp.mapY(y);
        if (bx < boardX || by < boardY || bx >= boardX + boardW || by >= boardY + boardH) {
            return -1;
        }
        int col = (int) ((bx - boardX) / cell);
        int r = (int) ((by - boardY) / cell);
        if (!m.inside(r, col)) return -1;
        return r * m.cols + col;
    }

    @Override
    public boolean onTouch(int action, float x, float y) {
        if (cfgOpen) return panelTouch(action, x, y);

        if (action == 0) {
            downX = x;
            downY = y;
            moved = false;
            panning = false;
            pressR = pressC = -1;
            panX0 = x;
            panY0 = y;
            startTx = vp.tx;
            startTy = vp.ty;

            if (vp.zoomed() && zoomChip.contains(x, y)) {
                vp.reset();
                Sfx.tap();
                invalidate();
                return true;
            }
            resetDown = resetRect.contains(x, y);
            fullDown = fullRect.contains(x, y);
            levelDown = levelRect.contains(x, y);
            if (resetDown || fullDown || levelDown) {
                invalidate();
                return true;
            }
            backDown = !full && hitBack(x, y);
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
            float dx = x - panX0, dy = y - panY0;
            boolean over = Math.abs(dx) > dp(5) || Math.abs(dy) > dp(5);
            if (over && !panning) {
                panning = true;
                pressR = pressC = -1;
                longDone = true;      // 拖动中不再触发长按
                invalidate();
            }
            if (panning && vp.zoomed()) {
                vp.tx = startTx + dx;
                vp.ty = startTy + dy;
                vp.clamp(boardW / 2f, boardH / 2f, view.left, view.top, view.right, view.bottom);
                invalidate();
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
            if (fullDown) {
                fullDown = false;
                if (fullRect.contains(x, y)) {
                    setFull(true);
                    return true;
                }
            }
            if (levelDown) {
                levelDown = false;
                if (levelRect.contains(x, y)) {
                    openConfig();
                    Sfx.tap();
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
            if (full && exitChip.contains(x, y)) {
                setFull(false);
                return true;
            }
            if (pressR >= 0 && !panning) {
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
                            int best = Store.getInt(bestKey(), 0);
                            if (best <= 0 || ms < best) {
                                Store.setInt(bestKey(), ms);
                                app.toast("新纪录 " + time(ms));
                            }
                            subtitle = desc() + " · " + bestText();
                        } else {
                            Sfx.tap();
                        }
                    }
                }
                pressR = pressC = -1;
                invalidate();
            }
            panning = false;
            pressR = pressC = -1;
            dragging = false;
            if (Math.abs(velocity) < 0.8f) velocity = 0;
            return true;
        }

        if (action == 3) {
            pressR = pressC = -1;
            resetDown = fullDown = levelDown = false;
            backDown = false;
            panning = false;
            invalidate();
        }
        return true;
    }

    private void setFull(boolean on) {
        full = on;
        vp.reset();
        pressR = pressC = -1;
        fullDown = false;
        Sfx.tap();
        invalidate();
    }

    @Override
    public boolean onBack() {
        if (cfgOpen) {
            cfgOpen = false;
            invalidate();
            return true;
        }
        if (full) {
            setFull(false);
            return true;
        }
        return super.onBack();
    }

    // ---------------- 缩放 ----------------

    @Override
    public boolean onPinchStart(float fx, float fy, float span) {
        pressR = pressC = -1;
        longDone = true;
        return vp.pinchStart(span, fx, fy);
    }

    @Override
    public void onPinch(float span, float fx, float fy) {
        vp.pinch(span, fx, fy);
        vp.clamp(boardW / 2f, boardH / 2f, view.left, view.top, view.right, view.bottom);
        invalidate();
    }

    @Override
    public void onPinchEnd() {
        vp.pinchEnd();
        invalidate();
    }

    /** 表冠：这一页没有纵向列表，改成缩放。 */
    @Override
    public void onCrown(float notches) {
        if (cfgOpen) return;
        float f = (float) Math.pow(crownReverse(), notches);
        vp.zoomBy(f, view.centerX(), view.centerY());
        invalidate();
    }

    private float crownReverse() {
        return Settings.crownReverse ? 1f / 1.16f : 1.16f;
    }

    private static String time(long ms) {
        long s = Math.max(0, ms / 1000);
        return String.format(java.util.Locale.US, "%02d:%02d", s / 60, s % 60);
    }
}
