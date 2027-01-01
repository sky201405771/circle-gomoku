package com.circle.gomoku;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** 背景图：导入、模糊、亮度与铺满绘制。 */
public class Bg {

    private static Bitmap home, boardBmp;
    // 量化后的模糊缓存，拖动滑轨时不至于每帧重建
    private static final java.util.LinkedHashMap<Integer, Bitmap> HOME_BLUR = new java.util.LinkedHashMap<>();
    private static final java.util.LinkedHashMap<Integer, Bitmap> BOARD_BLUR = new java.util.LinkedHashMap<>();
    /** 毛玻璃卡片用的「背景再糊一层」缓存。 */
    private static final java.util.LinkedHashMap<Integer, Bitmap> GLASS = new java.util.LinkedHashMap<>();

    /** 最近一次背景绘制时，位图落在屏幕上的矩形，毛玻璃按它对齐取样。 */
    private static final RectF LAST_DST = new RectF();
    private static boolean lastValid = false;
    /** 最近一次绘制的屏幕尺寸：模糊图的输出分辨率按它定，不跟原图走。 */
    private static float viewW, viewH;
    /** 最近一次背景绘制的亮度倍率（Settings.bgBright / 100f），毛玻璃取样跟着它走。 */
    private static float lastBright = 1f;

    private static final Paint P = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final RectF DST = new RectF();
    private static final android.graphics.Path PATH = new android.graphics.Path();

    public static void load(Context c) {
        release();
        home = read(c, Settings.bgHome);
        boardBmp = read(c, Settings.bgBoard);
    }

    private static void release() {
        HOME_BLUR.clear();
        BOARD_BLUR.clear();
        GLASS.clear();
        lastValid = false;
    }

    private static Bitmap read(Context c, String name) {
        if (name == null || name.length() == 0) return null;
        try {
            File f = new File(c.getFilesDir(), name);
            if (!f.exists()) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        } catch (Throwable t) {
            return null;
        }
    }

    public static boolean has(boolean board) {
        return (board ? boardBmp : home) != null;
    }

    /** 导入一张图，copy 到内部存储并立即生效。 */
    public static boolean importImage(Context c, Uri uri, boolean board) {
        InputStream in = null;
        try {
            // 先读尺寸，避免大图 OOM
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            in = c.getContentResolver().openInputStream(uri);
            BitmapFactory.decodeStream(in, null, bounds);
            close(in);

            int max = 1600;
            int sample = 1;
            int longer = Math.max(bounds.outWidth, bounds.outHeight);
            while (longer / sample > max * 2) sample *= 2;

            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;
            in = c.getContentResolver().openInputStream(uri);
            Bitmap bmp = BitmapFactory.decodeStream(in, null, o);
            close(in);
            if (bmp == null) return false;

            String name = board ? "bg_board.jpg" : "bg_home.jpg";
            FileOutputStream out = new FileOutputStream(new File(c.getFilesDir(), name));
            bmp.compress(Bitmap.CompressFormat.JPEG, 88, out);
            out.flush();
            out.close();
            bmp.recycle();

            if (board) Settings.bgBoard = name;
            else Settings.bgHome = name;
            Settings.save();
            load(c);
            return true;
        } catch (Throwable t) {
            close(in);
            return false;
        }
    }

    public static void clear(Context c, boolean board) {
        try {
            String name = board ? Settings.bgBoard : Settings.bgHome;
            if (name != null && name.length() > 0) {
                File f = new File(c.getFilesDir(), name);
                if (f.exists()) f.delete();
            }
        } catch (Throwable ignored) {
        }
        if (board) Settings.bgBoard = "";
        else Settings.bgHome = "";
        Settings.save();
        load(c);
    }

    private static void close(InputStream in) {
        try {
            if (in != null) in.close();
        } catch (Throwable ignored) {
        }
    }

    /** 背景层：铺满 + 模糊 + 亮度，再压一层暗罩保证文字可读。 */
    public static void draw(Canvas c, boolean board, float w, float h) {
        // 屏幕尺寸先记下来：模糊图的分辨率按它算，跟这张图有没有背景无关
        viewW = w;
        viewH = h;
        Bitmap src = board ? boardBmp : home;
        if (src == null || src.isRecycled()) return;

        Bitmap bmp = src;
        int blur = Math.max(0, Math.min(100, Settings.bgBlur));
        if (blur > 0) {
            int key = ((blur + 2) / 3) * 3;
            java.util.LinkedHashMap<Integer, Bitmap> cache = board ? BOARD_BLUR : HOME_BLUR;
            Bitmap cached = cache.get(key);
            if (cached == null || cached.isRecycled()) {
                cached = makeBlur(src, key);
                cache.put(key, cached);
                while (cache.size() > 5) {
                    Integer k = cache.keySet().iterator().next();
                    if (k == key) break;
                    cache.remove(k);
                }
            }
            bmp = cached;
        }
        if (bmp == null) return;

        cover(bmp, w, h);

        P.reset();
        P.setAntiAlias(true);
        P.setFilterBitmap(true);
        P.setDither(true);
        int bright = Math.max(0, Math.min(200, Settings.bgBright));
        lastBright = bright / 100f;
        applyBright(P, lastBright);
        c.drawBitmap(bmp, null, DST, P);

        // 暗罩：图片再亮也不影响文字对比度
        P.setColorFilter(null);
        P.setColor(0x66000000);
        c.drawRect(DST, P);

        LAST_DST.set(DST);
        lastValid = true;
    }

    /**
     * 毛玻璃卡片底（v9.0.7 亮度自适应重做）。
     *
     * 取样与 [draw] 用同一张模糊图、同一套 bgBright 亮度矩阵，让卡片亮度真正跟随背景；
     * 再按卡片背后那一块画面的平均亮度动态决定压色、上下高光与描边：
     * 背景亮时压色加深保文字对比，背景暗时压色变浅、反光加强让玻璃更透亮。
     * 高光、内亮边、外描边与透底叠在一起，才是有厚度的玻璃质感。
     */
    public static void glass(Canvas c, RectF r, float radius) {
        glass(c, r, radius, radius);
    }

    /** 上下圆角可不同：通栏卡片整列首尾圆、中间方。 */
    public static void glass(Canvas c, RectF r, float rt, float rb) {
        if (!Settings.glassOn) return;
        int sv = c.save();
        // 玻璃边与卡片底共用同一套连续曲率圆角，否则毛玻璃和叠在上面的卡片轮廓对不齐
        T.splitPath(r, rt, rb, PATH);
        c.clipPath(PATH);

        Bitmap b = glassBmp();
        boolean hasSample = b != null && lastValid && LAST_DST.width() > 1f && LAST_DST.height() > 1f;
        float lum = hasSample ? regionLuma(b, r) : 0.4f;

        if (hasSample) {
            P.reset();
            P.setAntiAlias(true);
            P.setFilterBitmap(true);
            P.setDither(true);
            P.setAlpha(255);
            // 与背景完全相同的亮度倍率：调 bgBright 时卡片跟着一起亮/暗
            applyBright(P, lastBright);
            c.drawBitmap(b, null, LAST_DST, P);

            P.reset();
            P.setAntiAlias(true);
            P.setFilterBitmap(false);
            // 先垫一层与背景同向的暗罩（取背景暗罩的一半），避免卡片像发光贴片
            P.setColorFilter(null);
            P.setColor(0x30000000);
            c.drawRect(r, P);
            // 亮背景压深、暗背景压浅；只用区域实际显示亮度 lum（已含 bgBright），
            // 不再乘全局亮度，否则底图变暗时压色同时变淡会把亮度跟随抵消掉
            int scrim = Math.round(0x20 + 0x38 * lum);
            scrim = Math.max(0x14, Math.min(0x70, scrim));
            P.setColor((scrim << 24) | (T.CARD & 0x00FFFFFF));
            c.drawRect(r, P);

            // 顶部高光：暗背景反光更强，亮背景收敛避免过曝
            int topHi = Math.max(0x1C, Math.round(0x70 - 0x38 * lum));
            P.setShader(glassGradient(
                    r.left, r.top, r.left, r.top + r.height() * 0.55f, topHi, 0));
            c.drawRect(r.left, r.top, r.right, r.top + r.height() * 0.55f, P);
            // 底部弱反光：让玻璃有厚度，不像一层贴纸
            int botHi = Math.max(0x06, Math.round(0x26 - 0x14 * lum));
            P.setShader(glassGradient(
                    r.left, r.bottom - r.height() * 0.3f, r.left, r.bottom, 0, botHi));
            c.drawRect(r.left, r.bottom - r.height() * 0.3f, r.right, r.bottom, P);
            P.setShader(null);
        } else {
            // 无背景图：竖向高光渐变底，亮度同样跟随 bgBright
            float k = Math.max(0.35f, Math.min(1.6f, lastBright));
            int topA = Math.max(0x10, Math.min(0x78, Math.round(0x44 * k)));
            int botA = Math.max(0x06, Math.min(0x34, Math.round(0x10 * k)));
            P.reset();
            P.setAntiAlias(true);
            P.setShader(glassGradient(r.left, r.top, r.left, r.bottom, topA, botA));
            c.drawRect(r, P);
            P.setShader(null);
            int cardA = Math.max(0x4E, Math.min(0xB4, Math.round(0x84 * k)));
            P.setColor((cardA << 24) | (T.CARD & 0x00FFFFFF));
            c.drawRect(r, P);
        }
        c.restoreToCount(sv);

        // 外描边 + 内亮边：同一条轮廓，一暗一亮夹出玻璃切面
        int strokeA = Math.max(0x24, Math.min(0x66, Math.round(0x5C - 0x26 * lum)));
        P.reset();
        P.setAntiAlias(true);
        P.setStyle(Paint.Style.STROKE);
        P.setStrokeWidth(Math.max(1f, T.dp(1f) * 0.85f));
        P.setColor((strokeA << 24) | 0x00FFFFFF);
        c.drawPath(PATH, P);
        int sv2 = c.save();
        c.clipPath(PATH);
        P.setColor((Math.max(0x12, Math.round(0x30 - 0x14 * lum)) << 24) | 0x00FFFFFF);
        P.setStrokeWidth(Math.max(2f, T.dp(1.6f)));
        c.drawPath(PATH, P);
        c.restoreToCount(sv2);
        P.setStyle(Paint.Style.FILL);
    }

    /** 白色高光渐变：API 26+ 用 Color.pack(long) 适配广色域，低版本用传统 ARGB 打包。 */
    private static android.graphics.Shader glassGradient(
            float x0, float y0, float x1, float y1, int a0, int a1) {
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            return new android.graphics.LinearGradient(
                    x0, y0, x1, y1,
                    Color.pack(255, 255, 255, a0), Color.pack(255, 255, 255, a1),
                    android.graphics.Shader.TileMode.CLAMP);
        }
        return new android.graphics.LinearGradient(
                x0, y0, x1, y1,
                (a0 << 24) | 0x00FFFFFF, (a1 << 24) | 0x00FFFFFF,
                android.graphics.Shader.TileMode.CLAMP);
    }

    /** 与 [draw] 共用的亮度矩阵，保证背景和毛玻璃取样同一色调。 */
    private static void applyBright(Paint p, float k) {
        p.setColorFilter(null);
        if (Math.abs(k - 1f) < 0.001f) return;
        p.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(new float[]{
                k, 0, 0, 0, 0,
                0, k, 0, 0, 0,
                0, 0, k, 0, 0,
                0, 0, 0, 1, 0
        })));
    }

    /** 估算卡片背后那一块背景的平均亮度（0..1），6×6 网格采样，按 bgBright 折算。 */
    private static float regionLuma(Bitmap b, RectF r) {
        float dw = LAST_DST.width(), dh = LAST_DST.height();
        if (dw <= 1f || dh <= 1f) return 0.4f;
        int bw = b.getWidth(), bh = b.getHeight();
        float x0 = (r.left - LAST_DST.left) * bw / dw;
        float y0 = (r.top - LAST_DST.top) * bh / dh;
        float x1 = (r.right - LAST_DST.left) * bw / dw;
        float y1 = (r.bottom - LAST_DST.top) * bh / dh;
        int bx0 = Math.max(0, Math.min(bw - 1, (int) x0));
        int by0 = Math.max(0, Math.min(bh - 1, (int) y0));
        int bx1 = Math.max(bx0 + 1, Math.min(bw, (int) Math.ceil(x1)));
        int by1 = Math.max(by0 + 1, Math.min(bh, (int) Math.ceil(y1)));
        long sum = 0;
        int n = 0;
        for (int gy = 0; gy < 6; gy++) {
            int py = by0 + (by1 - by0 - 1) * gy / 5;
            for (int gx = 0; gx < 6; gx++) {
                int px = bx0 + (bx1 - bx0 - 1) * gx / 5;
                int col = b.getPixel(px, py);
                int rr = (col >> 16) & 0xFF, gg = (col >> 8) & 0xFF, bb = col & 0xFF;
                sum += (299 * rr + 587 * gg + 114 * bb) / 1000;
                n++;
            }
        }
        float avg = n > 0 ? (float) sum / n : 100f;
        return Math.max(0f, Math.min(1f, avg * lastBright / 255f));
    }

    private static Bitmap glassBmp() {
        Bitmap src = home;
        if (src == null || src.isRecycled()) return null;
        // 玻璃层比背景再糊一档，拉出景深
        int total = Math.max(0, Math.min(220, Settings.bgBlur + Settings.glassBlur + 12));
        if (total <= 0) return src;
        int key = ((total + 4) / 5) * 5;
        Bitmap cached = GLASS.get(key);
        if (cached == null || cached.isRecycled()) {
            cached = makeBlur(src, key);
            GLASS.put(key, cached);
            while (GLASS.size() > 5) {
                Integer k = GLASS.keySet().iterator().next();
                if (k == key) break;
                GLASS.remove(k);
            }
        }
        return cached;
    }

    private static void cover(Bitmap b, float w, float h) {
        float bw = b.getWidth(), bh = b.getHeight();
        float s = Math.max(w / bw, h / bh);
        float dw = bw * s, dh = bh * s;
        float left = (w - dw) / 2f, top = (h - dh) / 2f;
        DST.set(left, top, left + dw, top + dh);
    }

    /**
     * 逐级降采样 + 低分辨率盒式模糊 + 逐级放大，近似高斯。包内可见，供测试直接量尺寸。
     *
     * v7.1 之前的做法是「一次性缩到 1/8k，再一步放大回原尺寸」：放大倍率高达几十倍，
     * 双线性插值会把每个源像素摊成一个大方块，看着就是马赛克。现在每级只放大 2 倍，
     * 中间再做两遍盒式模糊把棱角磨掉，过渡才连续。
     */
    static Bitmap makeBlur(Bitmap src, int percent) {
        try {
            // 输出尺寸只跟屏幕有关：模糊图不需要原图分辨率，缩放后内存小一个量级
            float maxDim = Math.max(480f, Math.min(1200f, Math.max(viewW, viewH) * 1.15f));
            float s = Math.min(1f, maxDim / Math.max(src.getWidth(), src.getHeight()));
            int outW = Math.max(24, Math.round(src.getWidth() * s));
            int outH = Math.max(24, Math.round(src.getHeight() * s));

            float k = 1f + percent / 8f;
            int tinyW = Math.max(6, Math.round(outW / k));
            int tinyH = Math.max(6, Math.round(outH / k));

            // 1) 逐级减半逼近目标尺寸：一步缩太多会漏采样，出现噪点
            Bitmap cur = src;
            while (cur.getWidth() / 2 >= tinyW && cur.getWidth() > 24) {
                Bitmap n = scaleTo(cur, cur.getWidth() / 2, cur.getHeight() / 2);
                if (cur != src) cur.recycle();
                cur = n;
            }
            if (cur.getWidth() != tinyW) {
                Bitmap n = scaleTo(cur, tinyW, tinyH);
                if (cur != src) cur.recycle();
                cur = n;
            }

            // 2) 在最糊的那层做两遍盒式模糊：把双线性留下的方块棱角磨圆
            boxBlur(cur, Math.max(1, Math.min(3, 1 + percent / 45)));

            // 3) 逐级放大回去（每级 2 倍）：双线性叠加本身就是平滑核
            while (cur.getWidth() < outW) {
                int nw = Math.min(outW, cur.getWidth() * 2);
                int nh = Math.max(1, Math.round(cur.getHeight() * (float) nw / cur.getWidth()));
                Bitmap n = scaleTo(cur, nw, nh);
                if (cur != src) cur.recycle();
                cur = n;
            }
            if (cur.getWidth() != outW) {
                Bitmap n = scaleTo(cur, outW, outH);
                if (cur != src) cur.recycle();
                cur = n;
            }
            return cur;
        } catch (Throwable t) {
            return src;
        }
    }

    private static Bitmap scaleTo(Bitmap src, int w, int h) {
        w = Math.max(1, w);
        h = Math.max(1, h);
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        P.reset();
        P.setAntiAlias(true);
        P.setFilterBitmap(true);
        P.setDither(true);
        c.drawBitmap(src, null, new RectF(0, 0, w, h), P);
        return out;
    }

    /**
     * 可分离盒式模糊（先横后竖，各一遍）。只在小图上跑，几万像素级别，
     * 但能把「放大后的方块感」抹掉——这是模糊看起来细不细腻的关键。
     */
    private static void boxBlur(Bitmap b, int r) {
        int w = b.getWidth(), h = b.getHeight();
        if (w < 3 || h < 3 || r < 1) return;
        int[] src = new int[w * h];
        int[] tmp = new int[w * h];
        b.getPixels(src, 0, w, 0, 0, w, h);

        // 横向
        for (int y = 0; y < h; y++) {
            int row = y * w;
            int sa = 0, sr = 0, sg = 0, sb = 0, n = 0;
            for (int x = -r; x <= r; x++) {
                int p = src[row + clampI(x, 0, w - 1)];
                sa += (p >>> 24);
                sr += (p >> 16) & 0xFF;
                sg += (p >> 8) & 0xFF;
                sb += p & 0xFF;
                n++;
            }
            for (int x = 0; x < w; x++) {
                tmp[row + x] = ((sa / n) << 24) | ((sr / n) << 16) | ((sg / n) << 8) | (sb / n);
                int out = src[row + clampI(x - r, 0, w - 1)];
                int in = src[row + clampI(x + r + 1, 0, w - 1)];
                sa += (in >>> 24) - (out >>> 24);
                sr += ((in >> 16) & 0xFF) - ((out >> 16) & 0xFF);
                sg += ((in >> 8) & 0xFF) - ((out >> 8) & 0xFF);
                sb += (in & 0xFF) - (out & 0xFF);
            }
        }

        // 竖向
        for (int x = 0; x < w; x++) {
            int sa = 0, sr = 0, sg = 0, sb = 0, n = 0;
            for (int y = -r; y <= r; y++) {
                int p = tmp[clampI(y, 0, h - 1) * w + x];
                sa += (p >>> 24);
                sr += (p >> 16) & 0xFF;
                sg += (p >> 8) & 0xFF;
                sb += p & 0xFF;
                n++;
            }
            for (int y = 0; y < h; y++) {
                src[y * w + x] = ((sa / n) << 24) | ((sr / n) << 16) | ((sg / n) << 8) | (sb / n);
                int out = tmp[clampI(y - r, 0, h - 1) * w + x];
                int in = tmp[clampI(y + r + 1, 0, h - 1) * w + x];
                sa += (in >>> 24) - (out >>> 24);
                sr += ((in >> 16) & 0xFF) - ((out >> 16) & 0xFF);
                sg += ((in >> 8) & 0xFF) - ((out >> 8) & 0xFF);
                sb += (in & 0xFF) - (out & 0xFF);
            }
        }

        b.setPixels(src, 0, w, 0, 0, w, h);
    }

    private static int clampI(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
