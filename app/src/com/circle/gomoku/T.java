package com.circle.gomoku;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

/** 视觉规范与绘制小工具。整体语言：纯黑底 + 深灰胶囊 + 浅蓝标题。 */
public class T {

    public static float density = 2f;

    public static final int BG = 0xFF000000;
    public static final int CARD = 0xFF26262A;
    public static final int CARD_DOWN = 0xFF3A3A40;
    public static final int CARD_SOFT = 0xFF161618;
    public static final int TEXT = 0xFFFFFFFF;
    public static final int SUB = 0xFF9A9AA0;
    public static final int DIM = 0xFF6E6E74;
    public static int ACCENT = 0xFFA8C7FA;
    public static int ACCENT_BG = 0xFF2B3F62;
    public static int ACCENT_BG_DOWN = 0xFF3D5A8A;
    public static final int LINE = 0xFF2A2A2E;
    public static final int GOOD = 0xFF81C995;
    public static final int WARN = 0xFFFDD663;
    public static final int BAD = 0xFFF28B82;

    public static final Typeface LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL);
    public static final Typeface REG = Typeface.create("sans-serif", Typeface.NORMAL);
    public static final Typeface MED = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    public static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);

    /** 全局字体缩放（0.80 ~ 1.40），在 Settings 里调节。 */
    public static float fontScale = 1f;
    /** 全局字重：0 细 / 1 常规 / 2 中粗 / 3 粗。 */
    public static int weight = 1;

    /** 按当前字重档位取字体。 */
    public static Typeface face(boolean bold) {
        switch (weight) {
            case 0:
                return bold ? REG : LIGHT;
            case 2:
                return bold ? BOLD : MED;
            case 3:
                return BOLD;
            default:
                return bold ? MED : REG;
        }
    }

    /**
     * 实际绘制字号：取整到整数像素。
     * 滚动缩放时字号每帧都在变，小数尺寸会让字形缓存全部失效、每帧重新栅格化，
     * 取整后同一档尺寸能复用缓存，滑动才不卡。
     */
    public static float fs(float size) {
        float px = size * fontScale;
        return px < 1f ? 1f : Math.round(px);
    }

    private static final Paint P = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF R = new RectF();
    private static final Path PATH = new Path();

    public static float dp(float v) {
        return v * density;
    }

    public static int dpi(float v) {
        return Math.round(v * density);
    }

    public static void reset(Paint p) {
        p.reset();
        p.setAntiAlias(true);
        p.setDither(true);
    }

    public static void fill(Canvas c, RectF r, int color) {
        reset(P);
        P.setStyle(Paint.Style.FILL);
        P.setColor(color);
        c.drawRect(r, P);
    }

    public static void roundRect(Canvas c, RectF r, float rad, int color) {
        reset(P);
        P.setStyle(Paint.Style.FILL);
        P.setColor(color);
        c.drawRoundRect(r, rad, rad, P);
    }

    private static final float[] RADII = new float[8];
    private static final Path RPATH = new Path();

    /** 上下圆角不同：通栏卡片整列首尾圆、中间方。 */
    public static void roundRectSplit(Canvas c, RectF r, float rt, float rb, int color) {
        RADII[0] = RADII[1] = RADII[2] = RADII[3] = rt;
        RADII[4] = RADII[5] = RADII[6] = RADII[7] = rb;
        RPATH.reset();
        RPATH.addRoundRect(r, RADII, Path.Direction.CW);
        reset(P);
        P.setStyle(Paint.Style.FILL);
        P.setColor(color);
        c.drawPath(RPATH, P);
    }

    public static Path splitPath(RectF r, float rt, float rb, Path out) {
        RADII[0] = RADII[1] = RADII[2] = RADII[3] = rt;
        RADII[4] = RADII[5] = RADII[6] = RADII[7] = rb;
        out.reset();
        out.addRoundRect(r, RADII, Path.Direction.CW);
        return out;
    }

    public static void strokeRoundRect(Canvas c, RectF r, float rad, int color, float w) {
        reset(P);
        P.setStyle(Paint.Style.STROKE);
        P.setStrokeWidth(w);
        P.setColor(color);
        c.drawRoundRect(r, rad, rad, P);
    }

    public static void circle(Canvas c, float x, float y, float rad, int color) {
        reset(P);
        P.setStyle(Paint.Style.FILL);
        P.setColor(color);
        c.drawCircle(x, y, rad, P);
    }

    /** 调试计数：字号切换次数，滚动时应为 0（否则就是每帧重建字形）。 */
    public static int textSizeChanges = 0;

    public static void text(Canvas c, String s, float x, float y, float size, int color,
                            boolean bold, Paint.Align align) {
        // 不做 Paint.reset()：每帧几十次字体查找 + 重置会明显拖慢滚动
        Paint p = P;
        p.setAntiAlias(true);
        p.setStyle(Paint.Style.FILL);
        float px = fs(size);
        if (p.getTextSize() != px) {
            p.setTextSize(px);
            textSizeChanges++;
        }
        p.setColor(color);
        Typeface tf = face(bold);
        if (p.getTypeface() != tf) p.setTypeface(tf);
        p.setTextAlign(align);
        c.drawText(s, x, y, p);
    }

    public static void text(Canvas c, String s, float x, float y, float size, int color) {
        text(c, s, x, y, size, color, false, Paint.Align.LEFT);
    }

    /**
     * 固定物理尺寸绘制：不吃全局字号缩放。
     * 人生重开这类「版式写死、必须一屏放得下」的页面用它，
     * 用户在设置里把字调大也不会把卡片撑破。
     */
    private static final Paint FP = new Paint(Paint.ANTI_ALIAS_FLAG);

    public static void textFixed(Canvas c, String s, float x, float y, float size, int color,
                                 boolean bold, Paint.Align align) {
        Paint p = FP;
        p.setAntiAlias(true);
        p.setDither(true);
        p.setStyle(Paint.Style.FILL);
        float px = size < 1f ? 1f : Math.round(size);
        if (p.getTextSize() != px) p.setTextSize(px);
        p.setColor(color);
        Typeface tf = face(bold);
        if (p.getTypeface() != tf) p.setTypeface(tf);
        p.setTextAlign(align);
        c.drawText(s, x, y, p);
    }

    public static void textFixed(Canvas c, String s, float x, float y, float size, int color) {
        textFixed(c, s, x, y, size, color, false, Paint.Align.LEFT);
    }

    public static float textFixedWidth(String s, float size, boolean bold) {
        Paint p = FP;
        float px = size < 1f ? 1f : Math.round(size);
        if (p.getTextSize() != px) p.setTextSize(px);
        p.setTypeface(face(bold));
        return p.measureText(s);
    }

    /** 固定尺寸的逐字折行（中文为主，按字符宽度累加足够用）。 */
    public static java.util.ArrayList<String> wrapFixed(String s, float size, float maxW) {
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        if (s == null || s.length() == 0) {
            out.add("");
            return out;
        }
        StringBuilder line = new StringBuilder();
        float w = 0f;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\n') {
                out.add(line.toString());
                line.setLength(0);
                w = 0f;
                continue;
            }
            float cw = textFixedWidth(String.valueOf(ch), size, false);
            if (w + cw > maxW && line.length() > 0) {
                // 标点不落到行首
                if ("，。、；：？！）》」』%".indexOf(ch) >= 0) {
                    line.append(ch);
                    out.add(line.toString());
                    line.setLength(0);
                    w = 0f;
                    continue;
                }
                out.add(line.toString());
                line.setLength(0);
                w = 0f;
            }
            line.append(ch);
            w += cw;
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    public static float textWidth(String s, float size, boolean bold) {
        reset(P);
        P.setTextSize(fs(size));
        P.setTypeface(face(bold));
        return P.measureText(s);
    }

    /** 复用同一个 FontMetrics，避免每帧几十次小对象分配。 */
    private static final Paint.FontMetrics FM = new Paint.FontMetrics();

    public static float textHeight(float size) {
        reset(P);
        P.setTextSize(fs(size));
        P.getFontMetrics(FM);
        return FM.descent - FM.ascent;
    }

    /** 字体度量按字号缓存：滚动时字号不变，这里只算一次。 */
    private static float fmSize = -1, fmAscent = 0, fmDescent = 0;

    /** 文字基线校正：让文字在给定矩形内垂直居中。 */
    public static float baseline(RectF r, float size) {
        Paint p = P;
        float px = fs(size);
        if (p.getTextSize() != px) {
            p.setTextSize(px);
            textSizeChanges++;
        }
        Typeface tf = face(false);
        if (p.getTypeface() != tf) p.setTypeface(tf);
        if (px != fmSize) {
            p.getFontMetrics(FM);
            fmSize = px;
            fmAscent = FM.ascent;
            fmDescent = FM.descent;
        }
        float center = (r.top + r.bottom) / 2f;
        return center - (fmAscent + fmDescent) / 2f;
    }

    /** 调试用：省略计算的次数，滚动时应接近 0（命中缓存）。 */
    public static int ellipsizeCount = 0;

    /** 超长文本省略。 */
    public static String ellipsize(String s, float size, boolean bold, float maxW) {
        ellipsizeCount++;
        if (textWidth(s, size, bold) <= maxW) return s;
        String dot = "…";
        int lo = 0, hi = s.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (textWidth(s.substring(0, mid) + dot, size, bold) <= maxW) lo = mid;
            else hi = mid - 1;
        }
        return s.substring(0, lo) + dot;
    }

    /** 多行文本绘制，返回占用高度。 */
    public static float paragraph(Canvas c, String s, float x, float y, float size,
                                  int color, float maxW, float lineGap) {
        reset(P);
        size = fs(size);
        P.setTextSize(size);
        P.setColor(color);
        P.setTextAlign(Paint.Align.LEFT);
        P.setTypeface(face(false));
        String[] paras = s.split("\n");
        float cy = y;
        for (String para : paras) {
            if (para.length() == 0) {
                cy += size + lineGap;
                continue;
            }
            int start = 0;
            while (start < para.length()) {
                int count = P.breakText(para, start, para.length(), true, maxW, null);
                if (count <= 0) count = 1;
                c.drawText(para, start, start + count, x, cy, P);
                start += count;
                cy += size + lineGap;
            }
        }
        return cy - y;
    }

    /**
     * 胶囊按钮背景。高度决定圆角，永远是完整胶囊。
     */
    public static void pill(Canvas c, RectF r, int color) {
        roundRect(c, r, r.height() / 2f, color);
    }

    public static void pillStroke(Canvas c, RectF r, int color, float w) {
        strokeRoundRect(c, r, r.height() / 2f, color, w);
    }

    /** 极细分割线。 */
    public static void hairline(Canvas c, float x1, float y1, float x2, float y2, int color) {
        reset(P);
        P.setStyle(Paint.Style.STROKE);
        P.setStrokeWidth(Math.max(1f, dp(0.7f)));
        P.setColor(color);
        c.drawLine(x1, y1, x2, y2, P);
    }

    /** 细滚动条（截图右侧那种）。 */
    public static void scrollBar(Canvas c, float right, float top, float h, int alpha) {
        scrollBar(c, right, top, h, alpha, dp(3.5f));
    }

    /** 指定粗细的滚动条：按住拖动时加粗，给"抓住了"的反馈。 */
    public static void scrollBar(Canvas c, float right, float top, float h, int alpha, float w) {
        if (alpha <= 2) return;
        reset(P);
        P.setColor(0xFFFFFFFF);
        P.setAlpha(Math.min(255, alpha));
        R.set(right - w, top, right, top + h);
        c.drawRoundRect(R, w / 2f, w / 2f, P);
    }

    /** 圆屏弧形滚动条：沿屏幕右缘弧线画一段，位置对应滚动进度。 */
    public static void scrollBarArc(Canvas c, float cx, float cy, float radius,
                                    float startDeg, float sweepDeg, int alpha) {
        scrollBarArc(c, cx, cy, radius, startDeg, sweepDeg, alpha, dp(3.5f));
    }

    /** 指定线宽的弧形滚动条（拖动时加粗）。 */
    public static void scrollBarArc(Canvas c, float cx, float cy, float radius,
                                    float startDeg, float sweepDeg, int alpha, float w) {
        if (alpha <= 2) return;
        reset(P);
        P.setColor(0xFFFFFFFF);
        P.setAlpha(Math.min(255, alpha));
        P.setStyle(android.graphics.Paint.Style.STROKE);
        P.setStrokeWidth(w);
        P.setStrokeCap(android.graphics.Paint.Cap.ROUND);
        R.set(cx - radius, cy - radius, cx + radius, cy + radius);
        c.drawArc(R, startDeg, sweepDeg, false, P);
        P.setStyle(android.graphics.Paint.Style.FILL);
        P.setStrokeCap(android.graphics.Paint.Cap.BUTT);
    }

    /** 按宽度折行（逐字断行，适合中英文混排）。 */
    public static java.util.ArrayList<String> wrap(String s, float size, float maxW) {
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        for (String para : s.split("\n", -1)) {
            if (para.length() == 0) {
                out.add("");
                continue;
            }
            int start = 0;
            while (start < para.length()) {
                int lo = start + 1, hi = para.length(), best = start + 1;
                while (lo <= hi) {
                    int mid = (lo + hi) / 2;
                    if (textWidth(para.substring(start, mid), size, false) <= maxW) {
                        best = mid;
                        lo = mid + 1;
                    } else {
                        hi = mid - 1;
                    }
                }
                int end = best;
                // 避头点：标点宁可让本行略超宽，也不落到下一行开头
                if (end < para.length()
                        && "，。、；：！？）」』】％%".indexOf(para.charAt(end)) >= 0) {
                    end++;
                }
                if (end <= start) end = start + 1;
                String seg = para.substring(start, end);
                // 兜底：整行只剩一个标点时并回上一行
                if (out.size() > 0 && seg.length() <= 1
                        && "，。、；：！？）」』】".indexOf(seg.charAt(0)) >= 0) {
                    out.set(out.size() - 1, out.get(out.size() - 1) + seg);
                } else {
                    out.add(seg);
                }
                start = end;
            }
        }
        return out;
    }

    /** 简单的向下箭头 / 勾 / 加号等图标，用路径绘制，避免依赖字体。 */
    public static void icon(Canvas c, int type, float cx, float cy, float size, int color) {
        reset(P);
        P.setStyle(Paint.Style.STROKE);
        P.setStrokeWidth(Math.max(dp(1.6f), size * 0.09f));
        P.setStrokeCap(Paint.Cap.ROUND);
        P.setStrokeJoin(Paint.Join.ROUND);
        P.setColor(color);
        float s = size / 2f;
        switch (type) {
            case Icons.CHECK:
                PATH.reset();
                PATH.moveTo(cx - s * 0.7f, cy);
                PATH.lineTo(cx - s * 0.15f, cy + s * 0.55f);
                PATH.lineTo(cx + s * 0.75f, cy - s * 0.6f);
                c.drawPath(PATH, P);
                break;
            case Icons.BACK:
                PATH.reset();
                PATH.moveTo(cx + s * 0.35f, cy - s * 0.6f);
                PATH.lineTo(cx - s * 0.3f, cy);
                PATH.lineTo(cx + s * 0.35f, cy + s * 0.6f);
                c.drawPath(PATH, P);
                break;
            case Icons.CHEVRON:
                PATH.reset();
                PATH.moveTo(cx - s * 0.25f, cy - s * 0.55f);
                PATH.lineTo(cx + s * 0.3f, cy);
                PATH.lineTo(cx - s * 0.25f, cy + s * 0.55f);
                c.drawPath(PATH, P);
                break;
            case Icons.PLUS:
                c.drawLine(cx - s * 0.6f, cy, cx + s * 0.6f, cy, P);
                c.drawLine(cx, cy - s * 0.6f, cx, cy + s * 0.6f, P);
                break;
            case Icons.MINUS:
                c.drawLine(cx - s * 0.6f, cy, cx + s * 0.6f, cy, P);
                break;
            case Icons.REFRESH:
                R.set(cx - s * 0.62f, cy - s * 0.62f, cx + s * 0.62f, cy + s * 0.62f);
                c.drawArc(R, -40, 280, false, P);
                PATH.reset();
                PATH.moveTo(cx + s * 0.38f, cy - s * 0.92f);
                PATH.lineTo(cx + s * 0.72f, cy - s * 0.5f);
                PATH.lineTo(cx + s * 0.22f, cy - s * 0.42f);
                c.drawPath(PATH, P);
                break;
            case Icons.DOWN:
                PATH.reset();
                PATH.moveTo(cx, cy - s * 0.6f);
                PATH.lineTo(cx, cy + s * 0.55f);
                PATH.moveTo(cx - s * 0.5f, cy + s * 0.05f);
                PATH.lineTo(cx, cy + s * 0.58f);
                PATH.lineTo(cx + s * 0.5f, cy + s * 0.05f);
                c.drawPath(PATH, P);
                break;
            case Icons.LIST:
                for (int i = -1; i <= 1; i++) {
                    c.drawLine(cx - s * 0.62f, cy + i * s * 0.45f,
                            cx + s * 0.62f, cy + i * s * 0.45f, P);
                }
                break;
            case Icons.INFO:
                c.drawCircle(cx, cy, s * 0.62f, P);
                P.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy - s * 0.3f, s * 0.08f, P);
                c.drawRect(cx - s * 0.06f, cy - s * 0.05f, cx + s * 0.06f, cy + s * 0.35f, P);
                break;
            case Icons.HAND:
                R.set(cx - s * 0.42f, cy - s * 0.08f, cx + s * 0.44f, cy + s * 0.78f);
                c.drawRoundRect(R, s * 0.38f, s * 0.38f, P);
                for (int i = 0; i < 4; i++) {
                    float fx = cx - s * 0.29f + i * s * 0.24f;
                    float fy = cy - s * (i == 1 ? 0.78f : i == 2 ? 0.74f : 0.60f);
                    c.drawLine(fx, cy - s * 0.05f, fx, fy, P);
                }
                PATH.reset();
                PATH.moveTo(cx - s * 0.40f, cy + s * 0.30f);
                PATH.lineTo(cx - s * 0.78f, cy + s * 0.03f);
                c.drawPath(PATH, P);
                break;
            case Icons.SOUND:
                PATH.reset();
                PATH.moveTo(cx - s * 0.55f, cy - s * 0.22f);
                PATH.lineTo(cx - s * 0.2f, cy - s * 0.22f);
                PATH.lineTo(cx + s * 0.2f, cy - s * 0.55f);
                PATH.lineTo(cx + s * 0.2f, cy + s * 0.55f);
                PATH.lineTo(cx - s * 0.2f, cy + s * 0.22f);
                PATH.lineTo(cx - s * 0.55f, cy + s * 0.22f);
                PATH.close();
                c.drawPath(PATH, P);
                R.set(cx + s * 0.15f, cy - s * 0.5f, cx + s * 1.1f, cy + s * 0.5f);
                c.drawArc(R, -55, 110, false, P);
                break;
            default:
                break;
        }
    }

    public static class Icons {
        public static final int CHECK = 1;
        public static final int BACK = 2;
        public static final int CHEVRON = 3;
        public static final int PLUS = 4;
        public static final int MINUS = 5;
        public static final int REFRESH = 6;
        public static final int DOWN = 7;
        public static final int LIST = 8;
        public static final int INFO = 9;
        public static final int SOUND = 10;
        public static final int HAND = 11;
    }
}
