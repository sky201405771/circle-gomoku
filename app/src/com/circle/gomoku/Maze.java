package com.circle.gomoku;

import java.util.Random;

/**
 * 重力迷宫：DFS 打洞生成完美迷宫 + 一颗受重力滚动的小球。
 *
 * <p>坐标以"格"为单位，球心 (bx, by) 落在连续坐标里，例如 (1.5, 1.5)
 * 表示第 1 行第 1 列格子的正中心。加速度由 {@link #step} 的调用方
 * 按传感器倾斜量给出，单位是 格 / 秒²。</p>
 */
public class Maze {

    /** 球半径（格）。通道宽 1 格，球直径 0.6 留出 0.4 的余量。 */
    public static final float R = 0.30f;

    public final int n;
    public final boolean[] wall;

    public float bx, by, vx, vy;
    public boolean done;

    private final Random rnd;

    public Maze(int n, long seed) {
        this.n = Math.max(5, n | 1);   // 强制奇数边长
        wall = new boolean[this.n * this.n];
        rnd = new Random(seed);
        generate();
    }

    public boolean wall(int r, int c) {
        if (r < 0 || c < 0 || r >= n || c >= n) return true;
        return wall[r * n + c];
    }

    public int goalR() {
        return n - 2;
    }

    public int goalC() {
        return n - 2;
    }

    /** DFS 回溯：从 (1,1) 出发，每次跨两格打通一面墙。 */
    public void generate() {
        java.util.Arrays.fill(wall, true);
        boolean[] seen = new boolean[n * n];
        int[] stack = new int[n * n];
        int sp = 0;
        int start = n + 1;
        wall[start] = false;
        seen[start] = true;
        stack[sp++] = start;

        int[] dr = {-1, 1, 0, 0};
        int[] dc = {0, 0, -1, 1};
        int[] order = {0, 1, 2, 3};

        while (sp > 0) {
            int cur = stack[sp - 1];
            int cr = cur / n, cc = cur % n;
            // 洗牌方向，迷宫才不会总是朝同一个角拐
            for (int i = 3; i > 0; i--) {
                int j = rnd.nextInt(i + 1);
                int t = order[i];
                order[i] = order[j];
                order[j] = t;
            }
            boolean carved = false;
            for (int k = 0; k < 4; k++) {
                int d = order[k];
                int nr = cr + dr[d] * 2, nc = cc + dc[d] * 2;
                if (nr <= 0 || nc <= 0 || nr >= n - 1 || nc >= n - 1) continue;
                int ni = nr * n + nc;
                if (seen[ni]) continue;
                wall[(cr + dr[d]) * n + (cc + dc[d])] = false;  // 中间那面墙
                wall[ni] = false;
                seen[ni] = true;
                stack[sp++] = ni;
                carved = true;
                break;
            }
            if (!carved) sp--;
        }
        reset();
    }

    /** 回到起点。 */
    public void reset() {
        bx = 1.5f;
        by = 1.5f;
        vx = 0f;
        vy = 0f;
        done = false;
    }

    /** 球心所在格是否可通行（考虑半径）。 */
    public boolean blocked(float x, float y) {
        int c0 = (int) Math.floor(x - R), c1 = (int) Math.floor(x + R);
        int r0 = (int) Math.floor(y - R), r1 = (int) Math.floor(y + R);
        for (int r = r0; r <= r1; r++) {
            for (int c = c0; c <= c1; c++) {
                if (wall(r, c)) return true;
            }
        }
        return false;
    }

    /**
     * 推进一步。
     *
     * @param ax 横向加速度（正 = 向右），格/秒²
     * @param ay 纵向加速度（正 = 向下），格/秒²
     * @param dt 帧间隔，秒
     */
    public void step(float ax, float ay, float dt) {
        if (done) return;
        if (dt <= 0f) return;
        if (dt > 0.05f) dt = 0.05f;   // 卡帧时别让球瞬移穿墙

        vx += ax * dt;
        vy += ay * dt;

        float damp = (float) Math.pow(0.985f, dt * 60f);
        vx *= damp;
        vy *= damp;

        float max = 7.5f;
        float sp = (float) Math.sqrt(vx * vx + vy * vy);
        if (sp > max) {
            vx = vx / sp * max;
            vy = vy / sp * max;
        }

        // 子步进：每步位移不超过 0.01 格，球再快也不会跳过一面墙
        int steps = Math.max(1, (int) Math.ceil(Math.abs(vx) * dt / 0.01f));
        steps = Math.max(steps, Math.max(1, (int) Math.ceil(Math.abs(vy) * dt / 0.01f)));
        if (steps > 40) steps = 40;
        float h = dt / steps;

        for (int i = 0; i < steps; i++) {
            float nx = bx + vx * h;
            if (blocked(nx, by)) {
                vx = -vx * 0.32f;
            } else {
                bx = nx;
            }
            float ny = by + vy * h;
            if (blocked(bx, ny)) {
                vy = -vy * 0.32f;
            } else {
                by = ny;
            }
        }

        // 贴墙时的细小抖动直接吃掉，画面才稳
        if (Math.abs(vx) < 0.05f) vx = 0f;
        if (Math.abs(vy) < 0.05f) vy = 0f;

        float dx = bx - (goalC() + 0.5f);
        float dy = by - (goalR() + 0.5f);
        if (dx * dx + dy * dy < 0.09f) done = true;
    }

    /** 到终点的距离（格），用来画"越接近越亮"的提示。 */
    public float goalDist() {
        float dx = bx - (goalC() + 0.5f);
        float dy = by - (goalR() + 0.5f);
        return (float) Math.sqrt(dx * dx + dy * dy);
    }
}
