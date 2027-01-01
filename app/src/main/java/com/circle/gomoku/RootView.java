package com.circle.gomoku;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 唯一的内容视图：承载屏幕栈、触摸分发与帧循环。 */
public class RootView extends View {

    public float w, h, density, uiScale = 1f;
    /** 屏幕物理尺寸算出的基准缩放，"界面大小" 在其上再乘一档。 */
    private float baseUi = 1f;

    private final ArrayList<Screen> stack = new ArrayList<>();
    public Screen current;

    private String toastText = null;
    private long toastAt = 0;

    private final SimpleDateFormat clockFmt = new SimpleDateFormat("HH:mm", Locale.CHINA);
    private long clockTickAt = 0;

    // ---------------- 表冠 ----------------
    /** 累计的小数刻度：慢速旋转也能凑满一格，不会"转半天不动"。 */
    private float crownAcc = 0f;
    private long crownAccAt = 0;
    private int crownKeyCode = -1;
    private long crownKeyAt = 0;

    // ---------------- 转腕黑屏 ----------------
    private Blackout blackout;
    private boolean blk = false;
    private long blkAt = 0;
    /** 黑屏后提示文案停留多久（之后留纯黑，不打扰）。 */
    private static final long BLK_HINT_MS = 2600;

    /** 诊断信息，供「表冠与旋钮」页显示。 */
    public int crownScrollEvents = 0, crownKeyEvents = 0, crownSteps = 0;
    public String crownLast = "还没有收到表冠事件";
    public String crownSource = "—";

    public RootView(Context c) {
        super(c);
        Store.initIfNeeded(c);
        Sfx.initIfNeeded(c);
        density = c.getResources().getDisplayMetrics().density;
        T.density = density;
        setBackgroundColor(Color.BLACK);
        setLayerType(Build.VERSION.SDK_INT >= 21 ? View.LAYER_TYPE_HARDWARE : View.LAYER_TYPE_SOFTWARE, null);
        // 华为等设备的表冠会以方向键形式下发，必须能拿到焦点
        setFocusable(true);
        setFocusableInTouchMode(true);
        Bg.load(c);
        applyDisplay(false);
        push(new HomeScreen(this), false);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        setFocusable(true);
        setFocusableInTouchMode(true);
        requestFocus();
        setBlackout(Settings.blackoutOn);
    }

    @Override
    protected void onDetachedFromWindow() {
        setBlackout(false);
        super.onDetachedFromWindow();
    }

    /** 开关转腕黑屏：打开就立刻开始监听，关掉立刻释放传感器。 */
    public void setBlackout(boolean on) {
        if (on == (blackout != null)) return;
        if (on) {
            Blackout b = new Blackout();
            boolean ok = b.start(getContext(), new Blackout.Listener() {
                @Override
                public void onBlackout() {
                    blk = true;
                    blkAt = SystemClock.uptimeMillis();
                    Sfx.tap();
                    invalidate();
                }

                @Override
                public void onWake() {
                    blk = false;
                    invalidate();
                }
            });
            blackout = ok ? b : null;
            if (!ok) b.stop();
        } else {
            if (blackout != null) blackout.stop();
            blackout = null;
            blk = false;
        }
        invalidate();
    }

    /** 传感器是否真的起来了（设置页用来提示"没找到陀螺仪"）。 */
    public boolean blackoutReady() {
        return blackout != null && blackout.available;
    }

    public boolean blackingOut() {
        return blk;
    }

    /** 点屏幕 / 按返回键的逃生口。 */
    private void wakeFromBlack() {
        blk = false;
        if (blackout != null) blackout.forceWake();
        invalidate();
    }

    @Override
    protected void onSizeChanged(int ww, int hh, int ow, int oh) {
        super.onSizeChanged(ww, hh, ow, oh);
        w = ww;
        h = hh;
        float minDp = Math.min(w, h) / density;
        baseUi = Math.max(0.58f, Math.min(1.20f, minDp / 360f));
        applyDisplay(false);
        applyGestureExclusion();
        if (current != null) invalidate();
    }

    /** 界面大小 / 字号 / 字重变化后重新计算，并让当前页重新排版。 */
    public void applyDisplay() {
        applyDisplay(true);
    }

    private void applyDisplay(boolean refresh) {
        float pct = Math.max(70, Math.min(140, Settings.uiScalePct)) / 100f;
        uiScale = Math.max(0.45f, Math.min(1.70f, baseUi * pct));
        Settings.applyText();
        if (refresh) {
            if (current != null) current.rebuild();
            invalidate();
        }
    }

    /**
     * 旧版曾把四边都设为系统手势排除区，用来自己接管右滑返回。
     * 现在整机由 Compose 宿主处理返回：系统右滑交回 Activity → BackHandler → onBack()，
     * 这样新页面（列表 / 文本 / 棋盘）和旧画布页面的返回行为完全一致。
     */
    private void applyGestureExclusion() {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                setSystemGestureExclusionRects(new ArrayList<Rect>());
            } catch (Throwable ignored) {
            }
        }
    }

    public void setSizeForTest(int ww, int hh) {
        // 单元测试默认不做转场：Robolectric 的时钟不自动走，动画会一直停在第一帧，
        // 把后续点击全吞掉。要测转场的用例自己把 animations 打开。
        animations = false;
        onSizeChanged(ww, hh, 0, 0);
    }

    /**
     * 设备基准缩放，不含用户「界面大小」那一档。
     * 版式写死、必须一屏放下的页面（人生重开）用它，改设置也不会变形。
     */
    public float baseUi() {
        return baseUi;
    }

    // ---------------- 页面转场：重叠 + 悬停落位 ----------------
    /**
     * 转场分两层：
     * back  —— 原地缩小、左退、压暗，像被压到后面去的那一页；
     * front —— 从右侧滑入（进入）或向右滑出（退出），带圆角，压在后一页上面。
     * 两层同时绘制，"重叠"是肉眼可见的；front 落位前速度骤减并轻微回弹，
     * 就是"悬停"那一下。
     */
    private Screen trBack, trFront, trRelease;

    private boolean trPush;
    private long trStart, trDur;
    private boolean trDone;
    /** 转场中按下的手势，抬起时也要吞掉，避免落到刚进来的那一页上。 */
    private boolean trSwallow;
    /** 右滑返回的预置进度：手指已经拉开的距离，换成转场起始点。 */
    private float swipeLead;

    private static final long TR_PUSH_MS = 320, TR_POP_MS = 260;

    /** 页面转场总开关；无障碍 / 省电可由用户关掉（设置里的「简洁」档）。 */
    public boolean animations = true;

    // ---------------- Compose 宿主桥接 ----------------

    /** Compose 层监听：页面栈、提示、条目数据变化时回调，触发重组。 */
    public Runnable uiListener;

    /** Compose 页面接管表冠时的回调（没有注册就走旧 Screen.onCrown）。 */
    public interface CrownHandler {
        void onCrownCompose(float notches);
    }

    public CrownHandler crownHandler;

    /** Compose 页面在系统权限 / 设置返回后的刷新钩子（文件页、音乐页用）。 */
    public Runnable composeRefresh;

    /** 每次 toast 自增，Compose 用它判断有没有新提示要弹。 */
    public long toastSeq = 0;

    /** 最近一次提示文案（Compose 侧读取后交给系统 Toast 显示）。 */
    public String lastToastText = "";

    /** 栈深度：1 表示停在首页。 */
    public int depth() {
        return stack.size();
    }

    /** 右滑返回动画取「下一页」标题用，只读窥视栈，不改页面状态。 */
    public Screen under() {
        return stack.size() >= 2 ? stack.get(stack.size() - 2) : null;
    }

    /**
     * 当前页是否仍由自绘画布呈现。列表 / 文本 / 关于已经迁到 Compose，
     * 其余（棋盘、扫雷、迷宫、2048、台球、海龟汤、人生重开、播放器…）暂时保留画布。
     */
    public boolean canvasScreen() {
        Screen s = current;
        return s != null
                && !(s instanceof ListScreen)
                && !(s instanceof TextScreen)
                && !(s instanceof BoardScreen)
                && !(s instanceof RouteScreen)
                && !(s instanceof AboutScreen);
    }

    /** 通知界面层刷新（Compose 宿主已接管绘制，旧的 invalidate 对列表页不再可见）。 */
    public void notifyUi() {
        if (uiListener != null) uiListener.run();
    }

    /** 「简洁」动效档下不做转场，直接切换（省电，也照顾不喜欢动画的人）。 */
    private boolean motionOn() {
        return animations && Settings.listMotion == 0 && w > 0 && h > 0;
    }

    private void beginTransition(Screen back, Screen front, boolean push, Screen release) {
        beginTransition(back, front, push, release, 0f);
    }

    /**
     * @param from 起始进度（0~0.5）：右滑返回时按手指已经拉开的距离预置，
     *             页面从手指带到的位置接着走，才像"被滑出来"而不是"自己弹出来"。
     */
    private void beginTransition(Screen back, Screen front, boolean push, Screen release, float from) {
        endTransition();
        trBack = back;
        trFront = front;
        trPush = push;
        trRelease = release;
        trDur = push ? TR_PUSH_MS : TR_POP_MS;
        // from 是"位移已经完成的比例"，反解成时间：easeOutQuad 下 t = 1 - sqrt(1 - 位移)
        float lead = Math.max(0f, Math.min(0.45f, from));
        float leadT = 1f - (float) Math.sqrt(1f - lead);
        trStart = SystemClock.uptimeMillis() - (long) (trDur * leadT);
        trDone = false;
    }

    /** 收尾：释放已经离场那一页的离屏位图。绘制中的页不会在这里被释放。 */
    private void endTransition() {
        if (trRelease != null) trRelease.release();
        trBack = null;
        trFront = null;
        trRelease = null;
        trDone = false;
    }

    /** 立刻结束进行中的转场：截图、自动化、无障碍场景用。 */
    public void skipTransition() {
        if (trFront != null) endTransition();
    }

    public boolean transitioning() {
        return trFront != null;
    }

    public void push(Screen s, boolean animate) {
        Screen old = current;
        if (old != null) old.onHide();
        if (old != null && old != s && animate && motionOn()) beginTransition(old, s, true, null);
        else endTransition();
        stack.add(s);
        current = s;
        current.onShow();
        invalidate();
        notifyUi();
    }

    public void push(Screen s) {
        push(s, true);
    }

    /**
     * 用新页面顶替当前页，不往栈里再加一层。
     *
     * <p>曲库的"全部 / 收藏 / 最近 / 搜索"互相切换时用：换来换去栈也不会越堆越深，
     * 返回键永远回到上一级页面。</p>
     */
    public void replace(Screen s) {
        if (stack.isEmpty()) {
            push(s, false);
            return;
        }
        Screen old = stack.remove(stack.size() - 1);
        if (old != s) old.onHide();
        stack.add(s);
        current = s;
        current.onShow();
        endTransition();
        if (old != s) old.release();
        invalidate();
        notifyUi();
    }

    public void pop() {
        if (stack.size() <= 1) return;
        Screen old = stack.remove(stack.size() - 1);
        old.onHide();
        Screen under = stack.get(stack.size() - 1);
        current = under;
        under.onShow();
        if (motionOn()) beginTransition(under, old, false, old, swipeLead);
        else {
            endTransition();
            old.release();
        }
        swipeLead = 0f;
        invalidate();
        notifyUi();
    }

    public void popToRoot() {
        if (stack.size() <= 1) return;
        Screen old = current;
        for (int i = stack.size() - 1; i >= 1; i--) {
            Screen s = stack.remove(i);
            s.onHide();
            if (s != old) s.release();
        }
        current = stack.get(0);
        current.onShow();
        if (motionOn()) beginTransition(current, old, false, old);
        else {
            endTransition();
            old.release();
        }
        invalidate();
        notifyUi();
    }

    public void resetTo(Screen s) {
        Screen old = current;
        stack.clear();
        stack.add(s);
        current = s;
        if (old != null) old.onHide();
        s.onShow();
        if (old != null && old != s && motionOn()) beginTransition(old, s, true, old);
        else {
            endTransition();
            if (old != null && old != s) old.release();
        }
        invalidate();
        notifyUi();
    }

    public void toast(String msg) {
        toastText = msg;
        toastAt = System.currentTimeMillis();
        lastToastText = msg;
        toastSeq++;
        invalidate();
        notifyUi();
    }

    /** 退出应用：正常是 Activity 就 finish；预览/测试环境里退回栈底。 */
    public void exitApp() {
        Context c = getContext();
        if (c instanceof android.app.Activity) ((android.app.Activity) c).finish();
        else popToRoot();
    }

    public boolean onBack() {
        // 黑屏时返回键是逃生口，不是导航
        if (blk) {
            wakeFromBlack();
            return true;
        }
        // 转场还没落定就再按返回，会叠出第二段动画；先吃掉这一下
        if (trFront != null) return true;
        if (current != null && current.onBack()) return true;
        if (stack.size() > 1) {
            pop();
            return true;
        }
        return false;
    }

    public void onPauseApp() {
        if (current instanceof BoardScreen) ((BoardScreen) current).saveLive();
        Sfx.soundOn = false;
    }

    public void onResumeApp() {
        Sfx.soundOn = Settings.sound;
        Sfx.vibOn = Settings.vib;
        Theme.apply();
        Bg.load(getContext());
        if (current != null) current.onExternal();
        if (composeRefresh != null) composeRefresh.run();
        invalidate();
    }

    /** 权限对话框关闭后手动刷新当前页（这条路径不一定会走 onResume）。 */
    public void refreshCurrent() {
        if (current != null) {
            current.onExternal();
            current.rebuild();
        }
        if (composeRefresh != null) composeRefresh.run();
        invalidate();
        notifyUi();
    }

    /**
     * 启动时自动检测更新：非强制，只提示一次，不下载、不安装、不拦着用。
     * 开关与间隔判断都在 {@link AutoUpdate} 里。
     */
    public void autoCheckUpdate() {
        // 晚一点再查：先让首页画出来，别和启动抢资源
        postDelayed(new Runnable() {
            @Override
            public void run() {
                AutoUpdate.check(getContext(), new AutoUpdate.Found() {
                    @Override
                    public void onFound(String tag, boolean fresh) {
                        if (fresh) toast("发现新版本 v" + tag + "，可在「检查更新」下载");
                        if (current != null) current.onExternal();
                        invalidate();
                    }
                });
            }
        }, 1500);
    }

    /** 打开系统的文件选择器挑一张背景图。 */
    public void pickImage(boolean board) {
        try {
            MainActivity.requestPick((android.app.Activity) getContext(), board);
        } catch (Throwable t) {
            toast("无法打开文件选择器");
        }
    }

    /** 选择器返回后刷新背景。 */
    public void onImagePicked(boolean board) {
        Bg.load(getContext());
        if (current != null) current.rebuild();
        invalidate();
        notifyUi();
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (w <= 0 || h <= 0) {
            w = getWidth();
            h = getHeight();
        }
        if (blk) {
            drawBlackout(c);
            return;
        }
        boolean trans = trFront != null && trBack != null;
        if (trans) {
            drawTransition(c);
        } else if (current != null) {
            current.update();
            current.draw(c);
        }
        drawClock(c);
        drawToast(c);
        if (trans && trDone) endTransition();
        boolean more = trans || (current != null && current.animating()) || toastVisible();
        if (more) postInvalidateOnAnimation();
    }

    // ---------------- 转场绘制 ----------------

    private final Path trPath = new Path();
    private final RectF trBox = new RectF();
    private final Paint trDim = new Paint();
    private final Paint trShadow = new Paint();
    private final Paint trEdge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private LinearGradient trShadowShader;
    private float trShadowH = -1;

    private static float easeOutCubic(float t) {
        float u = 1f - t;
        return 1f - u * u * u;
    }

    /** 进入用的减速曲线：比 cubic 慢一点，重叠的那段才看得清两层。 */
    private static float easeOutQuad(float t) {
        float u = 1f - t;
        return 1f - u * u;
    }

    /** 末段快到位时再补一记很轻的过冲（0→1→0），落位就是"悬停"。 */
    private static float hoverKick(float t) {
        if (t < 0.55f) return 0f;
        float u = (t - 0.55f) / 0.45f;
        return (float) Math.sin(u * Math.PI) * (1f - u * 0.18f);
    }

    private void drawTransition(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float raw = trDur <= 0 ? 1f : Math.min(1f, Math.max(0f, (now - trStart) / (float) trDur));
        trDone = raw >= 1f;
        float e = easeOutCubic(raw);
        // 进入用减速段（末尾速度趋零 + 回弹 = 悬停落定）；退出用更快的减速段，把上面那张抽走
        float ef = easeOutQuad(raw);

        float rad = Math.min(w, h) * 0.048f;
        // 舞台底：比页面纯黑亮一档，缩小后的那页才有轮廓，黑压黑是看不出层叠的
        if (Bg.has(false)) Bg.draw(c, false, w, h);
        else c.drawColor(0xFF0C0C11);

        // ---- 下层：缩小 + 左退 + 压暗 ----
        float bp = trPush ? e : (1f - e);        // 0 静止，1 完全退到后面
        float backS = 1f - 0.10f * bp;
        // 左退幅度控制在缩放留白之内：旧页始终是一张完整的卡，不会被屏幕裁掉半截内容
        float backDx = -w * 0.03f * bp;
        c.save();
        layerTf(c, backDx, backS);
        c.clipPath(roundPath(0, 0, w, h, rad));
        trBack.draw(c);
        int dimA = (int) (0.50f * bp * 255f);
        if (dimA > 0) {
            trDim.setColor(dimA << 24);
            c.drawRect(0, 0, w, h, trDim);
        }
        c.restore();

        // ---- 上层：从右侧滑入 / 向右滑出 ----
        float dx;
        float fs;
        if (trPush) {
            dx = w * 0.40f * (1f - ef) - T.dp(3.5f) * hoverKick(raw);
            fs = 0.972f + 0.028f * ef;
        } else {
            dx = w * 1.02f * ef;
            fs = 1f - 0.04f * e;
        }
        if (dx > 2f) drawFrontShadow(c, dx - rad * 0.35f);

        c.save();
        layerTf(c, dx, fs);
        c.clipPath(roundPath(0, 0, w, h, rad));
        trFront.draw(c);
        c.restore();

        // 边缘光：圆角路径描一圈，黑底上也看得清"这是浮在上面的一张卡"
        c.save();
        layerTf(c, dx, fs);
        trEdge.setStyle(Paint.Style.STROKE);
        trEdge.setStrokeWidth(T.dp(1f));
        trEdge.setColor(0x42FFFFFF);
        c.drawPath(roundPath(0, 0, w, h, rad), trEdge);
        c.restore();
    }

    /** 把画布变换成「围绕屏幕中心缩放 + 整体横向平移 dx」。 */
    private void layerTf(Canvas c, float dx, float s) {
        c.translate(w / 2f + dx, h / 2f);
        c.scale(s, s);
        c.translate(-w / 2f, -h / 2f);
    }

    /** 上层卡片落在下层上的投影：只在左缘外侧画一道渐变，别盖住卡片本身。 */
    private void drawFrontShadow(Canvas c, float left) {
        float sh = T.dp(22);
        if (left - sh > w) return;
        if (trShadowShader == null || Math.abs(trShadowH - sh) > 0.5f) {
            trShadowH = sh;
            trShadowShader = new LinearGradient(0, 0, sh, 0,
                    0x00000000, 0x7A000000, Shader.TileMode.CLAMP);
        }
        trShadow.setShader(trShadowShader);
        c.save();
        c.translate(left - sh, 0);
        c.drawRect(0, 0, sh, h, trShadow);
        c.restore();
        trShadow.setShader(null);
    }

    private Path roundPath(float l, float t, float r, float b, float rad) {
        trBox.set(l, t, r, b);
        // 转场卡片的圆角也走连续曲率，和页面内的卡片圆角一致
        return T.splitPath(trBox, rad, rad, trPath);
    }

    /** 黑屏：纯黑 + 前两秒半一句极暗的提示，之后就彻底不留东西。 */
    private void drawBlackout(Canvas c) {
        c.drawColor(0xFF000000);
        long t = SystemClock.uptimeMillis() - blkAt;
        if (t >= BLK_HINT_MS) return;
        // 前 55% 的时间保持，之后线性淡出
        float a = t < BLK_HINT_MS * 0.55f ? 1f
                : 1f - (t - BLK_HINT_MS * 0.55f) / (BLK_HINT_MS * 0.45f);
        int alpha = (int) (0x3A * Math.max(0f, Math.min(1f, a)));
        float fs = 11.5f * density * uiScale;
        T.text(c, "转三下恢复 · 或点按屏幕", w / 2f, h - 40f * density * uiScale, fs,
                (alpha << 24) | 0xFFFFFF, false, Paint.Align.CENTER);
        postInvalidateOnAnimation();
    }

    private void drawClock(Canvas c) {
        long now = System.currentTimeMillis();
        String t = clockFmt.format(new Date(now));
        float size = Math.min(T.dp(17) * uiScale, Math.min(w, h) * 0.072f);
        float base = T.dp(5) * uiScale + size * 0.94f;
        T.text(c, t, w / 2f, base, size, 0xFFE4E4EA, true, Paint.Align.CENTER);
        if (now - clockTickAt > 5000) {
            clockTickAt = now;
            postInvalidateDelayed(10000);
        }
    }

    private boolean toastVisible() {
        return toastText != null && System.currentTimeMillis() - toastAt < 1900;
    }

    private void drawToast(Canvas c) {
        if (!toastVisible()) return;
        long age = System.currentTimeMillis() - toastAt;
        float a = 1f;
        if (age > 1500) a = 1f - (age - 1500) / 400f;
        a = Math.max(0f, Math.min(1f, a));
        float ts = Math.min(T.dp(14) * uiScale, w * 0.045f);
        float tw = T.textWidth(toastText, ts, false) + ts * 2.4f;
        float th = ts * 2.5f;
        RectF r = new RectF(w / 2f - tw / 2f, h - th - T.dp(34), w / 2f + tw / 2f, h - T.dp(34));
        int alpha = (int) (a * 235);
        T.roundRect(c, r, th / 2f, (alpha << 24) | 0x2E2E33);
        int tc = ((int) (a * 255) << 24) | 0xFFFFFF;
        T.text(c, toastText, r.centerX(), T.baseline(r, ts), ts, tc, false, Paint.Align.CENTER);
    }

    // ---------------- 表冠：滚动事件（Wear OS / 常规） ----------------

    @Override
    public boolean onGenericMotionEvent(MotionEvent e) {
        if (handleMotionEvent(e)) return true;
        return super.onGenericMotionEvent(e);
    }

    /**
     * 表冠滚动。一次事件可能带 ±1（一格）也可能是 0.1 这种细分量，
     * 统一累加后再按整格下发，快转和慢转都不会丢步。
     */
    public boolean handleMotionEvent(MotionEvent e) {
        if (current == null) return false;
        int act = e.getActionMasked();
        if (act != MotionEvent.ACTION_SCROLL && act != MotionEvent.ACTION_HOVER_MOVE) return false;
        float v = 0f;
        try {
            v = e.getAxisValue(MotionEvent.AXIS_SCROLL);
            if (v == 0f) v = e.getAxisValue(MotionEvent.AXIS_VSCROLL);
            if (v == 0f) v = e.getAxisValue(MotionEvent.AXIS_HSCROLL);
            if (v == 0f && Build.VERSION.SDK_INT >= 17) {
                v = e.getAxisValue(MotionEvent.AXIS_RELATIVE_Y);
            }
        } catch (Throwable ignored) {
            return false;
        }
        if (v == 0f) return false;

        crownSource = sourceName(e.getSource());
        return handleScrollValue(v);
    }

    /** 表冠滚动量（一格 = 1，细分量可小于 1）。 */
    public boolean handleScrollValue(float v) {
        if (current == null || v == 0f) return false;
        crownScrollEvents++;
        crownLast = "滚动 " + (v > 0 ? "+" : "") + String.format(Locale.US, "%.2f", v);
        crown(v);
        return true;
    }

    private static String sourceName(int s) {
        if ((s & InputDevice.SOURCE_ROTARY_ENCODER) != 0) return "旋转编码器";
        if ((s & InputDevice.SOURCE_MOUSE) != 0) return "鼠标 / 触摸板";
        if ((s & InputDevice.SOURCE_JOYSTICK) != 0) return "摇杆";
        if ((s & InputDevice.SOURCE_TOUCHSCREEN) != 0) return "触摸屏";
        if ((s & InputDevice.SOURCE_KEYBOARD) != 0) return "按键";
        return "未知设备";
    }

    // ---------------- 表冠：按键事件（华为等 HarmonyOS 手表走这一路） ----------------

    /**
     * 华为 Watch 系列的表冠不产生 AXIS_SCROLL，而是把旋转翻译成方向键
     * （部分 ROM 是音量键 / 媒体键）。这里一并接住，方向统一成"往下滚为正"。
     */
    public boolean handleKeyEvent(KeyEvent e) {
        if (current == null) return false;
        int kc = e.getKeyCode();
        int dir;
        switch (kc) {
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_PAGE_UP:
            case KeyEvent.KEYCODE_VOLUME_UP:
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                dir = -1;
                break;
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_PAGE_DOWN:
            case KeyEvent.KEYCODE_VOLUME_DOWN:
            case KeyEvent.KEYCODE_MEDIA_NEXT:
                dir = 1;
                break;
            default:
                return false;
        }
        // 抬起不处理，避免重复触发
        if (e.getAction() == KeyEvent.ACTION_UP) return true;

        long now = SystemClock.uptimeMillis();
        // 长按连发太快会把列表"甩飞"，限到 22 格/秒
        if (kc == crownKeyCode && now - crownKeyAt < 45) return true;
        crownKeyCode = kc;
        crownKeyAt = now;

        crownKeyEvents++;
        crownSource = sourceName(e.getSource() == 0 ? InputDevice.SOURCE_KEYBOARD : e.getSource());
        crownLast = "按键 " + keyName(kc) + " ×" + (e.getRepeatCount() + 1);
        crown(dir);
        return true;
    }

    private static String keyName(int kc) {
        switch (kc) {
            case KeyEvent.KEYCODE_DPAD_UP:
                return "上";
            case KeyEvent.KEYCODE_DPAD_DOWN:
                return "下";
            case KeyEvent.KEYCODE_PAGE_UP:
                return "PageUp";
            case KeyEvent.KEYCODE_PAGE_DOWN:
                return "PageDown";
            case KeyEvent.KEYCODE_VOLUME_UP:
                return "音量 +";
            case KeyEvent.KEYCODE_VOLUME_DOWN:
                return "音量 -";
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                return "上一曲";
            case KeyEvent.KEYCODE_MEDIA_NEXT:
                return "下一曲";
            default:
                return KeyEvent.keyCodeToString(kc);
        }
    }

    /** 表冠步进（单位：格，可为小数）。正数向下 / 向前。 */
    public void crown(float delta) {
        if (blk) return;
        if (current == null || delta == 0f) return;
        if (Settings.crownReverse) delta = -delta;
        float sens = Math.max(30, Math.min(300, Settings.crownSens)) / 100f;
        delta *= sens;

        long now = SystemClock.uptimeMillis();
        if (now - crownAccAt > 600) crownAcc = 0f;   // 停顿后重新累计
        crownAccAt = now;
        crownAcc += delta;
        if (crownAcc > 4f) crownAcc = 4f;
        if (crownAcc < -4f) crownAcc = -4f;

        int steps = (int) (crownAcc > 0 ? crownAcc + 1e-4f : crownAcc - 1e-4f);
        if (steps == 0) {
            invalidate();   // 诊断页要看到细分量
            return;
        }
        crownAcc -= steps;
        if (Math.abs(crownAcc) > 1f) crownAcc = 0f;

        crownSteps += Math.abs(steps);
        if (crownHandler != null && !canvasScreen()) crownHandler.onCrownCompose(steps);
        else current.onCrown(steps);
        invalidate();
    }

    // 双指捏合状态（只有实现了 onPinchStart 的页面才会进入）
    private boolean pinchActive = false;
    private boolean pinchHold = false;   // 捏合结束后、手指全部抬起前，剩余手指的滑动不再下发

    // ---------------- 右滑返回 ----------------
    private float swipeX0, swipeY0;
    private boolean swipeArmed = false;  // 本次手势还没被判定为右滑返回
    private boolean swipeWait = false;   // 已触发返回，剩余手势吞掉，避免顺带点一下

    private static float spanOf(MotionEvent e) {
        float dx = e.getX(0) - e.getX(1);
        float dy = e.getY(0) - e.getY(1);
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    /**
     * 派发一次触摸，并把事件时间一起交给页面。
     *
     * <p>用字段而不是方法参数，是为了不动 {@code Screen.onTouch(int,float,float)}
     * 这个被子类大量覆写的签名——改成四参数会让所有覆写失效。</p>
     */
    private void sendTouch(int action, float x, float y, long time) {
        Screen s = current;
        if (s == null) return;
        s.evTime = time;
        try {
            s.onTouch(action, x, y);
        } finally {
            s.evTime = 0;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        // 黑屏时整屏都不接受操作，只认「抬手」这一下用来唤醒
        if (blk) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) wakeFromBlack();
            return true;
        }
        if (current == null) return false;
        // 个别 ROM 把表冠滚动塞进触摸事件流里
        if (e.getActionMasked() == MotionEvent.ACTION_SCROLL && handleMotionEvent(e)) return true;
        // 转场中不接受触摸：否则"滑进来的那一页"会被上一手势顺手点一下。
        // 按下发生在转场里、抬起发生在转场后的手势也整段吞掉。
        if (trFront != null || trSwallow) {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) trSwallow = true;
            if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) trSwallow = false;
            return true;
        }
        int action = e.getActionMasked();
        float x = e.getX(), y = e.getY();
        int pc = e.getPointerCount();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                pinchActive = false;
                pinchHold = false;
                swipeX0 = x;
                swipeY0 = y;
                swipeArmed = true;
                swipeWait = false;
                sendTouch(0, x, y, e.getEventTime());
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                // 第二根手指落下：进入捏合，同时掐掉单指的按下态/长按计时
                if (pc >= 2 && !pinchActive
                        && current.onPinchStart((e.getX(0) + e.getX(1)) / 2f,
                                (e.getY(0) + e.getY(1)) / 2f, spanOf(e))) {
                    pinchActive = true;
                    pinchHold = true;
                    swipeArmed = false;
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if (pc >= 2 && pinchActive) {
                    current.onPinch(spanOf(e), (e.getX(0) + e.getX(1)) / 2f,
                            (e.getY(0) + e.getY(1)) / 2f);
                    break;
                }
                if (pinchHold) break;   // 捏合结束后剩余手指的滑动不做事，避免跳变
                // 右滑返回：左半屏起手，横向位移够大且明显偏水平才算
                if (swipeWait) break;
                if (swipeArmed) {
                    float sdx = x - swipeX0, sdy = y - swipeY0;
                    if (sdx > 52f * density && sdx > Math.abs(sdy) * 1.8f
                            && swipeX0 < w * 0.5f
                            && !current.swipeBackBlocked()
                            && current.swipeBackSupported()) {
                        swipeArmed = false;
                        swipeWait = true;          // 这次手势剩下的部分不再分发
                        // 已经拉开多少（按屏宽折算），转场就从那个位移接着走，像被手指带出来的
                        swipeLead = Math.min(0.45f,
                                (sdx - 52f * density) / Math.max(1f, w * 0.55f));
                        sendTouch(3, x, y, e.getEventTime());  // 先取消按下态/滚动，再退栈
                        current.onSwipeBack();
                        if (!transitioning()) swipeLead = 0f;   // 没退栈（比如弹确认框）
                        break;
                    }
                }
                // 历史点也送进去，低采样率下手感更连贯。
                // 每个历史点必须带自己的时间戳：它们在同一毫秒内被连续派发，
                // 若让被调方去读 uptimeMillis，算出来的间隔恒为 0，速度直接乘 16 倍。
                int n = e.getHistorySize();
                for (int i = 0; i < n; i++) {
                    sendTouch(1, e.getHistoricalX(i), e.getHistoricalY(i),
                            e.getHistoricalEventTime(i));
                }
                sendTouch(1, x, y, e.getEventTime());
                break;
            case MotionEvent.ACTION_POINTER_UP:
                if (pinchActive) {
                    pinchActive = false;
                    current.onPinchEnd();
                }
                break;
            case MotionEvent.ACTION_UP:
                if (swipeWait) {
                    swipeWait = false;
                    swipeArmed = false;
                    pinchHold = false;
                    break;
                }
                sendTouch(2, x, y, e.getEventTime());
                pinchHold = false;
                break;
            case MotionEvent.ACTION_CANCEL:
                if (pinchActive) {
                    pinchActive = false;
                    current.onPinchEnd();
                }
                sendTouch(3, x, y, e.getEventTime());
                pinchHold = false;
                swipeArmed = false;
                swipeWait = false;
                break;
            default:
                break;
        }
        invalidate();
        return true;
    }
}
