package com.circle.gomoku;

import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

/**
 * 切到后台后显示的悬浮球。
 *
 * <p>它只有一个职责：让用户从任何应用一键回到棋弈。球可以拖动，松手吸附到左右边缘；
 * 在圆形表盘上，球心被限制在屏幕圆内 —— 否则拖到四角会有一半悬在黑色边框外，
 * 既点不到也看不见。</p>
 */
public class FloatService extends Service {

    static final String CHANNEL = "float";
    static final int NOTIF_ID = 0x902;
    /** 球直径（dp）。 */
    static final float BALL_DP = 54f;
    /** 离屏幕边缘 / 圆边的安全距离（dp）。 */
    static final float MARGIN_DP = 6f;

    private static boolean running = false;

    private WindowManager wm;
    private FloatBall ball;
    private WindowManager.LayoutParams lp;

    public static boolean running() {
        return running;
    }

    public static void show(Context c) {
        if (c == null) return;
        try {
            Intent i = new Intent(c, FloatService.class);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Throwable ignored) {
        }
    }

    public static void hide(Context c) {
        if (c == null) return;
        try {
            c.stopService(new Intent(c, FloatService.class));
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        Store.initIfNeeded(this);
        T.density = getResources().getDisplayMetrics().density;
        createChannel();
        startForeground(NOTIF_ID, notification());
        attach();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "stop".equals(intent.getAction())) {
            Settings.floatOn = false;
            Settings.save();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ball == null) attach();
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        if (ball != null) {
            try {
                wm.removeViewImmediate(ball);
            } catch (Throwable ignored) {
            }
            ball = null;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // ---------------- 悬浮球 ----------------

    private int[] screenSize() {
        int w = 0, h = 0;
        try {
            DisplayMetrics dm = new DisplayMetrics();
            wm.getDefaultDisplay().getRealMetrics(dm);
            w = dm.widthPixels;
            h = dm.heightPixels;
        } catch (Throwable ignored) {
        }
        if (w <= 0 || h <= 0) {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            w = dm.widthPixels;
            h = dm.heightPixels;
        }
        return new int[]{w, h};
    }

    private boolean roundScreen() {
        try {
            return (getResources().getConfiguration().screenLayout
                    & Configuration.SCREENLAYOUT_ROUND_MASK)
                    == Configuration.SCREENLAYOUT_ROUND_YES;
        } catch (Throwable t) {
            return false;
        }
    }

    private void attach() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (wm == null) return;
        int size = Math.round(T.dp(BALL_DP));
        int[] sc = screenSize();
        boolean round = roundScreen();
        float m = T.dp(MARGIN_DP);
        float rb = size / 2f;
        float cx = Store.getInt("floatX", -1);
        float cy = Store.getInt("floatY", -1);
        if (cx < 0 || cy < 0) {
            cx = sc[0] - rb - m - rb * 0.5f;
            cy = sc[1] * 0.62f;
        }
        float[] p = clamp(cx, cy, rb, sc[0], sc[1], round, m);

        lp = new WindowManager.LayoutParams(size, size,
                Build.VERSION.SDK_INT >= 26
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                android.graphics.PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.x = Math.round(p[0] - rb);
        lp.y = Math.round(p[1] - rb);

        ball = new FloatBall();
        ball.round = round;
        try {
            wm.addView(ball, lp);
        } catch (Throwable t) {
            ball = null;
            stopSelf();
        }
    }

    /**
     * 把球心限制在屏幕内；圆屏再加一条"整颗球都在圆内"的约束。
     *
     * <p>纯函数，方便单测：返回 {cx, cy}。margin 是球到边界的距离。</p>
     */
    public static float[] clamp(float cx, float cy, float rb, int w, int h,
                                boolean round, float margin) {
        float minX = rb + margin, maxX = w - rb - margin;
        float minY = rb + margin, maxY = h - rb - margin;
        if (maxX < minX) { minX = maxX = w / 2f; }
        if (maxY < minY) { minY = maxY = h / 2f; }
        if (cx < minX) cx = minX;
        if (cx > maxX) cx = maxX;
        if (cy < minY) cy = minY;
        if (cy > maxY) cy = maxY;
        if (round) {
            float R = Math.min(w, h) / 2f - rb - margin;
            if (R < 0) R = 0;
            float dx = cx - w / 2f, dy = cy - h / 2f;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d > R) {
                if (d < 0.001f) {
                    cx = w / 2f;
                    cy = h / 2f - R;
                } else {
                    cx = w / 2f + dx / d * R;
                    cy = h / 2f + dy / d * R;
                }
            }
        }
        return new float[]{cx, cy};
    }

    private void moveTo(float cx, float cy) {
        if (ball == null || lp == null) return;
        int[] sc = screenSize();
        float rb = ball.getWidth() > 0 ? ball.getWidth() / 2f
                : T.dp(BALL_DP) / 2f;
        float[] p = clamp(cx, cy, rb, sc[0], sc[1], ball.round, T.dp(MARGIN_DP));
        lp.x = Math.round(p[0] - rb);
        lp.y = Math.round(p[1] - rb);
        try {
            wm.updateViewLayout(ball, lp);
        } catch (Throwable ignored) {
        }
    }

    private void snapToEdge() {
        if (ball == null || lp == null) return;
        int[] sc = screenSize();
        float rb = ball.getWidth() / 2f;
        float cx = lp.x + rb;
        float cy = lp.y + rb;
        float targetX = cx < sc[0] / 2f ? rb + T.dp(MARGIN_DP)
                : sc[0] - rb - T.dp(MARGIN_DP);
        ValueAnimator a = ValueAnimator.ofFloat(cx, targetX);
        a.setDuration(160);
        a.addUpdateListener(an -> moveTo((float) an.getAnimatedValue(), cy));
        a.start();
        Store.setInt("floatX", Math.round(targetX));
        Store.setInt("floatY", Math.round(cy));
    }

    private void backToApp() {
        try {
            Intent i = new Intent(this, MainActivity.class);
            i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP
                    | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(i);
        } catch (Throwable t) {
            android.widget.Toast.makeText(this, "打不开棋弈", android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    // ---------------- 通知 ----------------

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;
            NotificationChannel ch = new NotificationChannel(CHANNEL, "后台悬浮球",
                    NotificationManager.IMPORTANCE_MIN);
            ch.setDescription("切到后台时显示回到棋弈的悬浮球");
            ch.setShowBadge(false);
            ch.setSound(null, null);
            ch.enableVibration(false);
            nm.createNotificationChannel(ch);
        } catch (Throwable ignored) {
        }
    }

    private Notification notification() {
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int pf = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
        PendingIntent pi = PendingIntent.getActivity(this, 10, open,
                pf | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.ic_menu_sort_by_size)
                .setContentTitle("棋弈悬浮球")
                .setContentText("点按回到棋弈")
                .setContentIntent(pi)
                .setOngoing(true)
                .setShowWhen(false)
                .setPriority(Notification.PRIORITY_MIN)
                .setCategory(Notification.CATEGORY_SERVICE)
                .addAction(new Notification.Action.Builder(
                        android.R.drawable.ic_menu_close_clear_cancel, "关闭",
                        PendingIntent.getService(this, 11,
                                new Intent(this, FloatService.class).setAction("stop"),
                                pf | PendingIntent.FLAG_UPDATE_CURRENT)).build());
        return b.build();
    }

    // ---------------- 球 ----------------

    private class FloatBall extends View {

        boolean round = false;
        float downRawX, downRawY;
        int startX, startY;
        boolean moved;
        long downAt;
        float press = 0f;
        final float slop;
        final Handler h = new Handler(Looper.getMainLooper());
        final Runnable longPress = new Runnable() {
            @Override
            public void run() {
                if (moved) return;
                press = 0f;
                invalidate();
                android.widget.Toast.makeText(FloatService.this,
                        "已关闭悬浮球 · 可在设置里重新开启",
                        android.widget.Toast.LENGTH_SHORT).show();
                FloatService.hide(FloatService.this);
            }
        };

        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint s = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF box = new RectF();

        FloatBall() {
            super(FloatService.this);
            slop = T.dp(6);
            setLayerType(Build.VERSION.SDK_INT >= 21 ? LAYER_TYPE_HARDWARE : LAYER_TYPE_SOFTWARE, null);
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h / 2f;
            float r = Math.min(w, h) / 2f - T.dp(1);
            float k = 1f + 0.07f * press;
            c.save();
            c.scale(k, k, cx, cy);

            // 球体：中心略亮，边缘沉下去
            p.reset();
            p.setAntiAlias(true);
            p.setShader(new RadialGradient(cx, cy * 0.82f, r * 1.15f,
                    new int[]{0xFF3A3A42, 0xFF1B1B20, 0xFF0A0A0C},
                    new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r, p);
            p.setShader(null);

            // 描边：金色细环，和图标一套语言
            s.reset();
            s.setAntiAlias(true);
            s.setStyle(Paint.Style.STROKE);
            s.setStrokeWidth(Math.max(1f, T.dp(1.15f)));
            s.setColor(press > 0.4f ? 0xE6E3C08A : 0x8CE3C08A);
            c.drawCircle(cx, cy, r, s);

            // 中心：一块小棋盘 + 两枚棋子
            float g = r * 0.42f;
            s.setStrokeWidth(Math.max(1f, T.dp(1f)));
            s.setColor(0xB3E3C08A);
            for (int i = -1; i <= 1; i++) {
                c.drawLine(cx - g, cy + i * g * 0.62f, cx + g, cy + i * g * 0.62f, s);
                c.drawLine(cx + i * g * 0.62f, cy - g, cx + i * g * 0.62f, cy + g, s);
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFF2EFE8);
            c.drawCircle(cx - g * 0.30f, cy - g * 0.30f, g * 0.26f, p);
            p.setColor(0xFF14141A);
            c.drawCircle(cx + g * 0.32f, cy + g * 0.26f, g * 0.26f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, T.dp(0.8f)));
            p.setColor(0x66FFFFFF);
            c.drawCircle(cx - g * 0.30f, cy - g * 0.30f, g * 0.26f, p);
            c.drawCircle(cx + g * 0.32f, cy + g * 0.26f, g * 0.26f, p);

            c.restore();
        }

        private void animatePress(float to) {
            ValueAnimator a = ValueAnimator.ofFloat(press, to);
            a.setDuration(to > press ? 80 : 140);
            a.addUpdateListener(an -> {
                press = (float) an.getAnimatedValue();
                invalidate();
            });
            a.start();
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downRawX = e.getRawX();
                    downRawY = e.getRawY();
                    startX = lp.x;
                    startY = lp.y;
                    moved = false;
                    downAt = System.currentTimeMillis();
                    animatePress(1f);
                    h.removeCallbacks(longPress);
                    h.postDelayed(longPress, 620);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - downRawX;
                    float dy = e.getRawY() - downRawY;
                    if (!moved && Math.abs(dx) + Math.abs(dy) > slop) {
                        moved = true;
                        h.removeCallbacks(longPress);
                    }
                    if (moved) {
                        int[] sc = screenSize();
                        float rb = getWidth() / 2f;
                        float[] p2 = clamp(startX + rb + dx, startY + rb + dy,
                                rb, sc[0], sc[1], round, T.dp(MARGIN_DP));
                        lp.x = Math.round(p2[0] - rb);
                        lp.y = Math.round(p2[1] - rb);
                        try {
                            wm.updateViewLayout(this, lp);
                        } catch (Throwable ignored) {
                        }
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    h.removeCallbacks(longPress);
                    animatePress(0f);
                    if (!moved && e.getActionMasked() == MotionEvent.ACTION_UP
                            && System.currentTimeMillis() - downAt < 620) {
                        backToApp();
                    } else if (moved) {
                        snapToEdge();
                    }
                    return true;
                default:
                    return true;
            }
        }
    }
}
