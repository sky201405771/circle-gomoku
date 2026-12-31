package com.circle.gomoku;

import java.util.ArrayList;
import java.util.Random;

/**
 * 台球的物理与规则，不含任何绘制代码。
 *
 * 世界坐标固定成 100×50 的桌面（真实球桌就是 2:1），球半径 1.75。
 * 界面层只需要把这块矩形等比映射到屏幕上，物理永远在同一个尺度里跑，
 * 圆的、方的、大的、小的屏幕手感完全一致。
 *
 * 时间步进是自适应的：按当前最快球速切子步，每个子步位移不超过 0.7 个球半径，
 * 球再快也不会一帧穿过袋口或穿过另一颗球。
 *
 * 摩擦用恒定滚动阻力（速度每秒掉固定值），这是真实台球桌的行为：球从头到尾
 * 匀减速，尾巴干脆，不会像指数衰减那样最后几厘米磨半天。
 */
public class Pool {

    // ---------------- 桌面几何 ----------------
    public static final float W = 100f;
    public static final float H = 50f;
    public static final float R = 2.4f;
    /**
     * 袋口半径。直径 10.4 对球径 4.8，约 2.2 倍——真实台球桌就是这个比例，
     * 之前取 4.1 时袋口有效宽度只比球宽一点点，稍微偏一点就弹库弹回来。
     */
    public static final float POCKET = 5.8f;

    /** 六个袋：四角 + 上下中袋。 */
    public static final float[][] POCKETS = {
            {0, 0}, {W / 2f, 0}, {W, 0},
            {0, H}, {W / 2f, H}, {W, H},
    };

    /** 开球时母球的位置，也是母球落袋后的复位点。 */
    public static final float CUE_X = 26f, CUE_Y = H / 2f;

    // ---------------- 运动参数 ----------------
    /**
     * 滚动阻力，世界单位/秒²。线速度每秒掉这么多，跟车速踩刹车一样。
     * 34 时满力一杆滑 288（近三个桌长），4.1 秒停稳——和真台球满杆的节奏一致。
     */
    private static final float ROLL_A = 50f;
    /** 低速段再加一道阻力，把最后几厘米的"黏着"收掉。 */
    private static final float LOW_A = 34f;
    private static final float LOW_V = 10f;
    /** 低于这个速度直接判停，否则会有永远抖动的"残速"。 */
    private static final float STOP_V = 0.6f;
    /** 库边损耗。 */
    private static final float RAIL_E = 0.86f;
    /** 球球碰撞恢复系数。 */
    private static final float BALL_E = 0.96f;
    /** 满力初速度（世界单位/秒）。 */
    public static final float MAX_V = 210f;

    /** 目标球配色，按 1~7 号。 */
    private static final int[] COLORS = {
            0xFFE8C43A, 0xFF2F6BD8, 0xFFD8453C, 0xFF8E5BD0,
            0xFFE08A3C, 0xFF3E9E63, 0xFF9B3B34,
    };

    public static class Ball {
        public float x, y, vx, vy;
        /** 本子步开始时的位置，碰撞求接触时刻要用。 */
        float ox, oy;
        /** 0 = 母球，1.. 为目标球。 */
        public int id;
        public boolean in;

        Ball(int id, float x, float y) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.ox = x;
            this.oy = y;
        }

        public float speed() {
            return (float) Math.sqrt(vx * vx + vy * vy);
        }
    }

    public final ArrayList<Ball> balls = new ArrayList<>();
    public final Ball cue;

    /** 杆数（含犯规）。 */
    public int shots = 0;
    /** 犯规次数：母球落袋。 */
    public int fouls = 0;
    /** 当前这一杆是否已经结束（所有球停稳）。 */
    public boolean moving = false;
    /** 最近一次落袋的球心位置，给界面做闪光用。 */
    public float pocketX, pocketY;
    public boolean won = false;

    private final Random rnd = new Random();

    public Pool() {
        cue = new Ball(0, CUE_X, CUE_Y);
        balls.add(cue);
        rack();
    }

    /**
     * 三角摆球：1 / 2 / 3，共 6 颗，顶点朝母球。
     *
     * 行内间距必须是整两倍球径，行间横向拉 √3·R、纵向错开半格，
     * 相邻球的距离才刚好等于球径（等边三角形）。这条不成立的话，
     * 开球第一帧就会自己弹开。
     */
    private void rack() {
        float dx = R * 1.78f;      // 行距 ≈ √3 · R
        float dy = R * 2.02f;      // 行内间距，留一丝缝
        float x0 = 66f;
        int[] rows = {1, 2, 3};
        int id = 1;
        for (int r = 0; r < rows.length; r++) {
            int n = rows[r];
            for (int i = 0; i < n; i++) {
                float y = H / 2f + (i - (n - 1) / 2f) * dy;
                balls.add(new Ball(id, x0 + r * dx, y));
                id++;
            }
        }
    }

    public int targetsLeft() {
        int n = 0;
        for (Ball b : balls) if (b.id > 0 && !b.in) n++;
        return n;
    }

    public int targetsTotal() {
        return balls.size() - 1;
    }

    /** 是否所有球都停住了，可以再次击球。 */
    public boolean idle() {
        return !moving && !won;
    }

    /**
     * 击球。
     *
     * @param ang   方向，弧度，屏幕坐标（+x 向右，+y 向下）
     * @param power 0~1
     */
    public void shoot(float ang, float power) {
        if (moving || won) return;
        float p = Math.max(0.04f, Math.min(1f, power));
        cue.vx = (float) Math.cos(ang) * MAX_V * p;
        cue.vy = (float) Math.sin(ang) * MAX_V * p;
        shots++;
        moving = true;
    }

    /** 直接把某一杆的初速度塞进来（测试与托管用）。 */
    public void shootRaw(float vx, float vy) {
        if (moving || won) return;
        cue.vx = vx;
        cue.vy = vy;
        shots++;
        moving = true;
    }

    /**
     * 推进 dt 秒。返回这一帧是否有球落袋（用于配音）。
     */
    public boolean step(float dt) {
        if (!moving) return false;
        if (dt <= 0f) return false;
        if (dt > 0.1f) dt = 0.1f;

        boolean pocketed = false;
        // 子步数按最快球速定：一子步的位移不超过 0.7 个球半径，
        // 60 帧下通常只要 1~2 步，掉帧到 100ms 时自动加到 9 步。
        float maxV = 0f;
        for (Ball b : balls) {
            if (!b.in) maxV = Math.max(maxV, b.speed());
        }
        int steps = (int) Math.ceil(maxV * dt / (R * 0.7f));
        steps = Math.max(1, Math.min(24, steps));
        float sub = dt / steps;
        for (int s = 0; s < steps; s++) {
            // 所有球都记下起点：碰撞求接触时刻时，静止球的位移为 0，退化成当前位置
            for (Ball b : balls) {
                b.ox = b.x;
                b.oy = b.y;
            }
            boolean any = false;
            for (Ball b : balls) {
                if (b.in) continue;
                float sp = b.speed();
                if (sp < 1e-4f) continue;
                any = true;
                b.x += b.vx * sub;
                b.y += b.vy * sub;
                // 恒定滚动阻力：速度线性下降，停得干脆
                float a = ROLL_A + (sp < LOW_V ? LOW_A : 0f);
                float ns = sp - a * sub;
                if (ns < 0f) ns = 0f;
                float k = ns / sp;
                b.vx *= k;
                b.vy *= k;
            }
            if (!any) break;
            magnet(sub);
            bounce();
            collide();
            if (catchPockets()) pocketed = true;
        }

        // 停稳判定
        boolean still = true;
        for (Ball b : balls) {
            if (b.in) continue;
            if (b.speed() > STOP_V) {
                still = false;
                break;
            }
        }
        if (still) {
            for (Ball b : balls) {
                if (!b.in) {
                    b.vx = 0;
                    b.vy = 0;
                }
            }
            moving = false;
            if (cue.in) {
                fouls++;
                respawnCue();
            }
        }
        if (targetsLeft() == 0) {
            won = true;
            moving = false;
        }
        return pocketed;
    }

    /**
     * 袋口漏斗：真实球袋边缘是斜切的，球擦到袋口会被导向袋内。
     * 这里用一段指向袋心的加速度近似——只在袋口 1.5 倍半径内、速度不过快时生效，
     * 中杆直穿的球不会被拽弯，擦袋的球才有机会掉进去。
     */
    private void magnet(float sub) {
        for (Ball b : balls) {
            if (b.in) continue;
            float sp = b.speed();
            if (sp < 0.4f || sp > 95f) continue;
            float bx = 0, by = 0, bd = Float.MAX_VALUE;
            for (float[] p : POCKETS) {
                float dx = p[0] - b.x, dy = p[1] - b.y;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                if (d < bd) { bd = d; bx = dx; by = dy; }
            }
            float range = POCKET * 1.55f;
            if (bd > range || bd < 1e-3f) continue;
            float k = 1f - bd / range;
            b.vx += bx / bd * 110f * k * k * sub;
            b.vy += by / bd * 110f * k * k * sub;
        }
    }

    /** 库边反弹：袋口那一段不设库，球才能滚进去。 */
    private void bounce() {
        for (Ball b : balls) {
            if (b.in) continue;
            float nx = b.x, ny = b.y;
            // 左右库
            if (nx < R) {
                nx = R;
                if (!nearPocketY(b.y)) b.vx = Math.abs(b.vx) * RAIL_E;
            } else if (nx > W - R) {
                nx = W - R;
                if (!nearPocketY(b.y)) b.vx = -Math.abs(b.vx) * RAIL_E;
            }
            // 上下库
            if (ny < R) {
                ny = R;
                if (!nearPocketX(b.x)) b.vy = Math.abs(b.vy) * RAIL_E;
            } else if (ny > H - R) {
                ny = H - R;
                if (!nearPocketX(b.x)) b.vy = -Math.abs(b.vy) * RAIL_E;
            }
            b.x = nx;
            b.y = ny;
        }
    }

    /** 靠近角袋/中袋的纵向开口：这一段的库边是"断"的。 */
    private boolean nearPocketY(float y) {
        return y < POCKET || y > H - POCKET;
    }

    private boolean nearPocketX(float x) {
        return x < POCKET || x > W - POCKET
                || Math.abs(x - W / 2f) < POCKET;
    }

    /** 球球碰撞：等质量弹性碰撞，沿法线交换速度分量。 */
    private void collide() {
        int n = balls.size();
        float min = R * 2f;
        for (int i = 0; i < n; i++) {
            Ball a = balls.get(i);
            if (a.in) continue;
            for (int j = i + 1; j < n; j++) {
                Ball b = balls.get(j);
                if (b.in) continue;
                float dx = b.x - a.x, dy = b.y - a.y;
                float d2 = dx * dx + dy * dy;
                if (d2 >= min * min) continue;

                /*
                 * 关键：不能拿"已经叠进去"的两个球心连线当法线。
                 * 子步位移会让母球越过接触点，连心线跟着偏几度——十来度足够让
                 * 目标球从袋口边上擦过去，玩家会觉得"明明瞄准了却打不进"。
                 * 这里用本子步的位移反解真实的接触时刻 t，把两球退回接触位置，
                 * 法线就准了。
                 */
                float t = 1f;
                float r0x = b.ox - a.ox, r0y = b.oy - a.oy;
                float rdx = (b.x - b.ox) - (a.x - a.ox);
                float rdy = (b.y - b.oy) - (a.y - a.oy);
                float qa = rdx * rdx + rdy * rdy;
                if (qa > 1e-9f) {
                    float qb = 2f * (r0x * rdx + r0y * rdy);
                    float qc = r0x * r0x + r0y * r0y - min * min;
                    float disc = qb * qb - 4f * qa * qc;
                    if (disc >= 0f) {
                        float sq = (float) Math.sqrt(disc);
                        float t1 = (-qb - sq) / (2f * qa);
                        if (t1 >= 0f && t1 <= 1f) t = t1;
                    }
                }
                if (t < 1f) {
                    a.x = a.ox + (a.x - a.ox) * t;
                    a.y = a.oy + (a.y - a.oy) * t;
                    b.x = b.ox + (b.x - b.ox) * t;
                    b.y = b.oy + (b.y - b.oy) * t;
                    dx = b.x - a.x;
                    dy = b.y - a.y;
                    d2 = dx * dx + dy * dy;
                }
                if (d2 < 1e-9f) continue;
                float d = (float) Math.sqrt(d2);
                float nx = dx / d, ny = dy / d;
                // 位置分离，避免两球黏在一起反复触发
                float push = (min - d) / 2f + 1e-3f;
                a.x -= nx * push;
                a.y -= ny * push;
                b.x += nx * push;
                b.y += ny * push;

                float va = a.vx * nx + a.vy * ny;
                float vb = b.vx * nx + b.vy * ny;
                float diff = va - vb;
                if (diff <= 0f) continue;    // 已经在分开，不用处理
                float imp = diff * BALL_E;
                a.vx -= imp * nx;
                a.vy -= imp * ny;
                b.vx += imp * nx;
                b.vy += imp * ny;
            }
        }
    }

    private boolean catchPockets() {
        boolean any = false;
        for (Ball b : balls) {
            if (b.in) continue;
            for (float[] p : POCKETS) {
                float dx = b.x - p[0], dy = b.y - p[1];
                if (dx * dx + dy * dy < POCKET * POCKET) {
                    pocketX = b.x;
                    pocketY = b.y;
                    b.in = true;
                    b.vx = b.vy = 0;
                    any = true;
                    break;
                }
            }
        }
        return any;
    }

    /** 母球复位：优先开球点，被占就沿着中线往左找空位。 */
    private void respawnCue() {
        cue.in = false;
        cue.vx = cue.vy = 0;
        for (int i = 0; i < 40; i++) {
            float x = CUE_X - i * R * 1.6f;
            if (x < R * 1.2f) break;
            if (freeSpot(x, CUE_Y)) {
                cue.x = x;
                cue.y = CUE_Y;
                return;
            }
        }
        // 整条中线都被堵死：塞进最近的空位，实在没有再退回原点
        for (float y = R; y < H - R; y += R) {
            for (float x = R; x < W / 2f; x += R) {
                if (freeSpot(x, y)) {
                    cue.x = x;
                    cue.y = y;
                    return;
                }
            }
        }
        cue.x = CUE_X;
        cue.y = CUE_Y;
    }

    private boolean freeSpot(float x, float y) {
        for (Ball b : balls) {
            if (b.in || b == cue) continue;
            float dx = b.x - x, dy = b.y - y;
            if (dx * dx + dy * dy < (R * 2.1f) * (R * 2.1f)) return false;
        }
        // 别贴着袋口重生
        for (float[] p : POCKETS) {
            float dx = p[0] - x, dy = p[1] - y;
            if (dx * dx + dy * dy < (POCKET + R) * (POCKET + R)) return false;
        }
        return true;
    }

    public int colorOf(int id) {
        if (id <= 0) return 0xFFF7F7F2;
        return COLORS[(id - 1) % COLORS.length];
    }

    /** 瞄准预测：沿这条射线，母球会先撞到谁、撞在哪个位置、目标球会往哪走。 */
    public static class Aim {
        /** 是否先碰到目标球（否则先到库边）。 */
        public boolean hitBall;
        public int id;
        /** 母球撞上去那一瞬间的球心位置（幽灵球）。 */
        public float gx, gy;
        /** 被撞的目标球中心（hitBall 时有效）。 */
        public float bx, by;
        /** 目标球被撞后的去向，单位向量。 */
        public float tx, ty;
        /** 从母球到碰撞点的距离。 */
        public float dist;
    }

    /**
     * 射线预测。纯几何：把每颗目标球当成半径 2R 的圆去解交点，取最近的一个；
     * 再和四个库边的交点比距离，谁近算谁。没有任何模拟，一帧算七颗球可以忽略。
     */
    public Aim predict(float ang) {
        Aim r = new Aim();
        float dx = (float) Math.cos(ang), dy = (float) Math.sin(ang);
        float cx = cue.x, cy = cue.y;
        float best = Float.MAX_VALUE;
        Ball hit = null;

        for (Ball b : balls) {
            if (b.in || b.id == 0) continue;
            float ex = b.x - cx, ey = b.y - cy;
            float proj = ex * dx + ey * dy;
            if (proj <= 0f) continue;
            float perp2 = ex * ex + ey * ey - proj * proj;
            float sum = R * 2f;
            if (perp2 >= sum * sum) continue;
            float t = proj - (float) Math.sqrt(sum * sum - perp2);
            if (t < 0f || t >= best) continue;
            best = t;
            hit = b;
        }

        // 库边：只比"能撞到的那一面"
        float wall = Float.MAX_VALUE;
        if (dx > 1e-5f) wall = Math.min(wall, (W - R - cx) / dx);
        if (dx < -1e-5f) wall = Math.min(wall, (R - cx) / dx);
        if (dy > 1e-5f) wall = Math.min(wall, (H - R - cy) / dy);
        if (dy < -1e-5f) wall = Math.min(wall, (R - cy) / dy);
        if (wall < 0f) wall = 0f;

        if (hit != null && best <= wall) {
            r.hitBall = true;
            r.id = hit.id;
            r.dist = best;
            r.gx = cx + dx * best;
            r.gy = cy + dy * best;
            r.bx = hit.x;
            r.by = hit.y;
            float ox = hit.x - r.gx, oy = hit.y - r.gy;
            float len = (float) Math.sqrt(ox * ox + oy * oy);
            if (len < 1e-4f) {
                r.tx = dx;
                r.ty = dy;
            } else {
                r.tx = ox / len;
                r.ty = oy / len;
            }
        } else {
            r.hitBall = false;
            r.dist = wall == Float.MAX_VALUE ? 0f : wall;
            r.gx = cx + dx * r.dist;
            r.gy = cy + dy * r.dist;
        }
        return r;
    }

    public void restart() {
        balls.clear();
        balls.add(cue);
        cue.in = false;
        cue.x = CUE_X;
        cue.y = CUE_Y;
        cue.vx = cue.vy = 0;
        shots = 0;
        fouls = 0;
        moving = false;
        won = false;
        rack();
    }

    /** 供测试：把球摆到指定位置并静止。 */
    void place(int id, float x, float y) {
        for (Ball b : balls) {
            if (b.id == id) {
                b.x = x;
                b.y = y;
                b.vx = b.vy = 0;
                b.in = false;
                return;
            }
        }
    }

    /** 供测试：造一颗临时球。 */
    Ball addBall(int id, float x, float y) {
        Ball b = new Ball(id, x, y);
        balls.add(b);
        return b;
    }

    Random random() {
        return rnd;
    }
}
