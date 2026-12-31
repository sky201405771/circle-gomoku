package com.circle.gomoku;

import java.util.Random;

/**
 * 扫雷的纯逻辑：布雷、翻开、插旗、胜负判定。
 *
 * <p>不碰 Canvas 也不碰 Android，方便单测。界面只负责把 {@link #state} 和
 * {@link #num} 画出来。</p>
 *
 * <p>首点必安全：第一次翻开时才布雷，且避开点击格及其周围 8 格
 * （雷太多、避不开时退化成只避开点击格本身）。</p>
 */
public class Mines {

    public static final int HIDDEN = 0;
    public static final int OPEN = 1;
    public static final int FLAG = 2;

    public final int rows, cols, mines;
    public final boolean[] mine;
    public final int[] num;
    public final int[] state;

    public int opened;
    public int flags;
    public boolean boom;
    public boolean win;

    private boolean placed;
    private final Random rnd;

    public Mines(int rows, int cols, int mines) {
        this(rows, cols, mines, System.nanoTime());
    }

    public Mines(int rows, int cols, int mines, long seed) {
        this.rows = Math.max(3, rows);
        this.cols = Math.max(3, cols);
        this.mines = Math.max(1, Math.min(mines, this.rows * this.cols - 1));
        mine = new boolean[this.rows * this.cols];
        num = new int[this.rows * this.cols];
        state = new int[this.rows * this.cols];
        rnd = new Random(seed);
        reset();
    }

    public void reset() {
        java.util.Arrays.fill(mine, false);
        java.util.Arrays.fill(num, 0);
        java.util.Arrays.fill(state, HIDDEN);
        opened = 0;
        flags = 0;
        boom = false;
        win = false;
        placed = false;
    }

    public int idx(int r, int c) {
        return r * cols + c;
    }

    public boolean inside(int r, int c) {
        return r >= 0 && r < rows && c >= 0 && c < cols;
    }

    public int remainMines() {
        return Math.max(0, mines - flags);
    }

    public boolean over() {
        return boom || win;
    }

    /** 首点布雷：优先避开 (r,c) 周围一圈。 */
    private void place(int r, int c) {
        int total = rows * cols;
        boolean[] ban = new boolean[total];
        ban[idx(r, c)] = true;
        boolean wide = mines <= total - 9;
        if (wide) {
            for (int dr = -1; dr <= 1; dr++) {
                for (int dc = -1; dc <= 1; dc++) {
                    if (inside(r + dr, c + dc)) ban[idx(r + dr, c + dc)] = true;
                }
            }
        }
        int need = mines;
        int guard = 0;
        while (need > 0 && guard++ < total * 40) {
            int k = rnd.nextInt(total);
            if (ban[k] || mine[k]) continue;
            mine[k] = true;
            need--;
        }
        // 极端情况下逐个补齐，保证雷数一定正确
        for (int k = 0; k < total && need > 0; k++) {
            if (!ban[k] && !mine[k]) {
                mine[k] = true;
                need--;
            }
        }
        for (int i = 0; i < rows; i++) {
            for (int j = 0; j < cols; j++) {
                num[idx(i, j)] = countAround(i, j);
            }
        }
        placed = true;
    }

    private int countAround(int r, int c) {
        int n = 0;
        for (int dr = -1; dr <= 1; dr++) {
            for (int dc = -1; dc <= 1; dc++) {
                if (dr == 0 && dc == 0) continue;
                if (inside(r + dr, c + dc) && mine[idx(r + dr, c + dc)]) n++;
            }
        }
        return n;
    }

    /**
     * 翻开一格。返回这次是否真的改变了盘面（供界面决定要不要重绘 / 播放音效）。
     */
    public boolean reveal(int r, int c) {
        if (over() || !inside(r, c)) return false;
        int i = idx(r, c);
        if (state[i] != HIDDEN) return false;
        if (!placed) place(r, c);

        if (mine[i]) {
            state[i] = OPEN;
            boom = true;
            opened++;
            return true;
        }
        flood(r, c);
        checkWin();
        return true;
    }

    /**
     * 从 (r,c) 开始翻开；遇到数字就停，遇到空白继续扩散。
     *
     * <p>入栈时就标记成已翻开——否则同一格会被多个邻居重复压栈，
     * 空盘上能把栈顶爆掉（9×9 全空时压入次数远超 81）。</p>
     */
    private void flood(int r, int c) {
        int total = rows * cols;
        int[] stack = new int[total];
        int sp = 0;
        int root = idx(r, c);
        state[root] = OPEN;
        opened++;
        stack[sp++] = root;
        while (sp > 0) {
            int i = stack[--sp];
            if (num[i] != 0) continue;
            int cr = i / cols, cc = i % cols;
            for (int dr = -1; dr <= 1; dr++) {
                for (int dc = -1; dc <= 1; dc++) {
                    if (dr == 0 && dc == 0) continue;
                    int nr = cr + dr, nc = cc + dc;
                    if (!inside(nr, nc)) continue;
                    int ni = idx(nr, nc);
                    if (state[ni] == HIDDEN && !mine[ni]) {
                        state[ni] = OPEN;
                        opened++;
                        stack[sp++] = ni;
                    }
                }
            }
        }
    }

    private void checkWin() {
        if (opened >= rows * cols - mines) {
            win = true;
            // 胜利时把剩下的雷都插旗，盘面看起来干净
            for (int i = 0; i < state.length; i++) {
                if (state[i] == HIDDEN && mine[i]) {
                    state[i] = FLAG;
                    flags++;
                }
            }
        }
    }

    /** 插旗 / 取消旗。已翻开的格子不能插旗。 */
    public boolean toggleFlag(int r, int c) {
        if (over() || !inside(r, c)) return false;
        int i = idx(r, c);
        if (state[i] == OPEN) return false;
        if (state[i] == FLAG) {
            state[i] = HIDDEN;
            flags = Math.max(0, flags - 1);
        } else {
            if (flags >= mines) return false;
            state[i] = FLAG;
            flags++;
        }
        checkWin();
        return true;
    }

    /** 长按已翻开的数字格：周围旗数正好等于数字时，翻开其余邻格（和弦）。 */
    public boolean chord(int r, int c) {
        if (over() || !inside(r, c)) return false;
        int i = idx(r, c);
        if (state[i] != OPEN || num[i] == 0) return false;
        int f = 0;
        for (int dr = -1; dr <= 1; dr++) {
            for (int dc = -1; dc <= 1; dc++) {
                if (dr == 0 && dc == 0) continue;
                if (inside(r + dr, c + dc) && state[idx(r + dr, c + dc)] == FLAG) f++;
            }
        }
        if (f != num[i]) return false;
        boolean any = false;
        for (int dr = -1; dr <= 1; dr++) {
            for (int dc = -1; dc <= 1; dc++) {
                if (dr == 0 && dc == 0) continue;
                int nr = r + dr, nc = c + dc;
                if (inside(nr, nc) && state[idx(nr, nc)] == HIDDEN) {
                    reveal(nr, nc);
                    any = true;
                }
            }
        }
        return any;
    }

    /** 剩余未翻开的非雷格数，界面用来画进度。 */
    public int remainingSafe() {
        return rows * cols - mines - opened;
    }
}
