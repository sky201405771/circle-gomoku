package com.circle.gomoku;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import java.io.File;

/** 图片预览：自适应铺满、双指缩放、单指拖动、双击放大。 */
public class ImageScreen extends Screen {

    private final File file;
    private Bitmap bmp;
    private String err;
    private boolean loading = true;

    private float base = 1f;      // 完整显示所需的缩放
    private float zoom = 1f;      // 用户放大倍数
    private float tx = 0, ty = 0;
    private float pinchStart = 1f, pinchBase = 1f;
    private float downX, downY, startTx, startTy;
    private boolean dragging = false;
    private long lastTapAt = 0;
    private float lastTapX, lastTapY;

    public ImageScreen(RootView app, File f) {
        super(app);
        this.file = f;
        title = f.getName();
        subtitle = FileUtil.size(f.length());
        showBack = true;
        load();
    }

    private void load() {
        new Thread(() -> {
            Bitmap b = null;
            String e = null;
            try {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(file.getAbsolutePath(), o);
                int sw = o.outWidth, sh = o.outHeight;
                int max = 2048;
                int sample = 1;
                while (sw / sample > max || sh / sample > max) sample *= 2;
                o.inJustDecodeBounds = false;
                o.inSampleSize = sample;
                o.inPreferredConfig = Bitmap.Config.ARGB_8888;
                b = BitmapFactory.decodeFile(file.getAbsolutePath(), o);
                if (b == null) e = "解不出这张图";
            } catch (OutOfMemoryError m) {
                e = "图片太大，内存不够";
            } catch (Throwable t) {
                e = "读取失败";
            }
            final Bitmap fb = b;
            final String fe = e;
            app.post(() -> {
                bmp = fb;
                err = fe;
                loading = false;
                app.invalidate();
            });
        }).start();
    }

    @Override
    public void draw(Canvas c) {
        c.drawColor(0xFF000000);
        float top = headerH();
        float bottom = H() - backStripH();
        if (loading) {
            T.text(c, "正在读取…", W() / 2f, (top + bottom) / 2f, dp(13) * ui(),
                    T.SUB, false, Paint.Align.CENTER);
        } else if (bmp == null) {
            T.text(c, err == null ? "打不开这张图" : err, W() / 2f, (top + bottom) / 2f,
                    dp(13) * ui(), T.BAD, false, Paint.Align.CENTER);
        } else {
            float bw = bmp.getWidth(), bh = bmp.getHeight();
            float availW = W(), availH = bottom - top;
            base = Math.min(availW / bw, availH / bh);
            float s = base * zoom;
            float dw = bw * s, dh = bh * s;
            float left = W() / 2f - dw / 2f + tx;
            float t = top + availH / 2f - dh / 2f + ty;
            clampPan(dw, dh, availW, availH);

            RectF dst = new RectF(left, t, left + dw, t + dh);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setFilterBitmap(true);
            p.setDither(true);
            c.drawBitmap(bmp, null, dst, p);
            // 顶部压一层渐变，白底图片上标题也看得清
            Paint veil = new Paint(Paint.ANTI_ALIAS_FLAG);
            veil.setShader(new android.graphics.LinearGradient(0, 0, 0, top + dp(16) * ui(),
                    0xD9000000, 0x00000000, android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(0, 0, W(), top + dp(16) * ui(), veil);
        }
        layoutHeader(c);
        drawBack(c);
        if (!loading && bmp != null) {
            String s = bmp.getWidth() + " × " + bmp.getHeight()
                    + (zoom > 1.01f ? "  ·  " + String.format(java.util.Locale.US, "%.1f×", zoom) : "");
            T.text(c, s, W() / 2f, H() - backStripH() - dp(4) * ui(), dp(9) * ui(),
                    T.DIM, false, Paint.Align.CENTER);
        }
    }

    private void clampPan(float dw, float dh, float availW, float availH) {
        float maxX = Math.max(0, (dw - availW) / 2f);
        float maxY = Math.max(0, (dh - availH) / 2f);
        if (tx > maxX) tx = maxX;
        if (tx < -maxX) tx = -maxX;
        if (ty > maxY) ty = maxY;
        if (ty < -maxY) ty = -maxY;
    }

    @Override
    public boolean onPinchStart(float fx, float fy, float span) {
        if (bmp == null) return false;
        pinchStart = Math.max(1f, span);
        pinchBase = zoom;
        return true;
    }

    @Override
    public void onPinch(float span, float fx, float fy) {
        if (bmp == null) return;
        zoom = Math.max(1f, Math.min(8f, pinchBase * (span / pinchStart)));
        app.invalidate();
    }

    @Override
    public void onPinchEnd() {
        if (zoom < 1.02f) {
            zoom = 1f;
            tx = ty = 0;
        }
        app.invalidate();
    }

    @Override
    public boolean onTouch(int action, float x, float y) {
        if (action == 0) {
            downX = x;
            downY = y;
            startTx = tx;
            startTy = ty;
            dragging = false;
            if (hitBack(x, y)) return super.onTouch(action, x, y);
            return true;
        }
        if (action == 1) {
            if (bmp == null) return true;
            float dx = x - downX, dy = y - downY;
            if (Math.abs(dx) + Math.abs(dy) > dp(4)) dragging = true;
            if (dragging && zoom > 1.01f) {
                tx = startTx + dx;
                ty = startTy + dy;
                app.invalidate();
            }
            return true;
        }
        if (action == 2) {
            if (!dragging) {
                long now = System.currentTimeMillis();
                boolean dbl = now - lastTapAt < 320
                        && Math.abs(x - lastTapX) < dp(30) && Math.abs(y - lastTapY) < dp(30);
                if (dbl) {
                    zoom = zoom > 1.05f ? 1f : 2.6f;
                    if (zoom <= 1.05f) {
                        zoom = 1f;
                        tx = ty = 0;
                    }
                    lastTapAt = 0;
                } else {
                    lastTapAt = now;
                    lastTapX = x;
                    lastTapY = y;
                }
                app.invalidate();
            }
            return super.onTouch(action, x, y) || true;
        }
        if (action == 3) {
            dragging = false;
        }
        return super.onTouch(action, x, y);
    }

    @Override
    void release() {
        if (bmp != null) {
            bmp.recycle();
            bmp = null;
        }
        super.release();
    }
}
