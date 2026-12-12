package com.circle.gomoku;

import android.graphics.Canvas;

/**
 * 棋盘类页面共用的「放大 + 拖动」视口。
 *
 * <p>变换只有三步：先平移 (tx,ty)，再以支点 (px,py) 为中心缩放 s。
 * 支点固定取棋盘中心，这样缩放时棋盘不会往一边跑；平移量由
 * {@link #clamp} 夹住，永远不允许棋盘被拖出可见区之外。</p>
 *
 * <p>屏幕坐标到棋盘坐标统一走 {@link #mapX}/{@link #mapY}，
 * 命中判定不需要另外记住一套参数，少一处算歪的机会。</p>
 */
public final class Viewport {

    /** 当前缩放倍数，1 表示原始大小。 */
    public float s = 1f;
    /** 表冠缩放的目标值：每帧朝它靠一点，转起来才是连续放大而不是跳档。 */
    public float target = 1f;
    public float tx = 0f, ty = 0f;
    public float maxS = 4f;

    /** 缩放支点（棋盘中心）。 */
    private float px = 0f, py = 0f;
    private float focusX = 0f, focusY = 0f;
    private float span0 = 1f, baseS = 1f;

    public void pivot(float x, float y) {
        px = x;
        py = y;
    }

    public boolean zoomed() {
        return s > 1.002f;
    }

    public boolean animating() {
        return Math.abs(target - s) > 0.0015f;
    }

    public void reset() {
        s = 1f;
        target = 1f;
        tx = ty = 0f;
    }

    /** 把变换压到画布上。调用方负责 save / clip / restore。 */
    public void apply(Canvas c) {
        if (s == 1f && tx == 0f && ty == 0f) return;
        c.translate(tx, ty);
        c.scale(s, s, px, py);
    }

    /** 屏幕 x → 棋盘 x。 */
    public float mapX(float x) {
        return s == 1f ? x : px + (x - tx - px) / s;
    }

    public float mapY(float y) {
        return s == 1f ? y : py + (y - ty - py) / s;
    }

    /**
     * 夹住平移量：放大后的棋盘必须始终盖住可见区；如果它本来就比可见区小，
     * 平移量归零（居中，回到排版时的位置）。
     */
    public void clamp(float halfW, float halfH,
                      float viewL, float viewT, float viewR, float viewB) {
        float hw = halfW * s, hh = halfH * s;
        float hiX = viewL - px + hw, loX = viewR - px - hw;
        tx = loX <= hiX ? Math.max(loX, Math.min(hiX, tx)) : 0f;
        float hiY = viewT - py + hh, loY = viewB - py - hh;
        ty = loY <= hiY ? Math.max(loY, Math.min(hiY, ty)) : 0f;
    }

    // ---------------- 捏合 ----------------

    public boolean pinchStart(float span, float fx, float fy) {
        if (span < 1f) return false;
        span0 = span;
        baseS = s;
        target = s;
        focusAt(fx, fy);
        return true;
    }

    public void pinch(float span, float fx, float fy) {
        if (span0 < 1f) return;
        setScale(baseS * span / span0, fx, fy);
    }

    public void pinchEnd() {
        if (s < 1.02f) reset();
        target = s;
    }

    // ---------------- 表冠 ----------------

    /** 表冠缩放：只改目标值，让 {@link #tick()} 平滑逼近。 */
    public void zoomBy(float factor, float fx, float fy) {
        focusAt(fx, fy);
        target = Math.max(1f, Math.min(maxS, target * factor));
    }

    public void focusAt(float x, float y) {
        focusX = x;
        focusY = y;
    }

    /** 表冠缩放 / 捏合回弹的逐帧推进。 */
    public void tick() {
        if (!animating()) return;
        float ns = s + (target - s) * 0.30f;
        if (Math.abs(target - ns) < 0.004f) ns = target;
        setScale(ns, focusX, focusY);
    }

    /**
     * 缩放到指定倍数，并保持 (fx,fy) 下的那一点不懂。
     *
     * <p>屏幕 = 支点 + s×(棋盘 - 支点) + 平移，反推平移量即可。</p>
     */
    private void setScale(float ns, float fx, float fy) {
        ns = Math.max(1f, Math.min(maxS, ns));
        float wx = mapX(fx), wy = mapY(fy);
        s = ns;
        tx = fx - px - s * (wx - px);
        ty = fy - py - s * (wy - py);
        if (s <= 1.0001f) {
            s = 1f;
            tx = ty = 0f;
        }
    }
}
