package com.circle.gomoku;

import java.util.ArrayList;
import java.util.Random;

/** 2048 核心逻辑。 */
public class G2048 {

    public final int N;
    public int[][] c;
    public long score = 0;
    public boolean over = false, won = false;
    private static final Random RND = new Random();

    public G2048(int n) {
        N = n;
        c = new int[n][n];
        addRandom();
        addRandom();
    }

    public void restart() {
        for (int y = 0; y < N; y++) for (int x = 0; x < N; x++) c[y][x] = 0;
        score = 0;
        over = false;
        won = false;
        addRandom();
        addRandom();
    }

    public void addRandom() {
        ArrayList<int[]> empty = new ArrayList<>();
        for (int y = 0; y < N; y++)
            for (int x = 0; x < N; x++)
                if (c[y][x] == 0) empty.add(new int[]{x, y});
        if (empty.isEmpty()) return;
        int[] p = empty.get(RND.nextInt(empty.size()));
        c[p[1]][p[0]] = RND.nextDouble() < 0.9 ? 2 : 4;
    }

    private int get(int dir, int i, int j) {
        switch (dir) {
            case 0: return c[j][i];
            case 2: return c[N - 1 - j][i];
            case 3: return c[i][j];
            default: return c[i][N - 1 - j];
        }
    }

    private void set(int dir, int i, int j, int v) {
        switch (dir) {
            case 0: c[j][i] = v; break;
            case 2: c[N - 1 - j][i] = v; break;
            case 3: c[i][j] = v; break;
            default: c[i][N - 1 - j] = v; break;
        }
    }

    public boolean move(int dir) {
        if (over) return false;
        boolean changed = false;
        for (int i = 0; i < N; i++) {
            int[] line = new int[N];
            int n = 0;
            for (int j = 0; j < N; j++) {
                int v = get(dir, i, j);
                if (v != 0) line[n++] = v;
            }
            int[] out = new int[N];
            int k = 0;
            for (int j = 0; j < n; j++) {
                if (j + 1 < n && line[j] == line[j + 1]) {
                    int v = line[j] * 2;
                    score += v;
                    if (v == 2048) won = true;
                    out[k++] = v;
                    j++;
                } else {
                    out[k++] = line[j];
                }
            }
            for (int j = 0; j < N; j++) {
                if (get(dir, i, j) != out[j]) changed = true;
                set(dir, i, j, out[j]);
            }
        }
        if (changed) addRandom();
        if (!canMove()) over = true;
        return changed;
    }

    public boolean canMove() {
        for (int y = 0; y < N; y++)
            for (int x = 0; x < N; x++) {
                if (c[y][x] == 0) return true;
                if (x + 1 < N && c[y][x] == c[y][x + 1]) return true;
                if (y + 1 < N && c[y][x] == c[y + 1][x]) return true;
            }
        return false;
    }

    public int maxTile() {
        int m = 0;
        for (int[] row : c) for (int v : row) m = Math.max(m, v);
        return m;
    }

    public G2048 clone2() {
        G2048 g = new G2048(N);
        g.c = new int[N][N];
        for (int y = 0; y < N; y++) System.arraycopy(c[y], 0, g.c[y], 0, N);
        g.score = score;
        g.over = over;
        g.won = won;
        return g;
    }

    // ---------------- AI ----------------

    public static double eval(G2048 g) {
        int n = g.N;
        double empty = 0;
        double mono = 0;
        double merge = 0;
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                if (g.c[y][x] == 0) empty++;
            }
        }
        for (int y = 0; y < n; y++) {
            for (int x = 0; x + 1 < n; x++) {
                int a = g.c[y][x], b = g.c[y][x + 1];
                if (a != 0 && b != 0) {
                    if (a == b) merge += Math.log(a) / Math.log(2);
                    mono -= Math.abs(Math.log(a) / Math.log(2) - Math.log(b) / Math.log(2));
                }
            }
        }
        for (int x = 0; x < n; x++) {
            for (int y = 0; y + 1 < n; y++) {
                int a = g.c[y][x], b = g.c[y + 1][x];
                if (a != 0 && b != 0) {
                    if (a == b) merge += Math.log(a) / Math.log(2);
                    mono -= Math.abs(Math.log(a) / Math.log(2) - Math.log(b) / Math.log(2));
                }
            }
        }
        double max = Math.log(g.maxTile() + 1) / Math.log(2);
        double corner = 0;
        int m = g.maxTile();
        if (g.c[0][0] == m || g.c[0][n - 1] == m || g.c[n - 1][0] == m || g.c[n - 1][n - 1] == m)
            corner = max * 2.2;
        return empty * 260 + mono * 42 + merge * 110 + corner + max * 30;
    }

    /** 返回最优方向，无路可走返回 -1。 */
    public static int bestMove(G2048 g, int level) {
        int bestDir = -1;
        double bestV = -1e18;
        for (int d = 0; d < 4; d++) {
            G2048 t = g.clone2();
            if (!t.move(d)) continue;
            double v = eval(t);
            if (level >= 3) {
                // 采样两个新块位置估计最坏情况
                double worst = 0;
                int tried = 0;
                for (int y = 0; y < t.N && tried < 4; y++) {
                    for (int x = 0; x < t.N && tried < 4; x++) {
                        if (t.c[y][x] != 0) continue;
                        G2048 u = t.clone2();
                        u.c[y][x] = 2;
                        double sub = -1e18;
                        for (int d2 = 0; d2 < 4; d2++) {
                            G2048 w = u.clone2();
                            if (!w.move(d2)) continue;
                            sub = Math.max(sub, eval(w));
                        }
                        if (sub < -1e17) sub = eval(u);
                        worst += sub;
                        tried++;
                    }
                }
                if (tried > 0) v = v * 0.55 + (worst / tried) * 0.45;
            }
            v += RND.nextDouble() * (level == 0 ? 400 : 4);
            if (v > bestV) {
                bestV = v;
                bestDir = d;
            }
        }
        return bestDir;
    }
}
