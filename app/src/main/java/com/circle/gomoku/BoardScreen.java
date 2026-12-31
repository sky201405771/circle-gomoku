package com.circle.gomoku;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 棋类对局页：五子棋 / 围棋 / 象棋 / 井字棋。 */
public class BoardScreen extends Screen {

    public final String gid;
    public final String mode;          // ai / pvp
    public final Board board;
    public final int humanColor;

    public boolean hosted = false;
    public boolean thinking = false;
    public boolean recorded = false;
    public boolean showResult = false;
    public int session = 0;

    public long t0 = System.currentTimeMillis();
    public long tEnd = 0;

    public int hintX = -1, hintY = -1;
    public long hintAt = 0;

    public int deltaPts = 0;
    public String endTitle = "";
    public String endSub = "";

    private final Handler H = new Handler(Looper.getMainLooper());
    private static final ExecutorService AI_POOL = Executors.newSingleThreadExecutor();

    private final Runnable aiRunnable = this::aiStep;
    private final ArrayList<Btn> ctl = new ArrayList<>();
    private final RectF boardRect = new RectF();
    private final RectF backRect = new RectF();
    private final RectF zoomRect = new RectF();
    private final RectF passRect = new RectF();

    // ---- 陀螺仪手势 ----
    private final RectF gestureRect = new RectF();
    private final Gesture gs = new Gesture();
    private static final Paint AIM_P = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final android.graphics.Path VIEW_PATH = new android.graphics.Path();
    private Tilt tilt;
    private boolean gestureOn = false;
    private int armX = -1, armY = -1;
    private long armAt = 0;
    private float zoomBeforeGesture = 1f;
    private int gsX = -1, gsY = -1;   // 手势光标所在格
    // 位置映射的原点格：手腕回正时光标回到这里。顶到棋盘边缘时会被"吃掉"超程。
    private int baseX = -1, baseY = -1;

    // 棋盘视图：缩放与平移
    private float zoom = 1f, panX = 0, panY = 0;
    private boolean panning = false, moved = false;
    private float downX, downY, lastX, lastY;
    private int pressKind = 0;            // 1 返回 2 缩放 3 控制栏 4 棋盘
    public int pendingX = -1, pendingY = -1;
    public long pendingAt = 0;
    private final RectF overlayA = new RectF(), overlayB = new RectF();

    // ---- 长按缩放键弹出的缩放面板 ----
    private boolean zoomPanel = false;
    private final RectF zpPanel = new RectF();
    private final RectF zpBack = new RectF();
    private final RectF zpTrack = new RectF();
    private boolean zpDrag = false;
    private int zpPress = 0;
    private long zoomDownAt = 0;
    private final Runnable zoomLongRun = new Runnable() {
        @Override
        public void run() {
            if (zoomDownAt != 0) openZoomPanel();
        }
    };

    // 双指捏合缩放
    private boolean pinching = false;
    private float pinchSpan0, pinchZoom0, pinchPanX0, pinchPanY0, pinchFx0, pinchFy0;

    public BoardScreen(RootView app, String gid, String mode) {
        super(app);
        this.gid = gid;
        this.mode = mode;
        this.title = Games.name(gid);
        this.subtitle = "";
        this.showBack = false;
        this.board = createBoard(gid);
        this.humanColor = Games.XIANGQI.equals(gid) || Games.TTT.equals(gid)
                ? 1 : Settings.humanColor;
        if ("ai".equals(mode) && board.turn != humanColor) {
            scheduleAI(520);
        }
    }

    private Board createBoard(String gid) {
        switch (gid) {
            case Games.GO:
                return new GoBoard(Settings.goBoardN);
            case Games.XIANGQI:
                return new XqBoard();
            case Games.TTT:
                return new TttBoard();
            default:
                return new GomokuBoard(Settings.boardN);
        }
    }

    public boolean isAiGame() {
        return "ai".equals(mode);
    }

    private int aiLevel() {
        return Settings.level(Settings.diffOf(gid));
    }

    private int hostLevel() {
        return Settings.level(Settings.hostDiff);
    }

    // ---------------- 布局 ----------------

    private float topH() {
        return timeH() + Math.min(dp(70) * ui(), H() * 0.145f);
    }

    /** 标题行中心。 */
    private float topRowY() {
        return timeH() + (topH() - timeH()) * 0.52f;
    }

    private float bottomH() {
        return Math.min(dp(74) * ui(), H() * 0.155f);
    }

    private float ctlH() {
        return Math.min(dp(44) * ui(), H() * 0.095f);
    }

    private float layW = -1, layH = -1, layUi = -1;

    private void layout() {
        computeContent();
        if (layW == W() && layH == H() && layUi == ui() && !ctl.isEmpty()) return;
        layW = W();
        layH = H();
        layUi = ui();
        float top = topH();
        float avail = H() - top - bottomH();
        float side = Math.min(W() - dp(24) * ui(), avail);
        if (roundLayout()) {
            // 圆屏：棋盘整个收进圆内，四角不被弧切掉（直径的 0.72 ≈ 内接正方形）
            side = Math.min(side, Math.min(W(), H()) * 0.72f);
        }
        if (side < dp(120)) side = Math.min(W() - dp(8), avail);
        float cx = W() / 2f;
        float cy = top + avail / 2f;
        boardRect.set(cx - side / 2f, cy - side / 2f, cx + side / 2f, cy + side / 2f);

        float r = dp(17) * ui();
        float rowY = topRowY();
        float right = W() - dp(16) * ui();
        if (roundLayout()) {
            // 右上角在圆外，向圆心收一点
            right = Math.min(right, W() / 2f + circleHalfWidth(rowY) - dp(6) * ui());
        }
        zoomRect.set(right - r * 2, rowY - r, right, rowY + r);
        if (roundLayout()) {
            // 圆屏：手掌键放到标题行左端，别压在棋盘上
            float gr = dp(13) * ui();
            float left = W() / 2f - circleHalfWidth(rowY) + dp(8) * ui();
            gestureRect.set(left, rowY - gr, left + gr * 2, rowY + gr);
        } else {
            float gGap = dp(7) * ui();
            gestureRect.set(zoomRect.left - gGap - r * 2, rowY - r, zoomRect.left - gGap, rowY + r);
        }

        buildCtl();
    }

    private void buildCtl() {
        ctl.clear();
        float gap = dp(7) * ui();
        boolean isGo = Games.GO.equals(gid);
        int n = isGo ? 5 : 4;
        float h = ctlH();
        // 圆屏底部弧收得急，整行往上挪一点换取更宽的弦
        float y = H() - bottomH() + (bottomH() - h) / 2f - (roundLayout() ? dp(7) * ui() : 0f);
        float rowW = rowWidthAt(y + h / 2f, contentW);
        float x = (W() - rowW) / 2f;
        float right = x + rowW;
        // 返回键放最下面这一行的最左端，方形图标键
        backRect.set(x, y, x + h, y + h);
        x += h + gap;
        float w = Math.max(dp(30) * ui(), (right - x - gap * (n - 1)) / n);
        ctl.add(new Btn("悔棋", 0, this::undo));
        if (isGo) ctl.add(new Btn("数子", 0, this::pass));
        ctl.add(new Btn("提示", 0, this::hint));
        ctl.add(new Btn("托管", 0, this::toggleHost));
        ctl.add(new Btn("重开", 0, this::reset));
        for (Btn b : ctl) {
            b.small = true;
            b.rect.set(x, y, x + w, y + h);
            x += w + gap;
        }
    }


    // ---------------- 状态 ----------------

    public boolean humanTurn() {
        if (board.over) return false;
        if (!isAiGame()) return true;
        if (hosted) return false;
        return board.turn == humanColor;
    }

    public String statusText() {
        if (pendingX >= 0 && pendingY >= 0) {
            if (System.currentTimeMillis() - pendingAt < 4000) return "再点一次确认落子";
            pendingX = pendingY = -1;
        }
        if (board.over) return board.result.length() > 0 ? board.result : "对局结束";
        if (thinking) return "AI 思考中…";
        if (hosted) return "托管中 · " + board.sideName(board.turn);
        String extra = "";
        if (board instanceof GoBoard) {
            GoBoard gb = (GoBoard) board;
            extra = " · 提子 " + gb.capBlack + ":" + gb.capWhite;
        }
        if (!isAiGame()) return board.sideName(board.turn) + "行棋" + extra;
        if (board.turn == humanColor) return "你的回合 · " + board.sideName(board.turn) + extra;
        return "AI 回合 · " + board.sideName(board.turn) + extra;
    }

    public String timeText() {
        long end = tEnd > 0 ? tEnd : System.currentTimeMillis();
        long s = Math.max(0, (end - t0) / 1000);
        return String.format("%02d:%02d", s / 60, s % 60);
    }

    // ---------------- 流程 ----------------

    public void afterMove() {
        invalidate();
        saveLive();
        if (board.over) {
            endGame();
            return;
        }
        if (isAiGame() && (board.turn != humanColor || hosted)) {
            scheduleAI(hosted ? Settings.hostDelay() : 220);
        }
    }

    public void scheduleAI(long delay) {
        H.removeCallbacks(aiRunnable);
        H.postDelayed(aiRunnable, delay);
    }

    public void aiStep() {
        if (board.over || thinking) return;
        if (!isAiGame()) return;
        if (!(board.turn != humanColor || hosted)) return;
        thinking = true;
        final int sess = session;
        final Board copy = board.duplicate();
        final int color = board.turn;
        final int level = hosted ? hostLevel() : aiLevel();
        AI_POOL.execute(() -> {
            int[] mv = null;
            try {
                mv = copy.think(level, color);
            } catch (Throwable ignored) {
            }
            final int[] fmv = mv;
            H.post(() -> {
                thinking = false;
                if (sess != session || board.over) {
                    invalidate();
                    return;
                }
                if (fmv == null) {
                    if (board instanceof GoBoard) {
                        ((GoBoard) board).pass();
                        afterMove();
                    } else {
                        invalidate();
                    }
                    return;
                }
                board.apply(fmv, false);
                afterMove();
            });
        });
        invalidate();
    }

    public void endGame() {
        tEnd = System.currentTimeMillis();
        H.removeCallbacks(aiRunnable);
        showResult = true;
        endTitle = "";
        endSub = "";
        if (isAiGame()) {
            int res = board.winner == 0 ? 0 : (board.winner == humanColor ? 1 : -1);
            if (!recorded) {
                recorded = true;
                int before = Stats.pts();
                Stats.record(gid, res, Settings.diffOf(gid));
                deltaPts = Stats.pts() - before;
            }
            if (res > 0) {
                endTitle = "你赢了";
                Sfx.win();
            } else if (res < 0) {
                endTitle = "AI 获胜";
                Sfx.lose();
            } else {
                endTitle = "平局";
            }
            endSub = board.result + (deltaPts != 0 ? "   " + (deltaPts > 0 ? "+" : "") + deltaPts + " 分" : "");
        } else {
            if (board.winner != 0) endTitle = board.sideName(board.winner) + "胜";
            else endTitle = "平局";
            endSub = board.result;
        }
        Store.remove("live." + gid);
        invalidate();
    }

    public void saveLive() {
        if (board.over) {
            Store.remove("live." + gid);
            return;
        }
        if (board.history.isEmpty()) return;
        Store.setStr("live." + gid, board.dump());
    }

    public boolean restore(String s) {
        boolean ok = board.load(s);
        if (ok) {
            t0 = System.currentTimeMillis();
            recorded = false;
        }
        return ok;
    }

    public void undo() {
        if (thinking) {
            app.toast("AI 思考中，请稍候");
            return;
        }
        if (board.history.isEmpty()) {
            app.toast("没有可悔的棋");
            return;
        }
        session++;
        H.removeCallbacks(aiRunnable);
        board.undo();
        if (isAiGame() && !hosted) {
            while (board.turn != humanColor && !board.history.isEmpty()) board.undo();
        }
        showResult = false;
        recorded = false;
        tEnd = 0;
        hintX = hintY = -1;
        saveLive();
        invalidate();
        Sfx.tap();
    }

    public void hint() {
        if (thinking) return;
        if (board.over) return;
        if (!humanTurn()) {
            app.toast("等你的回合再用提示");
            return;
        }
        thinking = true;
        final int sess = session;
        final Board copy = board.duplicate();
        final int color = board.turn;
        AI_POOL.execute(() -> {
            int[] mv = null;
            try {
                mv = copy.think(Math.max(2, aiLevel()), color);
            } catch (Throwable ignored) {
            }
            final int[] fmv = mv;
            H.post(() -> {
                thinking = false;
                if (sess != session || fmv == null) {
                    invalidate();
                    return;
                }
                if (fmv.length >= 2) {
                    hintX = fmv[0];
                    hintY = fmv[1];
                    if (fmv.length == 4) {
                        hintX = fmv[2];
                        hintY = fmv[3];
                        if (board instanceof XqBoard) {
                            XqBoard xq = (XqBoard) board;
                            xq.selX = fmv[0];
                            xq.selY = fmv[1];
                            xq.selMoves.clear();
                            xq.selMoves.add(fmv);
                        }
                    }
                    hintAt = System.currentTimeMillis();
                    Sfx.tap();
                }
                invalidate();
            });
        });
        invalidate();
    }

    public void pass() {
        if (!(board instanceof GoBoard) || board.over || thinking) return;
        session++;
        H.removeCallbacks(aiRunnable);
        ((GoBoard) board).finishNow();
        afterMove();
    }

    public void toggleHost() {
        if (!isAiGame()) {
            app.toast("双人对战不支持托管");
            return;
        }
        hosted = !hosted;
        Sfx.tap();
        if (hosted) scheduleAI(240);
        else H.removeCallbacks(aiRunnable);
        invalidate();
    }

    /** 结果弹层里的「再来一局」：跳过二次确认直接开新局。 */
    public void restartNow() {
        showResult = false;
        doReset();
    }

    public void reset() {
        if (confirmTwice("reset")) doReset();
        else app.toast("再点一次以重开");
    }

    private void doReset() {
        {
            session++;
            H.removeCallbacks(aiRunnable);
            thinking = false;
            board.resetGame();
            recorded = false;
            showResult = false;
            hintX = hintY = -1;
            hosted = false;
            zoom = 1f;
            panX = panY = 0;
            pendingX = pendingY = -1;
            t0 = System.currentTimeMillis();
            tEnd = 0;
            Store.remove("live." + gid);
            if (isAiGame() && board.turn != humanColor) scheduleAI(500);
            Sfx.tap();
            invalidate();
        }
    }

    /** 结果弹层里的「返回」。 */
    public void leave() {
        app.pop();
    }

    @Override
    protected void invalidate() {
        super.invalidate();
        app.notifyUi();
    }

    // ---------------- 交互 ----------------

    @Override
    public boolean onBack() {
        if (zoomPanel) {
            closeZoomPanel();
            return true;
        }
        if (showResult) {
            app.pop();
            return true;
        }
        saveLive();
        return false;
    }

    @Override
    public boolean onTouch(int action, float x, float y) {
        layout();
        if (zoomPanel) return zoomPanelTouch(action, x, y);
        float zx = boardRect.centerX() + panX;
        float zy = boardRect.centerY() + panY;

        if (action == 0) { // down
            downX = lastX = x;
            downY = lastY = y;
            moved = false;
            panning = false;
            pressed = null;
            pressKind = 0;
            if (showResult) {
                if (overlayA.contains(x, y)) {
                    showResult = false;
                    reset();
                } else if (overlayB.contains(x, y)) {
                    app.pop();
                }
                return true;
            }
            if (backRect.contains(x, y)) {
                pressKind = 1;
                pressed = new Btn("", 0, null);
                pressed.rect.set(backRect);
                return true;
            }
            if (zoomRect.contains(x, y)) {
                pressKind = 2;
                pressed = new Btn("", 0, null);
                pressed.rect.set(zoomRect);
                zoomDownAt = android.os.SystemClock.uptimeMillis();
                H.postDelayed(zoomLongRun, 460);
                return true;
            }
            if (gestureRect.contains(x, y)) {
                pressKind = 5;
                pressed = new Btn("", 0, null);
                pressed.rect.set(gestureRect);
                return true;
            }
            for (Btn b : ctl) {
                if (b.rect.contains(x, y)) {
                    pressKind = 3;
                    pressed = b;
                    return true;
                }
            }
            pressKind = 4;
            return true;
        }

        if (action == 1) { // move
            if (showResult) return true;
            if (pressKind == 2) {
                // 手指挪开就取消长按，避免滑一下也被当成开面板
                if (Math.abs(x - downX) > dp(7) || Math.abs(y - downY) > dp(7)) {
                    H.removeCallbacks(zoomLongRun);
                    zoomDownAt = 0;
                }
                return true;
            }
            if (pressKind == 4) {
                float dx = x - lastX, dy = y - lastY;
                if (!panning && zoom > 1.02f
                        && (Math.abs(x - downX) > dp(7) || Math.abs(y - downY) > dp(7))) {
                    panning = true;
                }
                if (panning) {
                    panX += dx;
                    panY += dy;
                    clampPan();
                }
            }
            lastX = x;
            lastY = y;
            return true;
        }

        if (action == 3) { // cancel
            H.removeCallbacks(zoomLongRun);
            zoomDownAt = 0;
            pressed = null;
            pressKind = 0;
            panning = false;
            return true;
        }

        // up
        if (showResult) return true;
        if (panning) {
            panning = false;
            pressKind = 0;
            pressed = null;
            return true;
        }

        int kind = pressKind;
        Btn b = pressed;
        pressed = null;
        pressKind = 0;

        if (kind == 1) {
            saveLive();
            app.pop();
            return true;
        }
        if (kind == 2) {
            H.removeCallbacks(zoomLongRun);
            if (zoomDownAt == 0) return true;   // 已经被长按面板消费掉
            zoomDownAt = 0;
            cycleZoom();
            return true;
        }
        if (kind == 5) {
            setGesture(!gestureOn);
            return true;
        }
        if (kind == 3 && b != null) {
            if (b.rect.contains(x, y)) b.action.run();
            return true;
        }
        if (kind != 4) return true;

        if (board.over || thinking || !humanTurn()) return true;

        float bx = (x - zx) / zoom + boardRect.centerX();
        float by = (y - zy) / zoom + boardRect.centerY();
        if (!boardRect.contains(bx, by)) return true;
        int[] g = board.gridOf(boardRect, bx, by);
        if (g == null) return true;
        tapCell(g[0], g[1]);
        return true;
    }

    /** 落子前的二次确认：同一格 4 秒内点两次才落下。 */
    public void tapCell(int gx, int gy) {
        // 手势开着时手指点了棋盘：光标也跟着挪过去，之后手腕倾斜以这一格为原点
        if (gestureOn) {
            gsX = gx;
            gsY = gy;
            baseX = gx;
            baseY = gy;
            armX = armY = -1;
            gs.reset();
        }
        if (Settings.confirmMove) {
            long now = System.currentTimeMillis();
            boolean same = pendingX == gx && pendingY == gy && now - pendingAt < 4000;
            if (!same) {
                pendingX = gx;
                pendingY = gy;
                pendingAt = now;
                Sfx.tap();
                invalidate();
                return;
            }
        }
        pendingX = pendingY = -1;
        if (board.tap(gx, gy)) {
            hintX = hintY = -1;
            session++;
            afterMove();
        }
        invalidate();
    }

    private void cycleZoom() {
        if (zoom < 1.2f) zoom = 1.4f;
        else if (zoom < 1.6f) zoom = 1.9f;
        else if (zoom < 2.2f) zoom = 2.5f;
        else {
            zoom = 1f;
            panX = panY = 0;
        }
        Sfx.tap();
        invalidate();
    }

    // ---------------- 长按缩放键：自由缩放面板 ----------------

    // ---------------- 双指捏合缩放 ----------------

    @Override
    public boolean onPinchStart(float fx, float fy, float span) {
        // 面板开着时双指归面板管，不抢
        if (zoomPanel) return false;
        // 掐掉单指留下的状态：按钮按下态、缩放键长按、拖拽
        H.removeCallbacks(zoomLongRun);
        zoomDownAt = 0;
        pressed = null;
        pressKind = 0;
        panning = false;
        if (showResult || span < 1f) return true;
        pinching = true;
        pinchSpan0 = span;
        pinchZoom0 = zoom;
        pinchPanX0 = panX;
        pinchPanY0 = panY;
        pinchFx0 = fx;
        pinchFy0 = fy;
        invalidate();
        return true;
    }

    @Override
    public void onPinch(float span, float fx, float fy) {
        if (!pinching || showResult) return;
        float z = pinchZoom0 * span / pinchSpan0;
        z = Math.max(1f, Math.min(2.6f, z));
        if (Math.abs(z - 1f) < 0.03f) z = 1f;
        // 锚定捏合起点：起点处盖住的棋盘点，缩放后仍留在同一屏幕位置
        float cx = boardRect.centerX(), cy = boardRect.centerY();
        float k = z / pinchZoom0;
        panX = fx - cx - (pinchFx0 - cx - pinchPanX0) * k;
        panY = fy - cy - (pinchFy0 - cy - pinchPanY0) * k;
        if (z == 1f) panX = panY = 0;
        zoom = z;
        clampPan();
        invalidate();
    }

    @Override
    public void onPinchEnd() {
        pinching = false;
        invalidate();
    }

    private void openZoomPanel() {
        if (zoomPanel) return;
        zoomPanel = true;
        zoomDownAt = 0;
        pressKind = 0;
        pressed = null;
        panning = false;
        zpDrag = false;
        zpPress = 0;
        layoutZoomPanel();
        Sfx.tap();
        invalidate();
    }

    private void closeZoomPanel() {
        zoomPanel = false;
        zpDrag = false;
        zpPress = 0;
        H.removeCallbacks(zoomLongRun);
        zoomDownAt = 0;
        Sfx.tap();
        invalidate();
    }

    private void layoutZoomPanel() {
        float ph = Math.min(H() * 0.34f, dp(168) * ui());
        float bottom = H() - dp(12) * ui();
        float w = Math.min(W() - dp(24) * ui(), dp(360) * ui());
        if (roundLayout()) w = Math.min(w, Math.min(W(), H()) * 0.84f);
        float left = (W() - w) / 2f;
        zpPanel.set(left, bottom - ph, left + w, bottom);

        float bs = dp(30) * ui();
        zpBack.set(zpPanel.right - dp(14) * ui() - bs, zpPanel.top + dp(12) * ui(),
                zpPanel.right - dp(14) * ui(), zpPanel.top + dp(12) * ui() + bs);

        float pad = dp(22) * ui();
        float ty = zpPanel.bottom - dp(34) * ui();
        zpTrack.set(zpPanel.left + pad, ty - dp(6) * ui(), zpPanel.right - pad, ty + dp(6) * ui());
    }

    private void setZoom(float z) {
        z = Math.max(1f, Math.min(2.6f, z));
        if (Math.abs(z - 1f) < 0.03f) {
            z = 1f;
            panX = panY = 0;
        }
        zoom = z;
        clampPan();
        invalidate();
    }

    private boolean zoomPanelTouch(int action, float x, float y) {
        layoutZoomPanel();
        if (action == 0) {
            if (zpBack.contains(x, y)) {
                zpPress = 1;
                invalidate();
                return true;
            }
            float padY = dp(18) * ui();
            if (x >= zpTrack.left - padY && x <= zpTrack.right + padY
                    && y >= zpTrack.top - padY && y <= zpTrack.bottom + padY) {
                zpDrag = true;
                zoomFromX(x);
                return true;
            }
            if (!zpPanel.contains(x, y)) closeZoomPanel();
            return true;
        }
        if (action == 1) {
            if (zpDrag) zoomFromX(x);
            return true;
        }
        if (action == 2) {
            if (zpPress == 1 && zpBack.contains(x, y)) {
                closeZoomPanel();
                return true;
            }
            zpPress = 0;
            zpDrag = false;
            invalidate();
            return true;
        }
        zpPress = 0;
        zpDrag = false;
        return true;
    }

    private void zoomFromX(float x) {
        float t = (x - zpTrack.left) / Math.max(1f, zpTrack.width());
        t = Math.max(0f, Math.min(1f, t));
        setZoom(1f + t * 1.6f);
    }

    private void drawZoomPanel(Canvas c) {
        layoutZoomPanel();
        // 轻罩一层，突出面板本身
        T.fill(c, new RectF(0, 0, W(), H()), 0x66000000);
        T.roundRect(c, zpPanel, dp(22) * ui(), 0xF71B1B1F);

        float ts = dp(14) * ui();
        T.text(c, "棋盘缩放", zpPanel.left + dp(20) * ui(), zpPanel.top + dp(28) * ui(),
                ts, T.TEXT, true, Paint.Align.LEFT);
        T.text(c, "表冠微调 · 拖动滑条", zpPanel.left + dp(20) * ui(),
                zpPanel.top + dp(45) * ui(), dp(10) * ui(), T.DIM, false, Paint.Align.LEFT);

        float vs = dp(26) * ui();
        String zt = String.format(java.util.Locale.US, "%.1f×", zoom);
        T.text(c, zt, zpPanel.centerX(), zpPanel.top + dp(92) * ui(), vs, T.ACCENT, true,
                Paint.Align.CENTER);

        float ty = zpTrack.centerY();
        T.roundRect(c, zpTrack, zpTrack.height() / 2f, 0xFF34343A);
        float t = (zoom - 1f) / 1.6f;
        t = Math.max(0f, Math.min(1f, t));
        float kx = zpTrack.left + zpTrack.width() * t;
        T.roundRect(c, new RectF(zpTrack.left, zpTrack.top, kx, zpTrack.bottom),
                zpTrack.height() / 2f, T.ACCENT);
        T.circle(c, kx, ty, dp(9) * ui(), 0xFFFFFFFF);
        T.circle(c, kx, ty, dp(6) * ui(), T.ACCENT);

        boolean bd = zpPress == 1;
        T.circle(c, zpBack.centerX(), zpBack.centerY(), zpBack.width() / 2f,
                bd ? 0x55FFFFFF : 0x33FFFFFF);
        T.icon(c, T.Icons.BACK, zpBack.centerX(), zpBack.centerY(),
                zpBack.width() * 0.46f, bd ? 0xFFFFFFFF : 0xFFE6E6E6);
    }

    private void clampPan() {
        float side = boardRect.width() * zoom;
        float maxX = Math.max(0, (side - boardRect.width()) / 2f);
        float maxY = Math.max(0, (side - boardRect.height()) / 2f);
        panX = Math.max(-maxX, Math.min(maxX, panX));
        panY = Math.max(-maxY, Math.min(maxY, panY));
    }

    @Override
    public void onCrown(float notches) {
        if (zoomPanel) {
            setZoom(zoom + notches * 0.05f);
            return;
        }
        float nz = zoom + notches * 0.09f;
        nz = Math.max(1f, Math.min(2.6f, nz));
        if (Math.abs(nz - 1f) < 0.05f) {
            panX = panY = 0;
            nz = 1f;
        }
        zoom = nz;
        clampPan();
        invalidate();
    }

    // ---------------- 陀螺仪手势 ----------------

    private void setGesture(boolean on) {
        Settings.gyroOn = on;
        Settings.save();
        if (on) startGesture(true);
        else stopGesture();
        Sfx.tap();
        invalidate();
    }

    private void startGesture(boolean announce) {
        if (tilt != null) return;
        if (W() <= 0 || H() <= 0) return;
        layout();
        Tilt t = new Tilt();
        boolean ok = t.start(app.getContext(), new Tilt.Listener() {
            @Override
            public void onTilt(float relRoll, float relPitch) {
                gs.setTilt(relRoll, relPitch);
                // 位置映射：偏移变了才动光标，手一停这里就一直是 false
                if (gs.update(android.os.SystemClock.uptimeMillis())) applyGestureCursor();
            }

            @Override
            public void onGrip(float strength) {
                if (gs.grip(strength, android.os.SystemClock.uptimeMillis())) handleGrip();
            }
        });
        if (!ok) {
            gestureOn = false;
            Settings.gyroOn = false;
            Settings.save();
            app.toast("此设备没有可用的姿态传感器");
            invalidate();
            return;
        }
        tilt = t;
        gestureOn = true;
        gs.setPointerSens(Settings.gyroPointer);
        gs.setGripSens(Settings.gyroGrip);
        // 每格几度随棋盘大小自适应：9 路 8.5°，19 路压到 5°，手腕 45° 内都够得到外圈
        gs.setSpan(board.cols, board.rows);
        // 再开手势时从上次的光标位置接着走（等价于"重新定心"），第一次开才落中心
        if (gsX < 0 || gsY < 0) {
            gsX = Math.max(0, Math.min(board.cols - 1, board.cols / 2));
            gsY = Math.max(0, Math.min(board.rows - 1, board.rows / 2));
        }
        gsX = Math.max(0, Math.min(board.cols - 1, gsX));
        gsY = Math.max(0, Math.min(board.rows - 1, gsY));
        baseX = gsX;
        baseY = gsY;
        armX = armY = -1;
        if (announce) {
            app.toast(t.sourceType == Tilt.SRC_ROT
                    ? "倾斜定点 · 握拳选中 · 再握确认"
                    : "改用" + t.source + " · 倾斜定点");
        }
        invalidate();
    }

    /**
     * 把「基准格 + 手腕偏移」换算成光标格。光标位置直接由姿态决定，所以
     * 手腕停住光标就定住，回正就回原位，不会顺着一侧一直滑。
     *
     * 顶到棋盘边缘时把超出的部分折进基准格（行程吃掉）：手继续歪着也只
     * 贴着边不动，往回一点立刻从边上退回来 —— 大棋盘靠这个走到角上。
     */
    private void applyGestureCursor() {
        if (!gestureOn || board == null) return;
        int nx = baseX + gs.dx;
        int ny = baseY + gs.dy;
        int cx = Math.max(0, Math.min(board.cols - 1, nx));
        int cy = Math.max(0, Math.min(board.rows - 1, ny));
        if (nx != cx || ny != cy) {
            baseX += cx - nx;
            baseY += cy - ny;
        }
        if (cx != gsX || cy != gsY) {
            gsX = cx;
            gsY = cy;
            invalidate();
        }
    }

    private void stopGesture() {
        if (tilt != null) {
            tilt.stop();
            tilt = null;
        }
        boolean was = gestureOn;
        gestureOn = false;
        armX = armY = -1;
        // 光标保留在原处：再开手势就从这儿起算，等于给大棋盘留了个重新定心的入口
        gs.reset();
        baseX = gsX;
        baseY = gsY;
        if (was) Sfx.tap();
        invalidate();
    }

    /** 一次有效握拳：只作用于手势光标所在的格（按钮仍由手指点）。 */
    private void handleGrip() {
        if (showResult || !gestureOn || gsX < 0) {
            Sfx.tap();
            return;
        }
        if (board.over || thinking || !humanTurn()) {
            Sfx.tap();
            return;
        }
        gripOnCell(gsX, gsY);
    }

    private void gripOnCell(int gx, int gy) {
        if (board instanceof XqBoard) {
            // 象棋本来就要先选子后走子，握拳直接映射成这两步
            XqBoard xq = (XqBoard) board;
            if (xq.selX < 0) {
                if (board.tap(gx, gy)) {
                    armX = gx;
                    armY = gy;
                    Sfx.tap();
                }
            } else if (board.tap(gx, gy)) {
                armX = armY = -1;
                session++;
                afterMove();
            } else {
                armX = gx;
                armY = gy;
            }
            invalidate();
            return;
        }
        if (armX == gx && armY == gy) {
            armX = armY = -1;
            pendingX = pendingY = -1;
            if (board.tap(gx, gy)) {
                hintX = hintY = -1;
                session++;
                afterMove();
            }
        } else {
            armX = gx;
            armY = gy;
            Sfx.tap();
        }
        invalidate();
    }

    // ---------------- 绘制 ----------------

    @Override
    public void draw(Canvas c) {
        if (Bg.has(true)) Bg.draw(c, true, W(), H());
        else c.drawColor(T.BG);
        layout();

        float r2 = zoomRect.width() / 2f;
        T.circle(c, zoomRect.centerX(), zoomRect.centerY(), r2, zoom > 1.02f ? T.ACCENT_BG : 0x33FFFFFF);
        String zt = zoom <= 1.02f ? "1×" : String.format(java.util.Locale.US, "%.1f×", zoom);
        T.text(c, zt, zoomRect.centerX(), T.baseline(zoomRect, dp(11) * ui()), dp(11) * ui(),
                zoom > 1.02f ? T.ACCENT : 0xFFE6E6E6, true, Paint.Align.CENTER);

        float ts = Math.min(dp(17) * ui(), H() * 0.040f);
        float row = topRowY();
        T.text(c, title, W() / 2f, row + ts * 0.34f, ts, T.TEXT, true, Paint.Align.CENTER);
        float ss = Math.min(dp(12.5f) * ui(), H() * 0.029f);
        String st = statusText();
        if (!board.over) st = st + " · " + timeText();
        st = T.ellipsize(st, ss, false, W() * 0.82f);
        T.text(c, st, W() / 2f, row + ts * 0.34f + ss * 1.75f, ss,
                board.over ? T.ACCENT : T.SUB, false, Paint.Align.CENTER);

        float zx = boardRect.centerX() + panX;
        float zy = boardRect.centerY() + panY;
        int sv = c.save();
        // 放大后棋盘只在自己的视口里显示，不糊到标题和按键上
        float viewRad = dp(16) * ui();
        T.splitPath(boardRect, viewRad, viewRad, VIEW_PATH);
        c.clipPath(VIEW_PATH);
        c.translate(zx, zy);
        c.scale(zoom, zoom);
        c.translate(-boardRect.centerX(), -boardRect.centerY());
        board.draw(c, boardRect, hintX, hintY);
        c.restoreToCount(sv);


        for (Btn b : ctl) {
            boolean on = "托管".equals(b.text) && hosted;
            boolean down = b == pressed;
            RectF r = b.rect;
            T.pill(c, r, on ? T.ACCENT_BG : (down ? T.CARD_DOWN : T.CARD_SOFT));
            float cfs = Math.min(dp(13) * ui(), r.width() * 0.42f / Math.max(0.8f, T.fontScale));
            T.text(c, T.ellipsize(b.text, cfs, on, r.width() - dp(4) * ui()),
                    r.centerX(), T.baseline(r, cfs), cfs,
                    on ? T.ACCENT : 0xFFDDDDE2, on, Paint.Align.CENTER);
        }

        // 返回键：最下方一行的左端，最后画，避免被棋盘盖住
        boolean bd = pressKind == 1 && pressed != null;
        T.circle(c, backRect.centerX(), backRect.centerY(), backRect.width() / 2f,
                bd ? 0x55FFFFFF : 0x33FFFFFF);
        T.icon(c, T.Icons.BACK, backRect.centerX(), backRect.centerY(), backRect.width() * 0.46f,
                bd ? 0xFFFFFFFF : 0xFFE6E6E6);

        boolean gPress = pressKind == 5 && pressed != null;
        T.circle(c, gestureRect.centerX(), gestureRect.centerY(), gestureRect.width() / 2f,
                gestureOn ? T.ACCENT_BG : (gPress ? 0x55FFFFFF : 0x33FFFFFF));
        T.icon(c, T.Icons.HAND, gestureRect.centerX(), gestureRect.centerY(),
                gestureRect.width() * 0.48f, gestureOn ? T.ACCENT : 0xFFE6E6E6);

        if (gestureOn) drawAim(c);

        if (hintX >= 0 && System.currentTimeMillis() - hintAt > 4000) {
            hintX = hintY = -1;
        }
        if (showResult) drawOverlay(c);
        if (zoomPanel) drawZoomPanel(c);
    }

    /** 手势光标：高亮格点 + 四向刻度，选中时变主题色并给出提示。 */
    private void drawAim(Canvas c) {
        if (gsX < 0 || gsY < 0) return;
        if (boardRect.width() <= 0) return;
        float[] pt = new float[2];
        board.centerOf(boardRect, gsX, gsY, pt);
        boolean armed = armX == gsX && armY == gsY;
        float r = boardRect.width() / Math.max(2f, Math.max(board.cols, board.rows))
                * (armed ? 0.40f : 0.34f);
        int col = armed ? T.ACCENT : 0xFFFFFFFF;

        AIM_P.reset();
        AIM_P.setAntiAlias(true);
        AIM_P.setStyle(Paint.Style.STROKE);
        AIM_P.setStrokeWidth(dp(armed ? 2.2f : 1.6f) * ui());
        AIM_P.setColor(col);
        c.drawCircle(pt[0], pt[1], r, AIM_P);
        float arm = r * 1.9f, inner = r * 1.15f;
        c.drawLine(pt[0] - arm, pt[1], pt[0] - inner, pt[1], AIM_P);
        c.drawLine(pt[0] + inner, pt[1], pt[0] + arm, pt[1], AIM_P);
        c.drawLine(pt[0], pt[1] - arm, pt[0], pt[1] - inner, AIM_P);
        c.drawLine(pt[0], pt[1] + arm, pt[0], pt[1] + inner, AIM_P);
        AIM_P.setStyle(Paint.Style.FILL);
        c.drawCircle(pt[0], pt[1], dp(2.2f) * ui(), AIM_P);
        if (armed) {
            AIM_P.setColor(0x44FFC74D);
            c.drawCircle(pt[0], pt[1], r * 0.66f, AIM_P);
            float ts = Math.max(dp(9.5f) * ui(), 9f);
            float ty = Math.min(H() - dp(4) * ui(), pt[1] + r + ts * 1.6f);
            String tip = "再握一次确认";
            float tw = T.textWidth(tip, ts, true);
            T.pill(c, new RectF(pt[0] - tw / 2f - dp(7) * ui(), ty - ts * 1.15f,
                    pt[0] + tw / 2f + dp(7) * ui(), ty + ts * 0.45f), 0xCC14161A);
            T.text(c, tip, pt[0], ty, ts / Math.max(0.8f, T.fontScale),
                    T.ACCENT, true, Paint.Align.CENTER);
        }
    }

    private void drawOverlay(Canvas c) {
        c.drawColor(0xC4000000);
        boolean round = roundLayout();
        float w = Math.min(contentW, dp(340) * ui());
        float h = round ? Math.min(dp(212) * ui(), Math.min(W(), H()) * 0.66f)
                : dp(212) * ui();
        float cx = W() / 2f, cy = H() / 2f;
        RectF card = new RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f);
        T.roundRect(c, card, dp(round ? 34 : 26) * ui(), 0xFF232326);

        float big = dp(25) * ui();
        T.text(c, endTitle, cx, card.top + h * 0.30f, big, T.TEXT, true, Paint.Align.CENTER);
        float sub = dp(12.5f) * ui();
        String s = T.ellipsize(endSub == null ? "" : endSub, sub, false, w * 0.84f);
        T.text(c, s, cx, card.top + h * 0.46f, sub, T.SUB, false, Paint.Align.CENTER);

        float bw = w * 0.40f, bh = dp(46) * ui();
        float gap = w * 0.05f;
        overlayA.set(cx - gap / 2f - bw, card.bottom - dh() - bh, cx - gap / 2f, card.bottom - dh());
        overlayB.set(cx + gap / 2f, card.bottom - dh() - bh, cx + gap / 2f + bw, card.bottom - dh());
        T.pill(c, overlayA, T.ACCENT_BG);
        T.text(c, "再来一局", overlayA.centerX(), T.baseline(overlayA, dp(14) * ui()), dp(14) * ui(),
                T.ACCENT, true, Paint.Align.CENTER);
        T.pill(c, overlayB, 0xFF2E2E33);
        T.text(c, "返回", overlayB.centerX(), T.baseline(overlayB, dp(14) * ui()), dp(14) * ui(),
                0xFFDDDDE2, false, Paint.Align.CENTER);
    }

    private float dh() {
        return dp(22) * ui();
    }

    @Override
    public boolean animating() {
        return !board.over || gestureOn;
    }

    @Override
    public void onShow() {
        if (Settings.gyroOn) startGesture(false);
    }

    @Override
    public void onHide() {
        if (tilt != null) stopGesture();
        H.removeCallbacks(aiRunnable);
        saveLive();
    }
}
