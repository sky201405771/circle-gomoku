package com.circle.gomoku;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import java.util.ArrayList;

/** 屏幕基类 + 通用胶囊列表布局。 */
public abstract class Screen {

    protected final RootView app;
    public String title = "";
    public String subtitle = "";

    protected final ArrayList<Btn> items = new ArrayList<>();
    protected float scrollY = 0, maxScroll = 0, velocity = 0;
    /**
     * 越界位移（px）：正 = 顶部被拉下（列表整体下移），负 = 底部被顶起。
     * 显示位置 = scrollY + over；松手后由 {@link #overVel} 的弹簧把它拉回 0。
     */
    protected float over = 0f;
    /** 越界回弹速度（px/s）。 */
    private float overVel = 0f;
    /** 越界拖拽状态：overDir +1 顶部 / -1 底部；overPull 是未阻尼的手指越界量（≥0）。 */
    private int overDir = 0;
    private float overPull = 0f;
    private final Spring.Axis overAxis = new Spring.Axis(0f);

    /** 正在做按压形变的条目（同一时刻只有一个）。 */
    private Btn pressBtn = null;
    private final Spring.Axis pressScale = new Spring.Axis(1f);
    private final Spring.Axis pressOX = new Spring.Axis(0f);
    private final Spring.Axis pressOY = new Spring.Axis(0f);
    /** 最近一次触摸位置：按压形变朝手指方向微移时用。 */
    private float touchX = 0f, touchY = 0f;
    /**
     * 表冠滚动速度（像素 / 帧）。转一格给一次冲量，之后按帧衰减：
     * 连续转是连续滑动，停手后还会滑一小段再停，而不是一格一格地"挪"。
     */
    protected float crownVel = 0;
    protected boolean dragging = false, moved = false;
    protected float downX, downY;
    protected Btn pressed = null;
    /**
     * 长按用的主线程 Handler。
     *
     * <p>不用 View.postDelayed：视图还没挂到窗口上时（单测、或刚创建的那一帧）
     * 这类任务会被塞进 ViewRootImpl 的待执行队列，永远不会跑。</p>
     */
    private static final android.os.Handler UI =
            new android.os.Handler(android.os.Looper.getMainLooper());
    /** 长按：按下时挂一个延迟任务，抬手 / 移动 / 取消都会撤掉。 */
    private Runnable holdTask = null;
    private Btn holdBtn = null;
    private boolean holdFired = false;
    protected boolean showBack = false;
    protected boolean backDown = false;
    protected int scrollAlpha = 0;
    /** 滚动缩放强度：0 = 静止，1 = 正在拖动 / 惯性滚动。 */
    protected float zoomBoost = 0;
    protected Btn sliderDrag = null;
    /** 上次表冠事件时间。初值取一个很远的过去，否则刚开机（uptime < 280ms）会被误判成"正在滚"。 */
    private long crownAt = -1000000L;
    /** 按下点（不会被拖动过程改写），用来判断"这是点击还是滑动"。 */
    private float downY0 = 0;
    private long lastMoveT = 0;
    /**
     * 当前这次触摸事件的时间戳。由 RootView 在派发前写入，批次里的历史点各写自己的时间。
     * 0 表示未知（直接调用 onTouch 的单测），回落到 uptimeMillis。
     *
     * <p>必须用事件时间而不是"处理时间"：一批 MOVE 里常带十几个历史点，它们在同一个
     * 毫秒内被连续派发，用 uptimeMillis 算出来的间隔永远是 0，速度会被放大几十倍。</p>
     */
    public long evTime = 0;

    protected float contentW, contentX, listTop;

    // ---- 滚动进度条几何（绘制与命中判定共用一套，省得两边算歪） ----
    /** 进度条可直接拖拽；触碰热区比视觉宽度大得多，小屏上才抓得住。 */
    protected boolean barDrag = false;
    protected float barViewH, barLen, barTop, barR, barAng, barSweep;
    private float barGrabY, barGrabAng;
    /** 圆屏弧线的角度总跨度（与 v6.5 起沿用的取景一致）。 */
    private static final float BAR_ARC_TOTAL = 132f;

    public Screen(RootView app) {
        this.app = app;
    }

    public static class Btn {
        public RectF rect = new RectF();
        public String text = "";
        public String value = null;
        public String sub = null;
        public int icon = 0;
        public boolean small = false;
        public boolean enabled = true;
        public boolean accent = false;
        public boolean confirm = false;
        public int iconColor = 0;
        /** 滚动缩放后的纵向 / 横向比例，供绘制使用。 */
        public float scale = 1f, scaleX = 1f;
        /** 缩放前的原始尺寸：排版判断一律按它算，避免缩放时越界跳变。 */
        public float baseW = 0, baseH = 0;
        /** 条目离屏位图：滚动时只做纹理映射，不再逐帧重排文字。 */
        public android.graphics.Bitmap bmp;
        public int bmpW = -1, bmpH = -1, bmpTheme = 0, bmpFont = -1, bmpSig = 0;
        /** 文字省略结果缓存，避免每帧重新折行 / 二分测量。 */
        public String labelCache, valueCache, labelSrc, valueSrc;
        public float labelTs = -1, labelMax = -1, valueTs = -1, valueMax = -1;
        public boolean slider = false;
        public float sMin = 0, sMax = 100, sVal = 50;
        public String unit = "";
        public Runnable onChange;
        public Runnable onRelease;
        /** 长按动作。为 null 时这条不响应长按。 */
        public Runnable hold;
        public Runnable action;
        public Object tag;
        /** 通栏卡片的分段圆角：只有整列首行的上缘、末行的下缘是圆的。 */
        public float radTop = -1f, radBot = -1f;
        /** 说明文字块：无胶囊背景、自动换行、不可点击。 */
        public boolean note = false;
        public java.util.ArrayList<String> noteLines = null;
        public float noteLineH = 0, noteWrapW = -1;

        public Btn(String text, int icon, Runnable action) {
            this.text = text;
            this.icon = icon;
            this.action = action;
        }

        public Btn value(String v) {
            this.value = v;
            return this;
        }

        public Btn sub(String s) {
            this.sub = s;
            return this;
        }

        public Btn small(boolean b) {
            this.small = b;
            return this;
        }

        public Btn accent(boolean b) {
            this.accent = b;
            return this;
        }

        /** 长按动作：按住约 0.55 秒触发，触发后抬手不再算一次点击。 */
        public Btn hold(Runnable r) {
            this.hold = r;
            return this;
        }
    }

    public void onShow() {
    }

    public void onHide() {
    }

    /** 每帧是否需要继续刷新。 */
    public boolean animating() {
        if (Math.abs(velocity) > 0.4f) return true;
        if (zoomBoost > 0.005f) return true;
        if (Math.abs(crownVel) > 0.3f) return true;
        if (System.currentTimeMillis() - crownAt < 450) return true;
        if (pressBtn != null) return true;
        if (Math.abs(over) > 0.05f || Math.abs(overVel) > 1f) return true;
        return scrollAlpha > 0;
    }

    /** 系统返回键：带返回箭头的页面直接退栈。 */
    public boolean onBack() {
        if (showBack) {
            app.pop();
            return true;
        }
        return false;
    }

    /**
     * 是否响应「右滑返回」手势。
     *
     * 只给有返回键的页面开：棋盘、2048、人生重开这类拖动敏感页保持关闭，
     * 免得斜着拖棋盘时被当成返回。
     */
    public boolean swipeBackSupported() {
        return showBack;
    }

    /** 右滑返回：默认与系统返回键一致，主界面可覆写成弹确认。 */
    public boolean onSwipeBack() {
        return onBack();
    }

    /** 手指正压在滑条上时，右滑要交给滑条，不能返回。 */
    public boolean swipeBackBlocked() {
        return sliderDrag != null || barDrag;
    }

    protected float W() {
        return app.w;
    }

    protected float H() {
        return app.h;
    }

    protected float ui() {
        return app.uiScale;
    }

    /** 顶部时间条高度，所有页面统一留白。 */
    protected float timeH() {
        return dp(22) * ui();
    }

    /** 标题区高度（含时间条）。字号放大时自动长高，避免标题压到列表。 */
    protected float headerH() {
        float base = Math.min(dp(72) * ui(), H() * 0.16f);
        float ts = titleSize() * T.fontScale;
        float ss = subSize() * T.fontScale;
        float need = ts * 1.42f + (hasSub() ? ss * 1.95f : 0f);
        float body = Math.max(base, need);
        float cap = H() * 0.24f;
        if (body > cap) body = cap;
        return timeH() + body;
    }

    protected boolean hasSub() {
        return subtitle != null && subtitle.length() > 0;
    }

    /** 扣除时间条后的标题区高度。 */
    protected float headBody() {
        return Math.max(dp(30) * ui(), headerH() - timeH());
    }

    protected float btnH() {
        return dp(64) * ui();
    }

    protected float gap() {
        return dp(14) * ui();
    }

    protected float titleSize() {
        return Math.min(dp(25) * ui(), H() * 0.056f);
    }

    protected float subSize() {
        return Math.min(dp(13) * ui(), H() * 0.030f);
    }

    protected float textSize() {
        return dp(18) * ui();
    }

    /** 列表可用宽度：手机留边，方表/圆表收窄。 */
    protected void computeContent() {
        float margin = Math.max(T.dp(22), W() * 0.055f);
        contentW = Math.min(W() - margin * 2, T.dp(520) * ui());
        if (roundLayout()) {
            // 圆屏：中心行也留出弧边余量
            contentW = Math.min(contentW, Math.min(W(), H()) * 0.84f);
        }
        contentX = (W() - contentW) / 2f;
        listTop = headerH();
    }

    /** 是否真的按圆形做安全区：只有接近正方形的屏幕才需要。 */
    protected boolean roundLayout() {
        if (!Settings.roundScreen) return false;
        float mn = Math.min(W(), H()), mx = Math.max(W(), H());
        return mx - mn <= mx * 0.22f;
    }

    /** 给定行中心 y，返回该行可用的最大宽度（圆屏按弦长收窄）。 */
    protected float rowWidthAt(float centerY, float want) {
        if (!roundLayout()) return want;
        float maxW = circleHalfWidth(centerY) * 2f;
        return Math.min(want, Math.max(dp(150) * ui(), maxW));
    }

    /** 圆屏时按钮中心到屏幕中心的允许半宽。 */
    protected float circleHalfWidth(float y) {
        float r = Math.min(W(), H()) / 2f - dp(2);
        float dy = Math.abs(y - H() / 2f);
        if (dy >= r) return 0;
        return (float) Math.sqrt(r * r - dy * dy) - dp(6) * ui();
    }

    protected void layoutHeader(Canvas c) {
        float tsN = titleSize();
        float ts = tsN * T.fontScale;          // 实际绘制尺寸，仅用于排版
        float ssN = subSize();
        float ss = ssN * T.fontScale;
        float body = headBody();
        boolean roomForSub = hasSub() && body > ts * 1.28f + ss * 1.85f;
        float centerY = timeH() + body * 0.5f;
        float shift = roomForSub ? ss * 0.92f : 0f;
        float baseN = centerY - shift + ts * 0.34f;
        T.text(c, headerText(true, tsN, W() * 0.80f), W() / 2f, baseN, tsN, T.ACCENT, true,
                android.graphics.Paint.Align.CENTER);
        if (roomForSub) {
            T.text(c, headerText(false, ssN, W() * 0.78f), W() / 2f, baseN + ss * 1.80f, ssN,
                    T.SUB, false, android.graphics.Paint.Align.CENTER);
        }
    }

    /** 标题区文字的下沿：顶部渐隐从这里开始，避免压掉副标题。 */
    protected float headerTextBottom() {
        float ts = titleSize() * T.fontScale;
        float ss = subSize() * T.fontScale;
        float body = headBody();
        boolean roomForSub = hasSub() && body > ts * 1.28f + ss * 1.85f;
        float centerY = timeH() + body * 0.5f;
        if (roomForSub) return centerY + ss * 0.88f + ts * 0.34f + ss * 0.28f;
        return centerY + ts * 0.64f;
    }

    // 标题 / 副标题的省略结果缓存，避免每帧重新测量
    private String hdrTitle, hdrSub, hdrTitleSrc, hdrSubSrc;
    private float hdrTitleTs = -1, hdrTitleMax = -1, hdrSubTs = -1, hdrSubMax = -1;

    private String headerText(boolean isTitle, float size, float maxW) {
        String src = isTitle ? title : subtitle;
        String cache = isTitle ? hdrTitle : hdrSub;
        String cacheSrc = isTitle ? hdrTitleSrc : hdrSubSrc;
        float cacheTs = isTitle ? hdrTitleTs : hdrSubTs;
        float cacheMax = isTitle ? hdrTitleMax : hdrSubMax;
        if (cache != null && cacheSrc == src && cacheTs == size
                && Math.abs(cacheMax - maxW) < 0.5f) {
            return cache;
        }
        String out = T.ellipsize(src == null ? "" : src, size, isTitle, maxW);
        if (isTitle) {
            hdrTitle = out;
            hdrTitleSrc = src;
            hdrTitleTs = size;
            hdrTitleMax = maxW;
        } else {
            hdrSub = out;
            hdrSubSrc = src;
            hdrSubTs = size;
            hdrSubMax = maxW;
        }
        return out;
    }

    // ---------------- 返回键：统一放在屏幕最下方 ----------------

    /** 底部为返回键预留的高度，列表与正文都在这条线之上收尾。 */
    protected float backStripH() {
        return backR() * 2f + dp(22) * ui();
    }

    protected float backR() {
        return dp(15) * ui();
    }

    protected float backCx() {
        return W() / 2f;
    }

    protected float backCy() {
        return H() - backR() - dp(9) * ui();
    }

    /** 返回胶囊宽度：圆屏按底部弦长收窄，永远不会被弧边切掉。 */
    protected float backW() {
        float w = dp(94) * ui();
        if (roundLayout()) {
            float allow = circleHalfWidth(backCy()) * 2f - dp(10) * ui();
            w = Math.min(w, Math.max(dp(64) * ui(), allow));
        }
        return Math.min(w, W() - dp(16) * ui());
    }

    private final RectF backBoxCache = new RectF();

    /** 返回键的绘制矩形。 */
    protected RectF backBox() {
        float hw = backW() / 2f, hh = backR();
        backBoxCache.set(backCx() - hw, backCy() - hh, backCx() + hw, backCy() + hh);
        return backBoxCache;
    }

    /** 返回热区：比视觉区域更大，手指好点。 */
    protected boolean hitBack(float x, float y) {
        if (!showBack) return false;
        float pad = dp(9) * ui();
        RectF r = backBox();
        return x >= r.left - pad && x <= r.right + pad && y >= r.top - pad && y <= r.bottom + pad;
    }

    protected void goBack() {
        app.pop();
    }

    protected void drawBack(Canvas c) {
        if (!showBack) return;
        RectF r = backBox();
        float hh = r.height();
        T.pill(c, r, backDown ? 0x50FFFFFF : 0x26FFFFFF);
        int fg = backDown ? 0xFFFFFFFF : 0xFFDADAE0;
        float isz = hh * 0.44f;
        float ts = Math.min(hh * 0.40f, dp(13) * ui());
        float tw = T.textWidth("返回", ts, false);
        float gp = hh * 0.20f;
        float start = r.centerX() - (isz + gp + tw) / 2f;
        T.icon(c, T.Icons.BACK, start + isz / 2f, r.centerY(), isz, fg);
        T.text(c, "返回", start + isz + gp, T.baseline(r, ts), ts, fg, false,
                android.graphics.Paint.Align.LEFT);
    }

    protected void layoutItems() {
        computeContent();
        float y = listTop;
        float h = btnH();
        float g = gap();
        for (int i = 0; i < items.size(); i++) {
            Btn b = items.get(i);
            float bh, w;
            if (b.note) {
                bh = noteHeight(b);
                w = contentW;
            } else if (b.slider) {
                bh = h * 1.30f;
                w = contentW;
            } else if (b.small) {
                bh = h * 0.62f;
                w = contentW * 0.62f;
            } else {
                bh = h;
                w = contentW;
            }
            float x = (b.small && !b.slider && !b.note) ? (W() - w) / 2f : contentX;
            b.baseW = w;
            b.baseH = bh;
            b.rect.set(x, y - scrollY, x + w, y - scrollY + bh);
            y += bh + (b.note ? g * 0.35f : g);
            b.radTop = b.radBot = -1f;
        }

        float total = y - listTop;
        float viewH = H() - listTop - dp(8) * ui() - bottomInset();
        maxScroll = Math.max(0, total - viewH);
        if (scrollY > maxScroll) scrollY = maxScroll;
        if (scrollY < 0) scrollY = 0;
        applyRoundMask();
        applyZoom();
    }

    /** 卡片圆角：一律完整胶囊。 */
    protected float cardRad(RectF r, Btn b) {
        return r.height() / 2f;
    }

    /** 圆屏安全区：靠近上下弧形边缘的条目按弦宽收窄。 */
    protected void applyRoundMask() {
        if (!roundLayout()) return;
        for (Btn b : items) {
            if (b.note || b.small || b.slider) continue;
            if (b.rect.top > H() || b.rect.bottom < 0) continue;
            float cy = b.rect.centerY();
            float dy = Math.abs(cy - H() / 2f);
            float r = Math.min(W(), H()) / 2f - dp(2);
            if (dy >= r) continue;
            float allow = circleHalfWidth(cy) * 2f;
            float minW = contentW * 0.58f;
            float w = Math.max(minW, Math.min(b.rect.width(), allow));
            if (w < b.rect.width() - 0.5f) {
                float cxx = W() / 2f;
                b.rect.set(cxx - w / 2f, b.rect.top, cxx + w / 2f, b.rect.bottom);
            }
        }
    }

    /**
     * 滚动时的纵深缩放：离视口中心越远，项目越小、越"退后"。
     * 静止时保留一档很轻的缩放，拖动 / 惯性时加大，松手后平滑回落。
     */
    protected void applyZoom() {
        if (Settings.listMotion == 1) {
            for (Btn b : items) {
                b.scale = 1f;
                b.scaleX = 1f;
            }
            return;
        }
        float viewH = Math.max(1f, H() - listTop);
        float centerY = listTop + viewH * 0.5f;
        float amt = 0.22f * zoomBoost;
        for (Btn b : items) {
            b.scale = 1f;
            b.scaleX = 1f;
            if (b.note) continue;
            if (maxScroll <= 0.5f) continue;
            float d = Math.abs(b.rect.centerY() - centerY) / (viewH * 0.5f);
            if (d > 1.25f) d = 1.25f;
            float k = (float) Math.pow(d, 1.7);
            // 只记比例，几何保持原样。缩放交给画布矩阵，条目不会被逐帧重排。
            b.scale = 1f - amt * k;
            b.scaleX = 1f - amt * 0.30f * k;
        }
    }

    protected float dp(float v) {
        return T.dp(v);
    }

    /** 缩放档位量化：字号只落在有限的十几档上，避免每帧产生新尺寸。 */
    private static float quantize(float v) {
        return Math.round(v * 40f) / 40f;
    }

    /** 列表底部需要给固定元素留的高度：返回键固定在最下方。 */
    protected float bottomInset() {
        // 没有返回键的页面（主菜单）不该为它留一条空白：那会在列表末尾
        // 凭空多出五六十像素的黑带，看起来像"内容没加载完"。
        return showBack ? backStripH() : dp(14) * ui();
    }

    /** 被图片选择等外部事件触发时重建内容。 */
    public void rebuild() {
    }

    /** 从系统页面（权限、设置）返回时刷新自己。默认什么也不做。 */
    public void onExternal() {
    }

    protected void invalidate() {
        app.invalidate();
    }

    /**
     * 统一的页面底：设置了主界面背景就铺满，否则纯黑。
     * 棋盘页自己用棋盘背景，不走这里。
     */
    protected void drawBase(Canvas c) {
        if (Bg.has(false)) Bg.draw(c, false, W(), H());
        else c.drawColor(T.BG);
    }

    protected void drawItems(Canvas c) {
        for (Btn b : items) {
            RectF r = b.rect;
            // 只按整屏粗筛，真正的裁切交给视口：边缘该露半张就露半张，
            // 上下由 ListScreen 的渐隐带负责收口，不在这里按"整卡"截断。
            if (r.bottom < listTop - dp(30) * ui() || r.top > H() + dp(30) * ui()) continue;
            drawBtn(c, b);
        }
    }


    /** 说明文字块的字号。 */
    protected float noteSize() {
        return dp(12.5f) * ui();
    }

    /** 说明文字块按内容自动换行后的高度（宽度变化时才重新折行）。 */
    protected float noteHeight(Btn b) {
        float ns = noteSize();
        float inner = Math.max(dp(90) * ui(), contentW - dp(18) * ui());
        if (b.noteLines == null || Math.abs(b.noteWrapW - inner) > 0.5f) {
            b.noteLines = T.wrap(b.text, ns, inner);
            b.noteWrapW = inner;
        }
        b.noteLineH = ns * 1.60f;
        return b.noteLines.size() * b.noteLineH + dp(6) * ui();
    }

    protected void drawNote(Canvas c, Btn b) {
        if (b.noteLines == null || b.noteLines.isEmpty()) return;
        float ns = noteSize();
        float x = b.rect.left + dp(9) * ui();
        float y = b.rect.top + dp(3) * ui() + ns;
        for (int i = 0; i < b.noteLines.size(); i++) {
            T.text(c, b.noteLines.get(i), x, y, ns, T.DIM, false,
                    android.graphics.Paint.Align.LEFT);
            y += b.noteLineH;
        }
    }

    /** 条目绘制入口：离屏位图缓存 + 画布矩阵缩放。 */
    protected void drawBtn(Canvas c, Btn b) {
        RectF r = b.rect;
        float pad = dp(10) * ui();
        if (r.bottom < listTop - pad || r.top > H() + pad) return;
        if (b.note) {
            drawNote(c, b);
            return;
        }
        if (b.slider) {
            drawSlider(c, b);
            return;
        }

        // 按压形变（MochiPressDeform）：按住的那一项缩小 4% 并朝手指微移，松手后弹簧回弹。
        // 朝手指那侧还会被轻轻拉长一点（最多约 2%），看起来像被"捏"了一下。
        if (b == pressBtn) {
            float ps = pressScale.value;
            float ox = pressOX.value, oy = pressOY.value;
            if (ps < 0.999f || Math.abs(ox) > 0.02f || Math.abs(oy) > 0.02f) {
                float sx = ps * (1f + Math.abs(ox) / Math.max(1f, r.width()) * 0.6f);
                float sy = ps * (1f + Math.abs(oy) / Math.max(1f, r.height()) * 0.6f);
                int sv = c.save();
                c.translate(r.centerX() + ox, r.centerY() + oy);
                c.scale(sx, sy);
                c.translate(-r.centerX(), -r.centerY());
                drawBtnBody(c, b, r);
                c.restoreToCount(sv);
                return;
            }
        }
        drawBtnBody(c, b, r);
    }

    /** 条目的实际绘制（按下高亮、滚动缩放、位图缓存）。外层 drawBtn 负责按压形变的画布变换。 */
    private void drawBtnBody(Canvas c, Btn b, RectF r) {
        boolean down = (b == pressed) && !moved && b.enabled;
        boolean zoomed = b.scale < 0.998f || b.scaleX < 0.998f;
        // 静止时直接画，保持 1:1 像素清晰；只有滚动中才走位图 + 矩阵
        if (!zoomed) {
            drawBtnRaw(c, b, r, down, true);
            return;
        }
        float bw = b.baseW > 1 ? b.baseW : r.width();
        float bh = b.baseH > 1 ? b.baseH : r.height();
        int w = Math.round(bw);
        int h = Math.round(bh);

        // 圆屏边缘会被弦宽收窄，尺寸对不上时直接画，避免位图被横向压扁
        boolean fits = Math.abs(r.width() - bw) <= 2.5f && Math.abs(r.height() - bh) <= 2.5f;
        if (!fits || w < 2 || h < 2 || (long) w * h > 700000L) {
            if (zoomed) {
                c.save();
                c.scale(b.scaleX, b.scale, r.centerX(), r.centerY());
            }
            drawBtnRaw(c, b, r, down, true);
            if (zoomed) c.restore();
            return;
        }

        // 位图只缓存内容，不依赖按下态（底和高光都在主画布直画）
        int fontKey = Math.round(T.fontScale * 1000f);
        int sig = b.text.hashCode();
        sig = sig * 31 + (b.value == null ? 0 : b.value.hashCode());
        sig = sig * 31 + (b.sub == null ? 0 : b.sub.hashCode());
        sig = sig * 31 + b.icon * 7 + (b.accent ? 13 : 0) + (b.enabled ? 29 : 0);
        if (b.bmp == null || b.bmpW != w || b.bmpH != h
                || b.bmpTheme != T.ACCENT || b.bmpFont != fontKey || b.bmpSig != sig) {
            if (b.bmp != null) b.bmp.recycle();
            b.bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
            b.bmpW = w;
            b.bmpH = h;
            b.bmpTheme = T.ACCENT;
            b.bmpFont = fontKey;
            b.bmpSig = sig;
            drawBtnRaw(new Canvas(b.bmp), b, new RectF(0, 0, w, h), false, false);
        }

        // 底直画在未缩放的屏幕矩形上，玻璃才能和背景对齐；缩放矩阵只作用于内容位图
        drawCardBg(c, b, r, down);
        if (zoomed) {
            c.save();
            c.scale(b.scaleX, b.scale, r.centerX(), r.centerY());
        }
        c.drawBitmap(b.bmp, null, r, bmpPaint());
        if (zoomed) c.restore();
    }

    private static Paint BMP;

    private static Paint bmpPaint() {
        if (BMP == null) {
            BMP = new Paint();
            BMP.setFilterBitmap(true);
            BMP.setAntiAlias(true);
            BMP.setDither(true);
        }
        return BMP;
    }

    /** 卡片底：玻璃或纯色。永远画在未缩放的屏幕矩形上——玻璃要对齐背后的内容。 */
    private void drawCardBg(Canvas c, Btn b, RectF r, boolean down) {
        float rad = cardRad(r, b);
        boolean split = b.radTop >= 0f && b.radBot >= 0f;
        float rt = split ? b.radTop : rad;
        float rb = split ? b.radBot : rad;
        if (Settings.glassOn && !b.accent) {
            // 毛玻璃：底下透出同一块背景，位置对齐，不会有一圈接缝
            if (split) Bg.glass(c, r, b.radTop, b.radBot);
            else Bg.glass(c, r, rad);
            if (down) {
                if (split) T.roundRectSplit(c, r, b.radTop, b.radBot, 0x33FFFFFF);
                else T.roundRect(c, r, rad, 0x33FFFFFF);
            }
        } else {
            int bg;
            if (b.accent) bg = down ? T.ACCENT_BG_DOWN : T.ACCENT_BG;
            else bg = down ? T.CARD_DOWN : (b.small ? T.CARD_SOFT : T.CARD);
            if (split) T.roundRectSplit(c, r, b.radTop, b.radBot, bg);
            else T.roundRect(c, r, rad, bg);
        }
    }

    /** 把条目画到给定矩形里：可指向屏幕，也可指向离屏位图。 */
    protected void drawBtnRaw(Canvas c, Btn b, RectF r, boolean down, boolean onScreen) {
        // 底只画在屏幕上；离屏位图只承载内容（文字/图标），底由主画布直画。
        // 否则滚动中位图退化为纯色、停下又变回玻璃，看起来就是一闪一闪。
        if (onScreen) drawCardBg(c, b, r, down);

        int alpha = b.enabled ? 255 : 90;
        int tcol = b.accent ? 0xFFE8F0FF : T.TEXT;
        tcol = (tcol & 0x00FFFFFF) | (alpha << 24);

        // 排版判断一律按「缩放前」的尺寸算。用缩放后的宽度会导致滚动中
        // 刚跨过阈值就突然隐藏图标、文字左移，看起来就是闪一下。
        float baseW = b.baseW > 0 ? b.baseW : r.width();
        float baseH = b.baseH > 0 ? b.baseH : r.height();
        float ts = b.small ? textSize() * 0.80f : textSize();
        if (baseW < T.dp(300)) ts *= 0.86f;
        float iconSize = b.small ? baseH * 0.46f : baseH * 0.40f;

        boolean narrow = baseW < T.dp(180);
        boolean tiny = baseW < contentW * 0.74f;

        float valueWBase = 0;
        float vs = b.small ? ts * 0.9f : ts * 0.86f;
        if (b.value != null && !tiny) {
            float maxVBase = baseW * 0.46f;
            String val = cachedValue(b, vs, Math.max(vs * 2f, maxVBase - baseH * 0.34f));
            valueWBase = Math.min(maxVBase, T.textWidth(val, vs, false) + baseH * 0.34f);
            T.text(c, val, r.right - r.height() * 0.5f, T.baseline(r, vs), vs,
                    (T.SUB & 0x00FFFFFF) | (alpha << 24), false, android.graphics.Paint.Align.RIGHT);
        }

        String label;
        if (b.icon != 0 && !narrow) {
            float ix = r.left + r.height() * 0.50f;
            int ic = (b.iconColor != 0 ? b.iconColor : (b.accent ? 0xFFDCE8FF : 0xFFD8D8DC));
            ic = (ic & 0x00FFFFFF) | (alpha << 24);
            AppIcons.draw(c, b.icon, ix, r.centerY(), iconSize, ic);
            float tx = ix + iconSize * 1.12f;
            float maxText = baseW - baseH * 0.50f - iconSize * 1.12f - baseH * 0.42f - valueWBase;
            label = cachedLabel(b, ts, Math.max(ts * 2f, maxText));
            T.text(c, label, tx, T.baseline(r, ts), ts, tcol, b.accent,
                    android.graphics.Paint.Align.LEFT);
        } else if (b.icon != 0) {
            float tx = r.left + r.height() * 0.50f;
            float maxText = baseW - baseH * 0.92f - valueWBase;
            label = cachedLabel(b, ts, Math.max(ts * 2f, maxText));
            T.text(c, label, tx, T.baseline(r, ts), ts, tcol, b.accent,
                    android.graphics.Paint.Align.LEFT);
        } else if (b.value != null) {
            // 没有图标但有右侧数值：文字靠左，避免和数值叠在一起
            float tx = r.left + r.height() * 0.46f;
            float maxText = baseW - baseH * 0.88f - valueWBase;
            label = cachedLabel(b, ts, Math.max(ts * 2f, maxText));
            T.text(c, label, tx, T.baseline(r, ts), ts, tcol, b.accent,
                    android.graphics.Paint.Align.LEFT);
        } else {
            float maxText = baseW - baseH * 0.8f - valueWBase;
            label = cachedLabel(b, ts, Math.max(ts * 2f, maxText));
            T.text(c, label, r.centerX(), T.baseline(r, ts), ts, tcol, b.accent,
                    android.graphics.Paint.Align.CENTER);
        }

        if (b.sub != null) {
            float ss = ts * 0.62f;
            T.text(c, b.sub, r.right - r.height() * 0.5f, r.centerY() + ss * 0.35f, ss,
                    (T.DIM & 0x00FFFFFF) | (alpha << 24), false, android.graphics.Paint.Align.RIGHT);
        }
    }

    /** 省略结果缓存：只有字号档位 / 可用宽度 / 文本本身变化时才重新二分测量。 */
    private String cachedLabel(Btn b, float ts, float maxText) {
        if (b.labelCache != null && b.labelSrc == b.text
                && b.labelTs == ts && Math.abs(b.labelMax - maxText) < 0.5f) {
            return b.labelCache;
        }
        b.labelCache = T.ellipsize(b.text, ts, b.accent, maxText);
        b.labelSrc = b.text;
        b.labelTs = ts;
        b.labelMax = maxText;
        return b.labelCache;
    }

    private String cachedValue(Btn b, float ts, float maxText) {
        if (b.valueCache != null && b.valueSrc == b.value
                && b.valueTs == ts && Math.abs(b.valueMax - maxText) < 0.5f) {
            return b.valueCache;
        }
        b.valueCache = T.ellipsize(b.value, ts, false, maxText);
        b.valueSrc = b.value;
        b.valueTs = ts;
        b.valueMax = maxText;
        return b.valueCache;
    }

    protected void drawSlider(Canvas c, Btn b) {
        RectF r = b.rect;
        T.pill(c, r, T.CARD_SOFT);
        float ts = textSize() * 0.82f;
        float pad = r.height() * 0.30f;
        T.text(c, b.text, r.left + pad, r.top + r.height() * 0.40f, ts, T.TEXT, false,
                android.graphics.Paint.Align.LEFT);
        String v = ((int) b.sVal) + b.unit;
        T.text(c, v, r.right - pad, r.top + r.height() * 0.40f, ts * 0.95f, T.ACCENT, true,
                android.graphics.Paint.Align.RIGHT);

        float ty = r.bottom - r.height() * 0.26f;
        float x0 = r.left + pad, x1 = r.right - pad;
        T.roundRect(c, new RectF(x0, ty - dp(2f), x1, ty + dp(2f)), dp(3), 0xFF3C3C42);
        float t = (b.sVal - b.sMin) / Math.max(1e-3f, b.sMax - b.sMin);
        t = Math.max(0f, Math.min(1f, t));
        float xm = x0 + (x1 - x0) * t;
        T.roundRect(c, new RectF(x0, ty - dp(2f), xm, ty + dp(2f)), dp(3), T.ACCENT);
        T.circle(c, xm, ty, dp(5.2f) * ui(), T.ACCENT);
    }

    protected void drawScrollBar(Canvas c) {
        if (!barGeometry()) return;
        // 抓住时加粗提亮：3.5dp 的细条被按住了得看得出来
        float w = barDrag ? dp(6.5f) : dp(3.5f);
        int alpha = barDrag ? 255 : scrollAlpha;
        if (roundLayout()) {
            // 圆屏：进度条沿右边缘弧线分布，跟随屏幕曲率
            T.scrollBarArc(c, W() / 2f, H() / 2f, barR, barAng, barSweep, alpha, w);
        } else {
            T.scrollBar(c, W() - dp(6), barTop, barLen, alpha, w);
        }
    }

    /**
     * 算进度条几何，返回 false 表示这页不需要滚动条。
     *
     * 绘制和触摸命中都走这里：两边各算一套的话，热区迟早会和画出来的位置对不上。
     * 视觉宽度只有 3.5dp，热区靠 {@link #grabBar} 放大到 26dp / 18dp 环带。
     */
    protected boolean barGeometry() {
        if (maxScroll <= 0) return false;
        barViewH = H() - listTop - dp(10) - bottomInset();
        if (barViewH <= 1f) return false;
        float frac = barViewH / (barViewH + maxScroll);
        barLen = Math.max(dp(36), barViewH * frac);
        float p = Math.max(0f, Math.min(1f, scrollY / maxScroll));
        if (roundLayout()) {
            barR = Math.min(W(), H()) / 2f - dp(13) * ui();
            barSweep = Math.max(9f, BAR_ARC_TOTAL * (barLen / barViewH));
            barAng = -66f + p * (BAR_ARC_TOTAL - barSweep);
        } else {
            barTop = listTop + (barViewH - barLen) * p;
        }
        return true;
    }

    /** 按下点是否压在进度条上；压上了就进入拖拽态并记下抓握偏移。 */
    private boolean grabBar(float x, float y) {
        if (!barGeometry()) return false;
        if (roundLayout()) {
            float dx = x - W() / 2f, dy = y - H() / 2f;
            float rr = (float) Math.sqrt(dx * dx + dy * dy);
            // 环带热区：视觉 3.5dp，实际给到 ±18dp，手指粗也能按住。
            // 热区跟着 density 走但不跟字号走——手指粗细和字号没关系
            if (Math.abs(rr - barR) > dp(18)) return false;
            float a = (float) Math.toDegrees(Math.atan2(dy, dx));
            if (a < barAng - 8f || a > barAng + barSweep + 8f) return false;
            barGrabAng = a - barAng;
        } else {
            if (x < W() - dp(26)) return false;
            if (y < barTop - dp(10) || y > barTop + barLen + dp(10)) return false;
            barGrabY = y - barTop;
        }
        barDrag = true;
        velocity = 0;
        crownVel = 0;
        scrollAlpha = 255;
        Sfx.tap();
        invalidate();
        return true;
    }

    /** 拖进度条：手指到哪，滚动位置就跟到哪。 */
    private void dragBar(float x, float y) {
        if (!barGeometry()) return;
        float p;
        if (roundLayout()) {
            float dx = x - W() / 2f, dy = y - H() / 2f;
            // 手指滑到圆心附近时角度会乱跳，这段距离内保持上一次的位置
            if (Math.sqrt(dx * dx + dy * dy) < barR * 0.45f) return;
            float a = (float) Math.toDegrees(Math.atan2(dy, dx)) - barGrabAng;
            p = (a + 66f) / Math.max(1f, BAR_ARC_TOTAL - barSweep);
        } else {
            p = (y - barGrabY - listTop) / Math.max(1f, barViewH - barLen);
        }
        setScrollP(p);
    }

    /** 按比例定位滚动位置（0 = 顶，1 = 底）。 */
    protected void setScrollP(float p) {
        p = Math.max(0f, Math.min(1f, p));
        float ny = p * maxScroll;
        if (Math.abs(ny - scrollY) < 0.5f) return;
        scrollY = ny;
        velocity = 0;
        crownVel = 0;
        scrollAlpha = 255;
        invalidate();
    }

    protected int findByPoint(float x, float y) {
        // 只在可视区域内判定：滚出屏幕 / 被底部返回键挡住的部分不响应
        if (y < listTop - dp(2) * ui() || y > H() - bottomInset()) return -1;
        for (int i = 0; i < items.size(); i++) {
            Btn b = items.get(i);
            if (b.enabled && b.rect.contains(x, y)) return i;
        }
        return -1;
    }

    /** 双指捏合开始：span 为两指间距，(fx, fy) 为两指中点。默认不处理。 */
    public boolean onPinchStart(float fx, float fy, float span) {
        return false;
    }

    /** 双指捏合进行中：span 为当前两指间距。 */
    public void onPinch(float span, float fx, float fy) {
    }

    /** 任一手指抬起，捏合结束。 */
    public void onPinchEnd() {
    }

    /** 统一触摸处理：返回键、滑轨、按下高亮、拖动滚动、抬起触发。 */
    public boolean onTouch(int action, float x, float y) {
        long now = evTime > 0 ? evTime : android.os.SystemClock.uptimeMillis();
        if (action == 0) { // down
            downX = x;
            downY = y;
            downY0 = y;
            touchX = x;
            touchY = y;
            lastMoveT = now;
            moved = false;
            dragging = false;
            velocity = 0;
            crownVel = 0;
            pressed = null;
            holdFired = false;
            backDown = hitBack(x, y);
            if (backDown) {
                invalidate();
                return true;
            }
            // 进度条压在卡片右端，必须比列表项先判定，否则永远抢不到
            if (grabBar(x, y)) return true;
            int i = findByPoint(x, y);
            Btn hit = i >= 0 ? items.get(i) : null;
            if (hit != null && hit.slider) {
                sliderDrag = hit;
                setSlider(hit, x);
                return true;
            }
            pressed = hit;
            if (pressed != null) pressed.confirm = false;
            startPress(hit);
            startHold(pressed);
            return true;
        } else if (action == 1) { // move
            touchX = x;
            touchY = y;
            if (backDown) {
                if (!hitBack(x, y)) {
                    backDown = false;
                    invalidate();
                }
                return true;
            }
            if (barDrag) {
                dragBar(x, y);
                return true;
            }
            if (sliderDrag != null) {
                setSlider(sliderDrag, x);
                return true;
            }
            float totX = x - downX, totY = y - downY0;
            // moved 只管"这次手势还算不算点击"：任何方向超过 5dp 就不算。
            // 以前只在纵向占优时才置位，于是横着划一大段再抬手，卡片照样被点开。
            if (!moved && (Math.abs(totY) > dp(5) || Math.abs(totX) > dp(5))) {
                moved = true;
                if (pressed != null) pressed.confirm = false;
                cancelHold();
            }
            // 滚动只在纵向为主时启动；阈值用累计位移，斜着起手也能滑起来。
            // 系数取 0.7 而不是 1.0：和竖直方向差 35° 以内都算"想上下滑"。
            if (!dragging && maxScroll > 0
                    && Math.abs(totY) > dp(5)
                    && Math.abs(totY) > Math.abs(totX) * 0.7f) {
                dragging = true;
                // 从判定成立这一帧开始测速：手指可能先按了半秒才动，
                // 拿按下时刻当基准会把第一段速度除成 0。
                lastMoveT = now;
                downY = y;
                // 回弹到一半又被按住：收起越界位移，直接开始新的拖动
                over = 0f;
                overVel = 0f;
                overDir = 0;
                overPull = 0f;
            }
            if (dragging) {
                float d = y - downY;
                // 单帧跳了三分之一个屏：只可能是第二根手指抬起后坐标系从这根手指
                // 换到了另一根（POINTER_UP 后 pointer 0 会突变）。当重新锚定处理，
                // 否则列表会瞬间弹出去一大截，还带着一个离谱的速度。
                if (Math.abs(d) > H() * 0.34f) {
                    downY = y;
                    lastMoveT = now;
                    velocity = 0;
                    return true;
                }
                if (motionOn() && maxScroll > 0.5f) {
                    dragScroll(d);
                } else {
                    scrollY -= d;
                    if (scrollY < 0) scrollY = 0;
                    if (scrollY > maxScroll) scrollY = maxScroll;
                }
                downY = y;
                if (Math.abs(d) >= 0.5f) {
                    // dt 夹在 4~48ms：历史点间隔可能只有 2ms，除下去速度会炸；
                    // 卡顿时又不能让速度一帧跌落太多。
                    float dt = Math.max(4f, Math.min(48f, now - lastMoveT));
                    velocity = -(d / dt) * 16f;
                    lastMoveT = now;
                    if (Math.abs(velocity) > 90f) velocity = velocity > 0 ? 90f : -90f;
                } else {
                    // 手指停住但系统还在发同一坐标的 MOVE：速度跟着时间衰减，
                    // 而不是停在最后一次"有位移"的值上。
                    long idle = now - lastMoveT;
                    if (idle > 40) velocity *= 0.5f;
                }
                scrollAlpha = 255;
            }
            return true;
        } else if (action == 2) { // up
            if (barDrag) {
                dragBar(x, y);
                barDrag = false;
                invalidate();
                return true;
            }
            if (sliderDrag != null) {
                Btn b = sliderDrag;
                sliderDrag = null;
                setSlider(b, x);
                if (b.onRelease != null) b.onRelease.run();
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
            // 不可滚动的页面上，横竖挪几像素很常见（手抖），不该因此吞掉点击；
            // 可滚动的页面上只要进过拖动状态就一律不算点击。
            boolean tiny = Math.abs(x - downX) < dp(10)
                    && Math.abs(y - downY0) < dp(10);
            cancelHold();
            // 长按已经触发过：抬手就当"这一下用掉了"，不再重复执行点击
            boolean tap = !holdFired && pressed != null && pressed.enabled
                    && pressed.rect.contains(x, y)
                    && (!moved || (maxScroll <= 0.5f && tiny));
            if (tap) {
                Btn b = pressed;
                pressed = null;
                if (b.action != null) b.action.run();
                return true;
            }
            pressed = null;
            // 抬手必须复位：否则 update() 里 "!dragging" 永远为假，惯性滚动不会启动，
            // 列表就会变成"手指一松立刻停住"。
            dragging = false;
            // 越界时松手：不甩，交给 update() 的弹簧把 over 拉回 0
            if (overDir != 0) {
                overDir = 0;
                overPull = 0f;
                overVel = 0f;
                velocity = 0f;
            }
            // 停手超过 80ms 才抬手：说明是"按住不动然后松开"，不该再甩出去。
            // 这条判断以前没有，导致停住半秒松手列表还会飘一段。
            if (now - lastMoveT > 80) velocity = 0;
            // 不吸附、不归位：松手就是松手，速度交给惯性自己衰减。
            if (Math.abs(velocity) < 0.35f) velocity = 0;
            return true;
        } else if (action == 3) { // cancel
            backDown = false;
            pressed = null;
            sliderDrag = null;
            barDrag = false;
            dragging = false;
            velocity = 0;
            overDir = 0;
            overPull = 0f;
            overVel = 0f;
            cancelHold();
            return true;
        }
        return false;
    }

    /** 按下条目：挂一个 0.55 秒的长按任务。 */
    private void startHold(final Btn b) {
        cancelHold();
        if (b == null || b.hold == null || !b.enabled) return;
        holdBtn = b;
        holdFired = false;
        holdTask = () -> {
            holdTask = null;
            if (pressed != holdBtn || moved) return;
            holdFired = true;
            Sfx.buzz(18);
            try {
                holdBtn.hold.run();
            } catch (Throwable ignored) {
            }
            invalidate();
        };
        UI.postDelayed(holdTask, 550);
    }

    private void cancelHold() {
        if (holdTask != null) {
            UI.removeCallbacks(holdTask);
            holdTask = null;
            holdBtn = null;
        }
    }

    private void setSlider(Btn b, float x) {
        float pad = b.rect.height() * 0.30f;
        float x0 = b.rect.left + pad, x1 = b.rect.right - pad;
        float t = (x - x0) / Math.max(1f, x1 - x0);
        t = Math.max(0f, Math.min(1f, t));
        float v = b.sMin + (b.sMax - b.sMin) * t;
        b.sVal = Math.round(v);
        if (b.onChange != null) b.onChange.run();
        invalidate();
    }

    /**
     * 表冠旋转：当速度冲量用，不当位移用。
     *
     * <p>一格给 {@link #CROWN_STEP_DP} 的"总行程"，摊到若干帧里滑完：冲量 / (1 - 衰减)
     * 正好等于每格行程，所以转 N 格的总距离仍然是 N × 42dp，但画面是连续滑过去的，
     * 不会出现"挪一格、停一下、再挪一格"。转得快要连击，冲量叠加后自然滑得更远。</p>
     */
    public void onCrown(float notches) {
        crownAt = android.os.SystemClock.uptimeMillis();
        scrollAlpha = 255;
        if (maxScroll <= 0.5f) return;
        crownVel += notches * (CROWN_STEP_DP * (1f - CROWN_DECAY)) * T.dp(1f) * ui();
        float cap = dp(20) * ui();
        if (crownVel > cap) crownVel = cap;
        if (crownVel < -cap) crownVel = -cap;
        zoomBoost = Math.max(zoomBoost, 0.55f);
        invalidate();
    }

    /** 表冠一格的总行程（dp）。 */
    private static final float CROWN_STEP_DP = 42f;
    /** 表冠速度每帧衰减比例：越大滑得越远、尾巴越长。 */
    private static final float CROWN_DECAY = 0.90f;

    /** 离开页面时释放离屏位图，避免栈里多个页面长期占内存。 */
    void release() {
        for (Btn b : items) {
            if (b.bmp != null) {
                b.bmp.recycle();
                b.bmp = null;
                b.bmpW = -1;
                b.bmpH = -1;
            }
        }
    }

    public void update() {
        long now = android.os.SystemClock.uptimeMillis();
        float dt = lastTick == 0 ? 16.67f : Math.max(4f, Math.min(48f, now - lastTick));
        lastTick = now;
        // 按真实帧间隔归一化：掉帧时惯性 / 缩放不会突然变慢或跳变
        float step = dt / 16.67f;

        if (!dragging && Math.abs(velocity) > 0.2f) {
            scrollY += velocity * step;
            velocity *= (float) Math.pow(0.945f, step);
            if (Math.abs(velocity) < 0.35f) velocity = 0;
            if (scrollY < 0) {
                scrollY = 0;
                // 甩到顶：剩余速度转成越界冲量，列表轻撞一下再被弹簧拉回
                if (motionOn() && overDir == 0 && Math.abs(velocity) > 4f) overVel = -velocity * 22f;
                velocity = 0;
            }
            if (scrollY > maxScroll) {
                scrollY = maxScroll;
                if (motionOn() && overDir == 0 && Math.abs(velocity) > 4f) overVel = -velocity * 22f;
                velocity = 0;
            }
            scrollAlpha = 255;
        } else if (!dragging) {
            velocity = 0;
        }
        // 拖进度条时一直亮着：手指按着却淡出会显得没抓住
        if (dragging || barDrag) scrollAlpha = 255;
        else if (scrollAlpha > 0) scrollAlpha = Math.max(0, scrollAlpha - Math.round(9 * step));

        // 表冠：冲量按帧衰减，和手指甩出去是同一套连续运动
        if (!dragging && Math.abs(crownVel) > 0.15f) {
            scrollY += crownVel * step;
            crownVel *= (float) Math.pow(CROWN_DECAY, step);
            if (Math.abs(crownVel) < 0.15f) crownVel = 0;
            if (scrollY < 0) {
                scrollY = 0;
                crownVel = 0;
            }
            if (scrollY > maxScroll) {
                scrollY = maxScroll;
                crownVel = 0;
            }
            scrollAlpha = 255;
        }

        // 滚动缩放强度平滑跟随；松手后回正要比进入快，才不拖沓
        boolean active = dragging || barDrag || Math.abs(velocity) > 0.8f
                || now - crownAt < 280 || Math.abs(crownVel) > 0.3f;
        float target = active ? 1f : 0f;
        float tau = target > zoomBoost ? 70f : 42f;
        float k = 1f - (float) Math.exp(-dt / tau);
        zoomBoost += (target - zoomBoost) * k;
        if (Math.abs(target - zoomBoost) < 0.004f) zoomBoost = target;

        // 越界回弹：松手 / 撞边后，over 由弹簧拉回 0（0.36s，阻尼 0.70，末端带一点过冲）
        if (!dragging && overDir == 0 && (Math.abs(over) > 0.03f || Math.abs(overVel) > 0.5f)) {
            overAxis.value = over;
            overAxis.vel = overVel;
            overAxis.step(0f, 0.36f, 0.70f, dt / 1000f);
            over = overAxis.value;
            overVel = overAxis.vel;
            if (Math.abs(over) < 0.05f && Math.abs(overVel) < 1f) {
                over = 0f;
                overVel = 0f;
            }
        }

        // 按压形变：缩放弹簧 0.24s/0.62，位移弹簧 0.30s/0.70（与 mochi 的 MochiPressDeform 一致）
        if (pressBtn != null) {
            boolean held = pressBtn == pressed && !moved && pressBtn.enabled;
            float dtSec = dt / 1000f;
            float tx = 0f, ty = 0f;
            if (held) {
                float hw = Math.max(1f, pressBtn.rect.width() * 0.5f);
                float hh = Math.max(1f, pressBtn.rect.height() * 0.5f);
                float follow = dp(3f) * ui();
                tx = follow * (float) Math.tanh((touchX - pressBtn.rect.centerX()) / hw);
                ty = follow * (float) Math.tanh((touchY - pressBtn.rect.centerY()) / hh);
            }
            pressScale.step(held ? PRESS_SCALE : 1f, 0.24f, 0.62f, dtSec);
            pressOX.step(tx, 0.30f, 0.70f, dtSec);
            pressOY.step(ty, 0.30f, 0.70f, dtSec);
            if (!held
                    && pressScale.value > 0.9995f && Math.abs(pressScale.vel) < 0.05f
                    && Math.abs(pressOX.value) < 0.05f && Math.abs(pressOY.value) < 0.05f
                    && Math.abs(pressOX.vel) < 2f && Math.abs(pressOY.vel) < 2f) {
                pressBtn = null;
                pressScale.snap(1f);
                pressOX.snap(0f);
                pressOY.snap(0f);
            }
        }
    }

    /** 按压缩放到多少（mochi 的 MochiPressDefaults.Scale）。 */
    private static final float PRESS_SCALE = 0.96f;

    /** 列表动效是否开启：「简洁」模式（最省）下不做按压形变与越界回弹。 */
    protected boolean motionOn() {
        return Settings.listMotion != 1;
    }

    /** 开始一次按压形变：只有可点的条目才形变。 */
    private void startPress(Btn hit) {
        if (!motionOn() || hit == null || !hit.enabled || hit.note || hit.slider) {
            return;
        }
        pressBtn = hit;
        pressScale.snap(1f);
        pressOX.snap(0f);
        pressOY.snap(0f);
    }

    /** 列表视口高度：橡皮筋公式里的 dimension。 */
    private float overDim() {
        return Math.max(1f, H() - listTop);
    }

    /** 越界最多走多远：只逼近不会达到。 */
    private float overMax() {
        return Math.min(overDim() * 0.30f, dp(72) * ui());
    }

    /**
     * 带橡皮筋的拖动：在 [0, maxScroll] 内 1:1 跟手，拖出边界后越远越拉不动。
     * 顶部越界 overDir=+1、底部 -1；松手后由 update() 的弹簧把 over 拉回 0。
     */
    private void dragScroll(float d) {
        if (overDir == 0) {
            float ny = scrollY - d;
            if (ny < 0f) {
                overDir = 1;
                overPull = -ny;
                scrollY = 0f;
            } else if (ny > maxScroll) {
                overDir = -1;
                overPull = ny - maxScroll;
                scrollY = maxScroll;
            } else {
                scrollY = ny;
                over = 0f;
                overVel = 0f;
                return;
            }
            over = overDir * Spring.rubber(overPull, overDim(), overMax());
            overVel = 0f;
        } else {
            overPull += d * overDir;
            if (overPull <= 0f) {
                // 回拖回到边界内：收起越界位移，后面的位移交给正常滚动
                overDir = 0;
                overPull = 0f;
                over = 0f;
                overVel = 0f;
            } else {
                over = overDir * Spring.rubber(overPull, overDim(), overMax());
            }
        }
    }

    private long lastTick = 0;

    private long confirmAt = 0;
    private String confirmKey = "";

    /** 二次确认：同一个 key 在 2.5 秒内点两次才返回 true。 */
    protected boolean confirmTwice(String key) {
        long now = System.currentTimeMillis();
        if (confirmAt > 0 && now - confirmAt < 2500 && key.equals(confirmKey)) {
            confirmAt = 0;
            confirmKey = "";
            return true;
        }
        confirmAt = now;
        confirmKey = key;
        return false;
    }

    public abstract void draw(Canvas c);
}
