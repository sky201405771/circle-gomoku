package com.circle.gomoku;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;

/** 通用胶囊列表页：标题 + 副标题 + 可滚动列表。 */
public class ListScreen extends Screen {

    public ListScreen(RootView app, String title, String subtitle) {
        super(app);
        this.title = title;
        this.subtitle = subtitle;
        showBack = true;
    }

    protected void build() {
    }

    public void rebuild() {
        items.clear();
        build();
        layoutItems();
        app.notifyUi();
    }

    /** Compose 渲染器读取的条目列表（旧画布布局不再参与）。 */
    public java.util.List<Btn> navItems() {
        return items;
    }

    @Override
    public void onShow() {
        rebuild();
    }

    protected Btn add(String text, int icon, Runnable r) {
        Btn b = new Btn(text, icon, r);
        items.add(b);
        return b;
    }

    protected Btn addSmall(String text, int icon, Runnable r) {
        Btn b = new Btn(text, icon, r);
        b.small = true;
        items.add(b);
        return b;
    }

    /** 说明文字块：自动换行、不可点击，用来写长一点的提示。 */
    protected Btn note(String text) {
        Btn b = new Btn(text, 0, null);
        b.note = true;
        b.enabled = false;
        items.add(b);
        return b;
    }

    /** 是否绘制主界面背景。默认所有非棋盘页都用同一张。 */
    protected boolean useBg() {
        return true;
    }

    public void draw(Canvas c) {
        if (useBg()) drawBase(c);
        else c.drawColor(T.BG);
        layoutItems();
        float top = listTop, bot = H() - bottomInset();
        // 列表画进独立图层，收尾时用两段渐隐把"被视口切掉一半的卡片"化掉。
        // 直接硬裁的话，滚到一半的卡片会留下一条平底边，文字也会被切一半。
        int sv = c.saveLayer(0, top, W(), bot, null);
        c.clipRect(0, top, W(), bot);
        // 越界回弹：整列内容跟着 over 一起偏移，顶部越界时露出底色、底部越界时沉下去
        if (Math.abs(over) > 0.01f) {
            c.save();
            c.translate(0, over);
            drawItems(c);
            c.restore();
        } else {
            drawItems(c);
        }
        drawEdgeFade(c, top, bot);
        c.restoreToCount(sv);
        drawScrollBar(c);
        layoutHeader(c);
        drawBack(c);
    }

    /**
     * 上下边缘渐隐。只在"确实有内容被挡在视口外"时出现：
     * 已经滚到顶就没有上渐隐，滚到底就没有下渐隐，静止在顶端时第一张卡片不会被压暗。
     */
    private void drawEdgeFade(Canvas c, float top, float bot) {
        float ramp = Math.max(1f, dp(26) * ui());
        float up = scrollY / ramp;
        if (up > 0.01f) {
            fade(c, top, top + dp(30) * ui(), Math.min(1f, up) * 255f, 0f, true);
        }
        float down = maxScroll <= 0.5f ? 0f : (maxScroll - scrollY) / ramp;
        if (down > 0.01f) {
            fade(c, bot - dp(16) * ui(), bot, 0f, Math.min(1f, down) * 255f, false);
        }
    }

    private static final Paint EDGE = new Paint();
    private static PorterDuffXfermode DST_OUT;

    /**
     * 一条渐变带：外沿 alpha 为 a0、内沿为 a1，用 DST_OUT 把卡片擦成透明。
     *
     * <p>贴边那一侧先补一道 2px 实心擦除：裁剪边界是亚像素位置，只靠渐变的话
     * 第一行像素只擦掉一部分，会留下一条很细的亮线。</p>
     */
    private void fade(Canvas c, float y0, float y1, float a0, float a1, boolean atTop) {
        if (y1 - y0 < 1f) return;
        if (DST_OUT == null) DST_OUT = new PorterDuffXfermode(PorterDuff.Mode.DST_OUT);
        Paint p = EDGE;
        p.reset();
        p.setAntiAlias(false);
        p.setXfermode(DST_OUT);
        p.setColor(0xFF000000);
        if (atTop) c.drawRect(0, y0 - dp(2) * ui(), W(), y0 + dp(1) * ui(), p);
        else c.drawRect(0, y1 - dp(1) * ui(), W(), y1 + dp(2) * ui(), p);

        p.setAntiAlias(true);
        p.setShader(new LinearGradient(0, y0, 0, y1,
                gray(a0), gray(a1), Shader.TileMode.CLAMP));
        c.drawRect(0, y0, W(), y1, p);
        p.setXfermode(null);
        p.setShader(null);
    }

    private static int gray(float a) {
        int al = Math.max(0, Math.min(255, Math.round(a)));
        return al << 24;
    }

    protected void sectionLabel(Canvas c, String s, float y) {
        float ts = dp(12) * ui();
        T.text(c, s, contentX + dp(8) * ui(), y, ts, T.DIM, false, Paint.Align.LEFT);
    }

    /** 触发一次返回（供子类按钮使用）。 */
    protected void back() {
        app.pop();
    }

    protected RectF rect() {
        return new RectF();
    }
}
