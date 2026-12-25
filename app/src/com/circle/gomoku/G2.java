package com.circle.gomoku;

import android.graphics.Path;
import android.graphics.RectF;

/**
 * 连续曲率圆角（G2 / squircle）路径。
 *
 * <p>普通圆角矩形是「直线 - 圆弧」直接相接，接点处曲率从 0 突变到 1/r，看着会有一道折角。
 * 这里移植的是 <a href="https://github.com/Kyant0/Capsule">Kyant0/Capsule</a> 的 G2 连续曲率：
 * 直边先接一段曲率从 0 渐增的三次贝塞尔，再接一小段圆弧，四角连成的轮廓在接点处曲率连续。</p>
 *
 * <p>算法与参数来自 Capsule 的 {@code G2ContinuityProfile.RoundedRectangle}（以及半径顶到
 * 短边一半时向胶囊 profile 的平滑过渡），与 mochi-compose 的 {@code MochiContinuity} 输出一致：
 * extendedFraction=0.5286651、arcFraction=5/9、bezierCurvatureScale=arcCurvatureScale=1.0732051。</p>
 *
 * <p>半径大于等于短边一半时直接走系统胶囊/圆形，和连续曲率版本在视觉上没有区别。
 * 本类不是线程安全的（内部复用了几个 float 数组），只在主线程绘制时调用。</p>
 */
public final class G2 {

    private G2() {
    }

    /** RoundedRectangle profile 的直边外延比例。 */
    private static final double EXT = 0.5286651;
    /** 四分之一圆角里保留给圆弧的比例（其余给两侧的贝塞尔过渡）。 */
    private static final double ARC_FRAC = 5.0 / 9.0;
    /** 贝塞尔 / 圆弧的曲率放大系数。 */
    private static final double CURV = 1.0732051;
    /** 半径贴满短边时的胶囊 profile：直边外延 0.75 倍，无圆弧。 */
    private static final double CAP_EXT = EXT * 0.75;
    private static final double INV_SQRT2 = 0.7071067811865476;
    private static final double HALF_PI = Math.PI * 0.5;
    private static final float EPS = 0.01f;

    /** 0x 长度 8：p0x,p0y,p1x,p1y,p2x,p2y,p3x,p3y。循环里省掉每帧的小数组分配。 */
    private static final float[] B1 = new float[8];
    private static final float[] B2 = new float[8];

    /** 等半径版本。 */
    public static Path build(Path out, RectF r, float rad) {
        return build(out, r, rad, rad, rad, rad);
    }

    /**
     * 四角独立半径的连续曲率圆角矩形。顺序：左上、右上、右下、左下。
     * 半径为 0 的角保持直角；所有半径都顶到短边一半时退化为标准胶囊 / 圆。
     */
    public static Path build(Path out, RectF r, float tl, float tr, float br, float bl) {
        out.reset();
        if (r == null) return out;
        float w = r.width(), h = r.height();
        if (!(w > 0f) || !(h > 0f) || !Float.isFinite(w) || !Float.isFinite(h)) return out;
        float l = r.left, t = r.top, rr = r.right, b = r.bottom;
        float halfW = w * 0.5f, halfH = h * 0.5f;
        float half = Math.min(halfW, halfH);
        tl = clampRad(tl, half);
        tr = clampRad(tr, half);
        br = clampRad(br, half);
        bl = clampRad(bl, half);
        if (tl <= 0f && tr <= 0f && br <= 0f && bl <= 0f) {
            out.addRect(l, t, rr, b, Path.Direction.CW);
            return out;
        }
        // 四角都贴满短边：标准胶囊（或圆），与 Capsule 的胶囊象限视觉一致
        if (tl >= half - EPS && tr >= half - EPS && br >= half - EPS && bl >= half - EPS) {
            out.addRoundRect(l, t, rr, b, half, half, Path.Direction.CW);
            return out;
        }
        // 四角按顺时针依次画：左上（左→上）、右上（上→右）、右下（右→下）、左下（下→左）。
        // 局部坐标 (a,b)：a 沿 u 轴（出边方向），b 沿 v 轴（入边方向），映射 P = origin + a*u + b*v。
        if (tl > 0f) emitCorner(out, true, l, t, 1, 0, 0, 1, 0f, tl, halfW, halfH);
        else out.moveTo(l, t);
        if (tr > 0f) emitCorner(out, false, rr, t, 0, 1, -1, 0, (float) HALF_PI, tr, halfH, halfW);
        else out.lineTo(rr, t);
        if (br > 0f) emitCorner(out, false, rr, b, -1, 0, 0, -1, (float) Math.PI, br, halfW, halfH);
        else out.lineTo(rr, b);
        if (bl > 0f) emitCorner(out, false, l, b, 0, -1, 1, 0, (float) -HALF_PI, bl, halfH, halfW);
        else out.lineTo(l, b);
        out.close();
        return out;
    }

    private static float clampRad(float rad, float half) {
        if (Float.isNaN(rad) || rad <= 0f) return 0f;
        if (rad == Float.POSITIVE_INFINITY || rad > half) return half;
        return rad;
    }

    /**
     * 画一个角：直线到起点 → 贝塞尔过渡 → 圆弧 → 贝塞尔过渡（终点落在出边上）。
     *
     * @param first 是否是路径的第一个角（用 moveTo 起笔）
     * @param ox,oy 角点在全局坐标里的位置
     * @param ux,uy 出边方向（单位向量，轴对齐）
     * @param vx,vy 入边方向（单位向量，轴对齐）
     * @param angleU u 轴在全局坐标里的角度（弧度）
     * @param r     钳制后的圆角半径
     * @param uSpan 角点沿 u 方向到短边中点的距离（halfW 或 halfH）
     * @param vSpan 角点沿 v 方向到短边中点的距离（halfW 或 halfH）
     */
    private static void emitCorner(Path path, boolean first,
                                   float ox, float oy,
                                   int ux, int uy, int vx, int vy,
                                   float angleU,
                                   float r, float uSpan, float vSpan) {
        // 半径越接近短边一半，外延和圆弧越短，逐渐过渡到胶囊 profile
        double fracV = clamp01((vSpan / (double) r - 1.0) / EXT);
        double fracU = clamp01((uSpan / (double) r - 1.0) / EXT);
        double minF = Math.min(fracV, fracU);
        double baseExt = lerp(CAP_EXT, EXT, minF);
        double extV = baseExt * fracV;
        double extU = baseExt * fracU;
        double curvV = lerp(1.0, CURV, fracV);
        double curvU = lerp(1.0, CURV, fracU);
        double arcFrac = lerp(0.0, ARC_FRAC, minF);
        double arcCurv = lerp(1.0, CURV, minF);

        baseBezier(extV, arcFrac, curvV, arcCurv, B1);
        baseBezier(extU, arcFrac, curvU, arcCurv, B2);

        float rd = r;
        // 起点：入边上的 (0, r + r*extV)
        float sx = gx(ox, oy, ux, uy, vx, vy, 0f, (float) (rd + rd * extV));
        float sy = gy(ox, oy, ux, uy, vx, vy, 0f, (float) (rd + rd * extV));
        if (first) path.moveTo(sx, sy);
        else path.lineTo(sx, sy);

        // 第一段贝塞尔：从入边转向圆弧起点
        float c1x = gx(ox, oy, ux, uy, vx, vy, B1[3] * rd, rd - B1[2] * rd);
        float c1y = gy(ox, oy, ux, uy, vx, vy, B1[3] * rd, rd - B1[2] * rd);
        float c2x = gx(ox, oy, ux, uy, vx, vy, B1[5] * rd, rd - B1[4] * rd);
        float c2y = gy(ox, oy, ux, uy, vx, vy, B1[5] * rd, rd - B1[4] * rd);
        float ex = gx(ox, oy, ux, uy, vx, vy, B1[7] * rd, rd - B1[6] * rd);
        float ey = gy(ox, oy, ux, uy, vx, vy, B1[7] * rd, rd - B1[6] * rd);
        path.cubicTo(c1x, c1y, c2x, c2y, ex, ey);

        // 中间的小圆弧：半径按 arcCurv 缩放，圆心向角的内侧挪一点
        double sweep = HALF_PI * arcFrac;
        if (sweep > 1e-4) {
            double radiusScale = 1.0 / arcCurv;
            double rad = rd * radiusScale;
            double shift = rd * (1.0 - radiusScale) * INV_SQRT2;
            // 圆心沿中点方向（225°，指向角的内侧）往里挪 shift 对应的偏移再映射到全局
            float cx = gx(ox, oy, ux, uy, vx, vy, (float) (rd - shift), (float) (rd - shift));
            float cy = gy(ox, oy, ux, uy, vx, vy, (float) (rd - shift), (float) (rd - shift));
            float a = (float) (Math.PI + (HALF_PI - sweep) * 0.5 + angleU);
            path.arcTo(cx - (float) rad, cy - (float) rad, cx + (float) rad, cy + (float) rad,
                    (float) Math.toDegrees(a), (float) Math.toDegrees(sweep), false);
        }

        // 第二段贝塞尔：从圆弧终点接到出边
        c1x = gx(ox, oy, ux, uy, vx, vy, rd - B2[4] * rd, B2[5] * rd);
        c1y = gy(ox, oy, ux, uy, vx, vy, rd - B2[4] * rd, B2[5] * rd);
        c2x = gx(ox, oy, ux, uy, vx, vy, rd - B2[2] * rd, B2[3] * rd);
        c2y = gy(ox, oy, ux, uy, vx, vy, rd - B2[2] * rd, B2[3] * rd);
        ex = gx(ox, oy, ux, uy, vx, vy, rd - B2[0] * rd, B2[1] * rd);
        ey = gy(ox, oy, ux, uy, vx, vy, rd - B2[0] * rd, B2[1] * rd);
        path.cubicTo(c1x, c1y, c2x, c2y, ex, ey);
    }

    /** 局部 (a,b) → 全局 x。u、v 是轴对齐的单位向量（±1/0），这里只做一次乘法。 */
    private static float gx(float ox, float oy, int ux, int uy, int vx, int vy, float a, float b) {
        return ox + a * ux + b * vx;
    }

    /** 局部 (a,b) → 全局 y。 */
    private static float gy(float ox, float oy, int ux, int uy, int vx, int vy, float a, float b) {
        return oy + a * uy + b * vy;
    }

    /**
     * 单位圆角的 G2 过渡三次贝塞尔（与 Capsule 的 G2ContinuityProfile.createBaseBezier 一致）。
     * 起点固定在 (-ext, 0)，终点与切线由圆弧参数决定，起始曲率为 0。
     */
    private static void baseBezier(double ext, double arcFrac, double bezCurv, double arcCurv, float[] out) {
        double arcAngle = HALF_PI * arcFrac;
        double phi = (HALF_PI - arcAngle) * 0.5;
        double sinPhi = Math.sin(phi), cosPhi = Math.cos(phi);
        if (bezCurv == 1.0 && arcCurv == 1.0) {
            double k = sinPhi / (1.0 + cosPhi);
            out[0] = (float) -ext;
            out[1] = 0f;
            out[2] = (float) ((1.0 - 1.5 / (1.0 + cosPhi)) * k);
            out[3] = 0f;
            out[4] = (float) k;
            out[5] = 0f;
            out[6] = (float) sinPhi;
            out[7] = (float) (1.0 - cosPhi);
            return;
        }
        double radiusScale = 1.0 / arcCurv;
        double shift = 1.0 - radiusScale;
        double p0x = -ext;
        double p3x = INV_SQRT2 * shift + sinPhi * radiusScale;
        double p3y = 1.0 - INV_SQRT2 * shift - cosPhi * radiusScale;
        if (Math.abs(sinPhi) < 1e-12) {
            out[0] = (float) p0x;
            out[1] = 0f;
            out[2] = (float) p0x;
            out[3] = 0f;
            out[4] = (float) p3x;
            out[5] = (float) p3y;
            out[6] = (float) p3x;
            out[7] = (float) p3y;
            return;
        }
        double c = 1.5 * bezCurv;
        double det = sinPhi;
        double dx = p3x - p0x;
        double dy = p3y;
        double u = -dy;
        double v = dy * cosPhi - dx * sinPhi;
        double len0 = -v / det - c * u * u / det / det / det;
        double len1 = -u / det;
        double p1x = p0x + Math.max(len0, 0.0);
        double p2x = p3x - Math.max(len1 * cosPhi, 0.0);
        double p2y = p3y - Math.max(len1 * sinPhi, 0.0);
        out[0] = (float) p0x;
        out[1] = 0f;
        out[2] = (float) p1x;
        out[3] = 0f;
        out[4] = (float) p2x;
        out[5] = (float) p2y;
        out[6] = (float) p3x;
        out[7] = (float) p3y;
    }

    private static double clamp01(double v) {
        if (Double.isNaN(v)) return 0.0;
        if (v < 0.0) return 0.0;
        if (v > 1.0) return 1.0;
        return v;
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }
}
