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
 * <p>进入时先采十几个样本当零点——手表戴在手上本来就不是水平的，
 * 不校准的话一进来球就贴着边跑。之后的倾斜量做一阶平滑，抖动不会传到球上。</p>
 */
public class MazeScreen extends Screen implements SensorEventListener {

    private Maze maze;
    private int level = 0;
    private boolean noSensor = false;

    private SensorManager sm;
    private float tiltX, tiltY;      // 归一化倾斜量，-1..1
    private float zeroX, zeroY;
    private int calN;

    private float boardX, boardY, side, cell;
    private final RectF barRect = new RectF(), resetRect = new RectF(), nextRect = new RectF();

    private long startAt = 0, endAt = 0, lastT = 0;
    private boolean resetDown = false;
    private long winShownAt = 0;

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
        calN = 0;
        zeroX = zeroY = 0;
        tiltX = tiltY = 0;
        subtitle = "第 " + (level + 1) + " 关 · " + sizeForLevel() + "×" + sizeForLevel();
    }

    @Override
    public void onShow() {
        super.onShow();
        subtitle = "第 " + (level + 1) + " 关 · " + sizeForLevel() + "×" + sizeForLevel();
        register();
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

    @Override
    public void onSensorChanged(SensorEvent e) {
        if (e == null || e.sensor == null) return;
        if (e.sensor.getType() != Sensor.TYPE_ACCELEROMETER) return;
        if (e.values.length < 3) return;
        // 屏幕右 = 设备 +x，屏幕下 = 设备 -y
        float nx = -e.values[0] / 9.81f;
        float ny = e.values[1] / 9.81f;
        if (calN < 14) {
            zeroX += nx;
            zeroY += ny;
            calN++;
            if (calN == 14) {
                zeroX /= 14f;
                zeroY /= 14f;
            }
            return;
        }
        tiltX = tiltX * 0.82f + (nx - zeroX) * 0.18f;
        tiltY = tiltY * 0.82f + (ny - zeroY) * 0.18f;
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
        long now = android.os.SystemClock.uptimeMillis();
        if (lastT == 0) lastT = now;
        float dt = (now - lastT) / 1000f;
        lastT = now;
        if (dt > 0.06f) dt = 0.06f;

        if (!maze.done) {
            float ax = dead(tiltX) * 17f;
            float ay = dead(tiltY) * 17f;
            maze.step(ax, ay, dt);
            if (maze.done) {
                endAt = now;
                winShownAt = now;
                Sfx.win();
            }
        }
        invalidate();
    }

    /** 死区：手抖几个像素不该让球动。 */
    private static float dead(float v) {
        float d = 0.055f;
        if (Math.abs(v) < d) return 0f;
        return (v > 0 ? 1f : -1f) * (Math.abs(v) - d) / (1f - d);
    }

    private void layout() {
        computeContent();
        float barH = dp(30) * ui();
        float top = listTop + barH + dp(8) * ui();
        float bottom = H() - bottomInset() - dp(2) * ui();
        float availH = Math.max(dp(80) * ui(), bottom - top);

        float s = Math.min(contentW, availH);
        if (roundLayout()) {
            float allow = Math.min(W(), H()) * 0.88f;
            s = Math.min(s, allow);
        }
        side = Math.max(dp(100) * ui(), s);
        cell = side / maze.n;
        boardX = (W() - side) / 2f;
        boardY = top + (availH - side) / 2f;

        barRect.set(contentX, listTop + dp(2) * ui(), contentX + contentW, listTop + barH);
        float third = barRect.width() / 3f;
        resetRect.set(barRect.right - third, barRect.top, barRect.right, barRect.bottom);
        nextRect.set(W() / 2f - dp(70) * ui(), boardY + side / 2f - dp(26) * ui(),
                W() / 2f + dp(70) * ui(), boardY + side / 2f + dp(26) * ui());
    }

    @Override
    public void draw(Canvas c) {
        drawBase(c);
        layout();
        drawBar(c);

        float rad = roundLayout() ? Math.min(side * 0.13f, dp(38) * ui()) : dp(14) * ui();
        TMP.set(boardX, boardY, boardX + side, boardY + side);
        c.save();
        CLIP.reset();
        CLIP.addRoundRect(TMP, rad, rad, Path.Direction.CW);
        c.clipPath(CLIP);

        T.roundRect(c, TMP, rad, 0xE6111114);
        drawWalls(c);
        drawGoal(c);
        drawBall(c);
        c.restore();

        drawWin(c);
        drawScrollBar(c);
        layoutHeader(c);
        drawBack(c);
    }

    private void drawBar(Canvas c) {
        float u = ui();
        float ts = dp(12) * u;
        T.pill(c, barRect, 0xCC1C1C20);
        String t = maze.done ? "通关" : time(elapsed());
        T.text(c, t, barRect.left + dp(14) * u, T.baseline(barRect, ts), ts,
                maze.done ? 0xFFA8E6B8 : T.SUB, true, Paint.Align.LEFT);
        T.text(c, noSensor ? "没有加速度计" : "倾斜手表", barRect.centerX(),
                T.baseline(barRect, ts), ts * 0.95f, T.DIM, false, Paint.Align.CENTER);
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
        float w = Math.min(contentW, dp(190) * u);
        float h = dp(56) * u;
        RectF box = new RectF(W() / 2f - w / 2f, boardY + side / 2f - h / 2f,
                W() / 2f + w / 2f, boardY + side / 2f + h / 2f);
        T.roundRect(c, box, dp(18) * u, 0xF02A4A34);
        T.text(c, "通关 · " + time(elapsed()), box.centerX(), box.top + h * 0.44f, ts,
                0xFFA8E6B8, true, Paint.Align.CENTER);
        T.text(c, "点一下进入第 " + (level + 2) + " 关", box.centerX(), box.top + h * 0.76f, ss,
                0xFF7FBF95, false, Paint.Align.CENTER);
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

    @Override
    public boolean onTouch(int action, float x, float y) {
        if (action == 0) {
            resetDown = resetRect.contains(x, y);
            backDown = hitBack(x, y);
            if (resetDown || backDown) {
                invalidate();
                return true;
            }
            if (maze.done && nextRect.contains(x, y)) {
                nextLevel();
                return true;
            }
            if (startAt == 0) startAt = android.os.SystemClock.uptimeMillis();
            return true;
        }
        if (action == 1) {
            if (backDown && !hitBack(x, y)) {
                backDown = false;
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
            if (backDown) {
                backDown = false;
                if (hitBack(x, y)) {
                    goBack();
                    return true;
                }
                invalidate();
            }
            return true;
        }
        if (action == 3) {
            resetDown = false;
            backDown = false;
        }
        return true;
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

    @Override
    public void onCrown(float notches) {
    }

    @Override
    public boolean onBack() {
        return super.onBack();
    }
}
