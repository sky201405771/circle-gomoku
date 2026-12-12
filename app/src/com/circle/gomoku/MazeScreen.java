package com.circle.gomoku;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

/**
 * 重力迷宫：把表倾斜，让小球滚到出口。
 *
 * <p>开局先校准：屏幕上提示「请将屏幕正面水平朝上」，用户把表面朝上放平，
 * 采满一小段样本后把那一刻的加速度当作整局的零点。手表戴在手上本来就不是
 * 水平的，不校准的话一进来球就贴着边跑；校准之后倾斜量与画面方向一致，
 * 手感才对得上眼睛。</p>
 */
public class MazeScreen extends Screen implements SensorEventListener {

    /** 校准需要的稳定样本数（约 0.6 秒）。 */
    private static final int CAL_NEED = 36;
    /** 超过这么久还没放平，就按当前姿态直接开始，别把人卡在校准页。 */
    private static final long CAL_TIMEOUT = 14000;

    private Maze maze;
    private int level = 0;
    private boolean noSensor = false;

    private SensorManager sm;
    private float tiltX, tiltY;      // 相对零点的倾斜量，-1..1
    private float zeroX, zeroY;
    private int calGood;
    private float calSumX, calSumY;
    private long calStartAt;
    /** 开局校准中；校准完成后整局都用这一刻的零点。 */
    private boolean calib = true;

    private float boardX, boardY, boardW, boardH, cell;
    private final RectF view = new RectF();
    private final RectF barRect = new RectF(), resetRect = new RectF();
    private final RectF hintRect = new RectF();
    private final RectF fullRect = new RectF(), exitChip = new RectF();
    private final RectF zoomChip = new RectF(), skipRect = new RectF();

    private long startAt = 0, endAt = 0, lastT = 0;
    private boolean resetDown = false, fullDown = false;
    private long winShownAt = 0;

    private boolean full;
    private final Viewport vp = new Viewport();
    private float panX0, panY0, startTx, startTy;
    private boolean panning = false;

    private static final Paint P = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path CLIP = new Path();
    private static final RectF TMP = new RectF();

    public MazeScreen(RootView app) {
        super(app);
        this.title = "重力迷宫";
        this.showBack = true;
        this.level = Math.max(0, Math.min(3, Settings.mazeLevel));
        sm = (SensorManager) app.getContext().getSystemService(Context.SENSOR_SERVICE);
        newMaze();
    }

    private int sizeForLevel() {
        return 9 + level * 2;
    }

    private void newMaze() {
        maze = new Maze(sizeForLevel(), System.nanoTime() + level * 7919L);
        startAt = 0;
        endAt = 0;
        winShownAt = 0;
        tiltX = tiltY = 0;
        subtitle = "第 " + (level + 1) + " 关 · " + sizeForLevel() + "×" + sizeForLevel();
    }

    @Override
    public void onShow() {
        super.onShow();
        subtitle = "第 " + (level + 1) + " 关 · " + sizeForLevel() + "×" + sizeForLevel();
        register();
        beginCalibration();
    }

    @Override
    public void onHide() {
        unregister();
    }

    private void register() {
        noSensor = false;
        if (sm == null) {
            noSensor = true;
            return;
        }
        Sensor a = null;
        try {
            a = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        } catch (Throwable ignored) {
        }
        if (a == null) {
            noSensor = true;
            return;
        }
        sm.registerListener(this, a, SensorManager.SENSOR_DELAY_GAME);
    }

    private void unregister() {
        if (sm != null) {
            try {
                sm.unregisterListener(this);
            } catch (Throwable ignored) {
            }
        }
    }

    // ---------------- 校准 ----------------

    private void beginCalibration() {
        if (noSensor) {
            calib = false;
            return;
        }
        calib = true;
        calGood = 0;
        calSumX = calSumY = 0f;
        calStartAt = android.os.SystemClock.uptimeMillis();
        tiltX = tiltY = 0f;
        zeroX = zeroY = 0f;
    }

    /** 结束校准：把采样均值当作整局的零点。 */
    private void finishCalibration(boolean ok) {
        if (!calib) return;
        calib = false;
        if (ok && calGood > 0) {
            zeroX = calSumX / calGood;
            zeroY = calSumY / calGood;
        } else {
            zeroX = zeroY = 0f;
        }
        tiltX = tiltY = 0f;
        if (ok) Sfx.tap();
        subtitle = "第 " + (level + 1) + " 关 · " + sizeForLevel() + "×" + sizeForLevel();
        invalidate();
    }

    /** 供测试 / 无障碍场景直接跳过校准。 */
    public void skipCalibration() {
        finishCalibration(false);
    }

    public boolean calibrating() {
        return calib;
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        if (e == null || e.sensor == null) return;
        if (e.sensor.getType() != Sensor.TYPE_ACCELEROMETER) return;
        if (e.values.length < 3) return;
        // 屏幕右 = 设备 +x，屏幕下 = 设备 -y
        float nx = -e.values[0] / 9.81f;
        float ny = e.values[1] / 9.81f;

        if (calib) {
            // 「正面水平朝上」= 重力几乎全在 z 轴上，x/y 接近 0
            float flat = (float) Math.hypot(nx, ny);
            boolean ok = flat < 0.20f && Math.abs(e.values[2]) > 6.0f;
            // 水平仪上的小球：直接用原始倾斜量，才能看出"现在歪在哪边"
            tiltX = tiltX * 0.70f + nx * 0.30f;
            tiltY = tiltY * 0.70f + ny * 0.30f;
            calGood = ok ? calGood + 1 : Math.max(0, calGood - 3);
            if (ok) {
                calSumX += nx;
                calSumY += ny;
            }
            if (calGood >= CAL_NEED) finishCalibration(true);
            return;
        }

        tiltX = tiltX * 0.80f + (nx - zeroX) * 0.20f;
        tiltY = tiltY * 0.80f + (ny - zeroY) * 0.20f;
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    @Override
    public boolean animating() {
        return true;
    }

    @Override
    public void update() {
        super.update();
        vp.tick();
        long now = android.os.SystemClock.uptimeMillis();
        if (lastT == 0) lastT = now;
        float dt = (now - lastT) / 1000f;
        lastT = now;
        if (dt > 0.06f) dt = 0.06f;

        if (calib) {
            if (now - calStartAt > CAL_TIMEOUT) finishCalibration(false);
            invalidate();
            return;
        }

        if (!maze.done) {
            float tx = tiltX, ty = tiltY;
            float m = (float) Math.hypot(tx, ty);
            if (m > 1f) {
                tx /= m;
                ty /= m;
            }
            maze.step(curve(tx) * 12.5f, curve(ty) * 12.5f, dt);
            if (maze.done) {
                endAt = now;
                winShownAt = now;
                Sfx.win();
            }
        }
        invalidate();
    }

    /** 死区 + 轻微缓入：手抖几个像素不该让球动，小角度倾斜也要跟手。 */
    private static float curve(float v) {
        float d = 0.05f;
        float a = Math.abs(v);
        if (a < d) return 0f;
        float t = Math.min(1f, (a - d) / (1f - d));
        return (v > 0 ? 1f : -1f) * t;
    }

    // ---------------- 布局 ----------------

    private void layout() {
        computeContent();
        float u = ui();
        float barH = dp(30) * u;
        resetRect.setEmpty();
        barRect.setEmpty();
        fullRect.setEmpty();
        hintRect.setEmpty();
        zoomChip.setEmpty();

        if (full) {
            float pad = dp(5) * u;
            if (roundLayout()) {
                float side = Math.min(W(), H()) * 0.706f;
                view.set(W() / 2f - side / 2f, H() / 2f - side / 2f,
                        W() / 2f + side / 2f, H() / 2f + side / 2f);
            } else {
                view.set(pad, pad, W() - pad, H() - pad);
            }
            float eh = dp(26) * u;
            float ew = dp(74) * u;
            float bw = dp(52) * u;
            float cy = H() - dp(16) * u;
            exitChip.set(W() / 2f - ew / 2f, cy - eh, W() / 2f + ew / 2f, cy);
            resetRect.set(exitChip.left - bw - dp(8) * u, cy - eh, exitChip.left - dp(8) * u, cy);
        } else {
            float top = listTop + barH + dp(8) * u;
            float bottom = H() - bottomInset() - dp(2) * u;
            view.set(contentX, top, contentX + contentW, Math.max(top + dp(40) * u, bottom));
            barRect.set(contentX, listTop + dp(2) * u, contentX + contentW, listTop + barH);
            float q = barRect.width() / 4f;
            hintRect.set(barRect.left + q, barRect.top, barRect.left + q * 2f, barRect.bottom);
            fullRect.set(barRect.right - q * 2f, barRect.top, barRect.right - q, barRect.bottom);
            resetRect.set(barRect.right - q, barRect.top, barRect.right, barRect.bottom);
        }

        cell = Math.min(view.width() / maze.n, view.height() / maze.n);
        boardW = cell * maze.n;
        boardH = cell * maze.n;
        boardX = view.centerX() - boardW / 2f;
        boardY = view.centerY() - boardH / 2f;

        vp.pivot(boardX + boardW / 2f, boardY + boardH / 2f);
        vp.clamp(boardW / 2f, boardH / 2f, view.left, view.top, view.right, view.bottom);

        float cs = dp(11) * u;
        String zt = String.format(java.util.Locale.US, "%.1f×", vp.s);
        float zw = T.textWidth(zt, cs, true) + T.textWidth("还原", cs, false) + dp(26) * u;
        float ch = dp(22) * u;
        zoomChip.set(view.right - zw, view.top + dp(3) * u, view.right, view.top + dp(3) * u + ch);
    }

    @Override
    public void draw(Canvas c) {
        drawBase(c);
        layout();
        if (!full) drawBar(c);

        float rad = roundLayout() ? Math.min(boardW * 0.13f, dp(38) * ui())
                : dp(14) * ui();
        int sv = c.save();
        c.clipRect(view.left, view.top, view.right, view.bottom);
        vp.apply(c);
        TMP.set(boardX, boardY, boardX + boardW, boardY + boardH);
        c.save();
        CLIP.reset();
        CLIP.addRoundRect(TMP, rad, rad, Path.Direction.CW);
        c.clipPath(CLIP);

        T.roundRect(c, TMP, rad, 0xE6111114);
        drawWalls(c);
        drawGoal(c);
        drawBall(c);
        c.restore();
        c.restoreToCount(sv);

        if (!calib) drawWin(c);
        drawZoomChip(c);
        if (full) drawFullChrome(c);

        if (!full) {
            drawScrollBar(c);
            layoutHeader(c);
            drawBack(c);
        }
        if (calib) drawCalibration(c);
    }

    private void drawBar(Canvas c) {
        float u = ui();
        float ts = dp(12) * u;
        T.pill(c, barRect, 0xCC1C1C20);
        String t = maze.done ? "通关" : time(elapsed());
        T.text(c, t, barRect.left + dp(12) * u, T.baseline(barRect, ts), ts,
                maze.done ? 0xFFA8E6B8 : T.SUB, true, Paint.Align.LEFT);
        // 只放两三个字：状态条切成四格之后，中间这格塞不下"没有加速度计"
        T.text(c, noSensor ? "无感应" : "倾斜", hintRect.centerX(),
                T.baseline(barRect, ts), ts * 0.95f, T.DIM, false, Paint.Align.CENTER);
        T.text(c, "全屏", fullRect.centerX(), T.baseline(barRect, ts), ts,
                fullDown ? T.ACCENT : T.SUB, false, Paint.Align.CENTER);
        T.text(c, "重开", resetRect.centerX(), T.baseline(barRect, ts), ts,
                resetDown ? T.ACCENT : T.SUB, false, Paint.Align.CENTER);
    }

    private void drawWalls(Canvas c) {
        float w = Math.max(1f, cell * 0.06f);
        for (int r = 0; r < maze.n; r++) {
            for (int col = 0; col < maze.n; col++) {
                if (!maze.wall(r, col)) continue;
                float x0 = boardX + col * cell;
                float y0 = boardY + r * cell;
                RectF rr = new RectF(x0 + w * 0.4f, y0 + w * 0.4f,
                        x0 + cell - w * 0.4f, y0 + cell - w * 0.4f);
                T.roundRect(c, rr, Math.max(1f, cell * 0.14f), 0xFF2E2E36);
            }
        }
    }

    private void drawGoal(Canvas c) {
        float cx = boardX + (maze.goalC() + 0.5f) * cell;
        float cy = boardY + (maze.goalR() + 0.5f) * cell;
        float rr = cell * 0.34f;

        P.reset();
        P.setAntiAlias(true);
        P.setColor(0x267BD88F);
        c.drawCircle(cx, cy, rr * 2.05f, P);

        T.circle(c, cx, cy, rr, 0xFF06110B);
        P.setStyle(Paint.Style.STROKE);
        P.setStrokeWidth(Math.max(1.2f, cell * 0.06f));
        P.setColor(0xFF7BD88F);
        c.drawCircle(cx, cy, rr, P);
        P.setStyle(Paint.Style.FILL);
        T.circle(c, cx, cy, rr * 0.40f, 0xFF2E7D4F);
    }

    private void drawBall(Canvas c) {
        float cx = boardX + maze.bx * cell;
        float cy = boardY + maze.by * cell;
        float rr = cell * 0.33f;

        P.reset();
        P.setAntiAlias(true);

        // 外圈微光：小屏上白球贴着深色墙，不加光晕会糊成一团灰
        P.setColor(0x33A8C7FA);
        c.drawCircle(cx, cy, rr * 1.62f, P);

        P.setColor(0x44000000);
        c.drawCircle(cx + rr * 0.18f, cy + rr * 0.24f, rr, P);

        P.setShader(new android.graphics.RadialGradient(cx - rr * 0.34f, cy - rr * 0.38f, rr * 1.45f,
                new int[]{0xFFFFFFFF, 0xFFE6F0FF, 0xFF7FA8E8}, new float[]{0f, 0.40f, 1f},
                android.graphics.Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, rr, P);
        P.setShader(null);

        P.setStyle(Paint.Style.STROKE);
        P.setStrokeWidth(Math.max(1f, cell * 0.045f));
        P.setColor(0xE6FFFFFF);
        c.drawCircle(cx, cy, rr, P);
        P.setStyle(Paint.Style.FILL);

        P.setColor(0x99FFFFFF);
        c.drawCircle(cx - rr * 0.32f, cy - rr * 0.36f, rr * 0.26f, P);
    }

    private void drawWin(Canvas c) {
        if (winShownAt == 0) return;
        float u = ui();
        float ts = dp(14) * u;
        float ss = dp(10.5f) * u;
        float w = Math.min(view.width() - dp(16) * u, dp(190) * u);
        float h = dp(56) * u;
        float ccx = boardX + boardW / 2f, ccy = boardY + boardH / 2f;
        RectF box = new RectF(ccx - w / 2f, ccy - h / 2f, ccx + w / 2f, ccy + h / 2f);
        T.roundRect(c, box, dp(18) * u, 0xF02A4A34);
        T.text(c, "通关 · " + time(elapsed()), box.centerX(), box.top + h * 0.44f, ts,
                0xFFA8E6B8, true, Paint.Align.CENTER);
        T.text(c, "点一下进入第 " + (level + 2) + " 关", box.centerX(), box.top + h * 0.76f, ss,
                0xFF7FBF95, false, Paint.Align.CENTER);
    }

    private void drawZoomChip(Canvas c) {
        if (!vp.zoomed()) return;
        float u = ui();
        float cs = dp(11) * u;
        T.pill(c, zoomChip, 0xB31C1C20);
        String zt = String.format(java.util.Locale.US, "%.1f×", vp.s);
        T.text(c, zt, zoomChip.left + dp(9) * u, T.baseline(zoomChip, cs), cs,
                0xFFE8E8EE, true, Paint.Align.LEFT);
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

    // ---------------- 校准界面 ----------------

    private void drawCalibration(Canvas c) {
        float u = ui();
        // 校准页要盖严：半透明会让下面的迷宫和标题透出来，看着像没画完
        c.drawColor((T.BG & 0x00FFFFFF) | 0xFF000000);
        float cx = W() / 2f;
        float cy = H() / 2f;

        float ts = dp(14) * u;
        float ss = dp(10.5f) * u;

        // 水平仪：小球偏离中心多少，就是表面歪了多少
        float rad = Math.min(contentW * 0.30f, H() * 0.18f);
        float top = cy - rad - dp(30) * u;

        T.text(c, "请将屏幕正面水平朝上", cx, top, ts, 0xFFEDEDF2, true, Paint.Align.CENTER);
        T.text(c, "保持不动，听到提示音就开始", cx, top + ts * 1.5f, ss, T.DIM, false,
                Paint.Align.CENTER);

        float oy = top + ts * 3.0f + rad;
        P.reset();
        P.setAntiAlias(true);
        P.setStyle(Paint.Style.STROKE);
        P.setStrokeWidth(Math.max(1.2f, dp(1f) * u));
        P.setColor(0xFF2E2E36);
        c.drawCircle(cx, oy, rad, P);

        // 中心容差圈
        P.setColor(0xFF3C3C46);
        c.drawCircle(cx, oy, rad * 0.20f, P);

        // 十字
        P.setColor(0xFF26262C);
        c.drawLine(cx - rad, oy, cx + rad, oy, P);
        c.drawLine(cx, oy - rad, cx, oy + rad, P);

        // 当前倾斜点
        float dx = Math.max(-1f, Math.min(1f, tiltX * 3f));
        float dy = Math.max(-1f, Math.min(1f, tiltY * 3f));
        boolean flat = Math.hypot(dx, dy) < 0.20f;
        P.setStyle(Paint.Style.FILL);
        P.setColor(flat ? 0x337BD88F : 0x33F2B8B5);
        c.drawCircle(cx + dx * rad, oy + dy * rad, rad * 0.22f, P);
        P.setColor(flat ? 0xFF7BD88F : 0xFFF28B82);
        c.drawCircle(cx + dx * rad, oy + dy * rad, rad * 0.10f, P);

        // 进度环
        float pr = rad + dp(8) * u;
        P.setStyle(Paint.Style.STROKE);
        P.setStrokeWidth(dp(3.2f) * u);
        P.setStrokeCap(Paint.Cap.ROUND);
        P.setColor(0xFF232329);
        c.drawCircle(cx, oy, pr, P);
        float p = Math.min(1f, calGood / (float) CAL_NEED);
        if (p > 0.002f) {
            P.setColor(0xFF7BD88F);
            c.drawArc(new RectF(cx - pr, oy - pr, cx + pr, oy + pr), -90f, 360f * p, false, P);
        }
        P.setStrokeCap(Paint.Cap.BUTT);
        P.setStyle(Paint.Style.FILL);

        // 提示跟着"此刻平不平"走，而不是跟着进度：进度满了才算校准成功，
        // 中途手一歪就该提醒，否则用户以为放好了其实还在等
        String hint = flat ? "已放平，保持住…" : "把表面朝上，别戴在手腕上测";
        float hintY = oy + pr + ss * 2.9f;
        T.text(c, hint, cx, hintY, ss, flat ? 0xFF7BD88F : T.DIM, false, Paint.Align.CENTER);

        // 跳过
        float bw = dp(86) * u, bh = dp(28) * u;
        float by = Math.min(H() - dp(20) * u - bh, hintY + ss * 1.6f);
        skipRect.set(cx - bw / 2f, by, cx + bw / 2f, by + bh);
        T.pill(c, skipRect, 0xFF23232A);
        T.text(c, "跳过校准", skipRect.centerX(), T.baseline(skipRect, ss * 1.05f), ss * 1.05f,
                0xFFB9B9C2, false, Paint.Align.CENTER);
    }

    private long elapsed() {
        if (startAt == 0) return 0;
        long now = endAt > 0 ? endAt : android.os.SystemClock.uptimeMillis();
        return Math.max(0, now - startAt);
    }

    private static String time(long ms) {
        long s = Math.max(0, ms / 1000);
        return String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60);
    }

    // ---------------- 触摸 ----------------

    @Override
    public boolean onTouch(int action, float x, float y) {
        if (calib) {
            if (action == 2 && skipRect.contains(x, y)) finishCalibration(false);
            return true;
        }
        if (action == 0) {
            downX = x;
            downY = y;
            moved = false;
            panning = false;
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
            backDown = !full && hitBack(x, y);
            if (resetDown || fullDown || backDown) {
                invalidate();
                return true;
            }
            if (startAt == 0) startAt = android.os.SystemClock.uptimeMillis();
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
            if (!panning && (Math.abs(dx) > dp(5) || Math.abs(dy) > dp(5))) {
                panning = true;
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
                    startAt = 0;
                    newMaze();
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
            if (full && exitChip.contains(x, y)) {
                setFull(false);
                return true;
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
            // 通关后点棋盘任何位置进入下一关
            if (maze.done && !panning) {
                nextLevel();
                return true;
            }
            panning = false;
            return true;
        }
        if (action == 3) {
            resetDown = fullDown = false;
            backDown = false;
            panning = false;
        }
        return true;
    }

    private void setFull(boolean on) {
        full = on;
        vp.reset();
        fullDown = false;
        Sfx.tap();
        invalidate();
    }

    @Override
    public boolean onBack() {
        if (full) {
            setFull(false);
            return true;
        }
        return super.onBack();
    }

    private void nextLevel() {
        level = (level + 1) % 4;
        Settings.mazeLevel = level;
        Store.setInt("mazeLevel", level);
        startAt = 0;
        newMaze();
        Sfx.tap();
        invalidate();
    }

    // ---------------- 缩放 ----------------

    @Override
    public boolean onPinchStart(float fx, float fy, float span) {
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

    /** 表冠：这一页没有纵向列表，改成缩放，小屏上看迷宫全靠它。 */
    @Override
    public void onCrown(float notches) {
        if (calib) return;
        float f = (float) Math.pow(Settings.crownReverse ? 1f / 1.16f : 1.16f, notches);
        vp.zoomBy(f, view.centerX(), view.centerY());
        invalidate();
    }
}
