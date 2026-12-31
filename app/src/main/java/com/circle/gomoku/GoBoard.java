package com.circle.gomoku;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Random;

/** 围棋（简化规则：禁自杀、简单劫、终局数子）。 */
public class GoBoard extends Board {

    public int koX = -1, koY = -1;
    public int capBlack = 0, capWhite = 0;   // 黑方提掉的白子 / 白方提掉的黑子
    public boolean lastPass = false;
    public int passes = 0;
    public String scoreText = "";

    private static final Random RND = new Random();

    public GoBoard(int n) {
        cols = n;
        rows = n;
        cells = new int[n][n];
        setup();
    }

    @Override
    public String title() {
        return "围棋";
    }

    @Override
    public String sideName(int color) {
        return color == 1 ? "黑棋" : "白棋";
    }

    @Override
    public boolean playable(int x, int y) {
        return x >= 0 && y >= 0 && x < cols && y < rows && cells[y][x] == 0
                && !(x == koX && y == koY);
    }

    private boolean in(int x, int y) {
        return x >= 0 && y >= 0 && x < cols && y < rows;
    }

    private static final int[][] D = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** 返回该点所在棋块的气数，并把块内点收进 out。 */
    private int group(int x, int y, ArrayList<int[]> out) {
        int color = cells[y][x];
        boolean[][] seen = new boolean[rows][cols];
        ArrayDeque<int[]> q = new ArrayDeque<>();
        q.add(new int[]{x, y});
        seen[y][x] = true;
        int libs = 0;
        boolean[][] libSeen = new boolean[rows][cols];
        while (!q.isEmpty()) {
            int[] p = q.poll();
            if (out != null) out.add(p);
            for (int[] d : D) {
                int nx = p[0] + d[0], ny = p[1] + d[1];
                if (!in(nx, ny)) continue;
                if (cells[ny][nx] == 0) {
                    if (!libSeen[ny][nx]) {
                        libSeen[ny][nx] = true;
                        libs++;
                    }
                } else if (cells[ny][nx] == color && !seen[ny][nx]) {
                    seen[ny][nx] = true;
                    q.add(new int[]{nx, ny});
                }
            }
        }
        return libs;
    }

    private boolean hasLiberty(int x, int y) {
        return group(x, y, null) > 0;
    }

    /** 模拟落子，返回提子数；-1 表示非法（自杀/占位）。 */
    private int simulate(int x, int y, int color) {
        if (!in(x, y) || cells[y][x] != 0) return -1;
        cells[y][x] = color;
        int opp = 3 - color;
        int captured = 0;
        for (int[] d : D) {
            int nx = x + d[0], ny = y + d[1];
            if (in(nx, ny) && cells[ny][nx] == opp && !hasLiberty(nx, ny)) {
                ArrayList<int[]> block = new ArrayList<>();
                group(nx, ny, block);
                for (int[] p : block) cells[p[1]][p[0]] = 0;
                captured += block.size();
            }
        }
        if (!hasLiberty(x, y)) {
            return -1;
        }
        return captured;
    }

    @Override
    public boolean place(int x, int y, boolean silent) {
        if (over || !playable(x, y)) return false;
        int color = turn;
        int[][] before = copy();
        int cap = simulate(x, y, color);
        if (cap < 0) {
            cells = before;
            return false;
        }
        snapshotBefore(before, color);
        history.add(new int[]{x, y, color});
        lastX = x;
        lastY = y;
        lastPass = false;
        passes = 0;
        if (color == 1) capBlack += cap;
        else capWhite += cap;

        // 简单劫：单子提一子时记录禁着点
        if (cap == 1) {
            ArrayList<int[]> self = new ArrayList<>();
            int libs = group(x, y, self);
            if (self.size() == 1 && libs == 1) {
                // 找被提的位置
                int kx = -1, ky = -1;
                for (int[] d : D) {
                    int nx = x + d[0], ny = y + d[1];
                    if (in(nx, ny) && cells[ny][nx] == 0) {
                        kx = nx;
                        ky = ny;
                    }
                }
                koX = kx;
                koY = ky;
            } else {
                koX = koY = -1;
            }
        } else {
            koX = koY = -1;
        }
        turn = 3 - color;
        if (!silent && cap > 0) Sfx.capture();
        else if (!silent) Sfx.place(color == 1);
        checkBoardFull();
        return true;
    }

    private void snapshotBefore(int[][] before, int color) {
        Snap s = new Snap();
        s.c = before;
        s.turn = color;
        s.lastX = lastX;
        s.lastY = lastY;
        s.extra = koX < 0 ? -1 : koX * 100 + koY;
        snaps.add(s);
        if (snaps.size() > 400) snaps.remove(0);
    }

    @Override
    protected int extraState() {
        return koX < 0 ? -1 : koX * 100 + koY;
    }

    @Override
    protected void restoreExtra(int v) {
        if (v < 0) {
            koX = koY = -1;
        } else {
            koX = v / 100;
            koY = v % 100;
        }
        passes = 0;
    }

    public void pass() {
        if (over) return;
        snapshot();
        history.add(new int[]{-1, -1, turn});
        passes++;
        lastPass = true;
        koX = koY = -1;
        lastX = lastY = -1;
        turn = 3 - turn;
        if (passes >= 2) {
            over = true;
            scoreGame();
        }
    }

    /** 立即结束并数子（休闲玩法）。 */
    public void finishNow() {
        if (over) return;
        over = true;
        scoreGame();
        Sfx.win();
    }

    private void checkBoardFull() {
        for (int y = 0; y < rows; y++)
            for (int x = 0; x < cols; x++)
                if (cells[y][x] == 0) return;
        over = true;
        scoreGame();
    }

    /** 面积法数子：空区被单色包围则归该方。 */
    public void scoreGame() {
        boolean[][] seen = new boolean[rows][cols];
        int blackArea = 0, whiteArea = 0, neutral = 0;
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < cols; x++) {
                if (cells[y][x] == 1) blackArea++;
                else if (cells[y][x] == 2) whiteArea++;
                else if (!seen[y][x]) {
                    ArrayDeque<int[]> q = new ArrayDeque<>();
                    ArrayList<int[]> region = new ArrayList<>();
                    q.add(new int[]{x, y});
                    seen[y][x] = true;
                    boolean touchB = false, touchW = false;
                    while (!q.isEmpty()) {
                        int[] p = q.poll();
                        region.add(p);
                        for (int[] d : D) {
                            int nx = p[0] + d[0], ny = p[1] + d[1];
                            if (!in(nx, ny)) continue;
                            if (cells[ny][nx] == 1) touchB = true;
                            else if (cells[ny][nx] == 2) touchW = true;
                            else if (!seen[ny][nx]) {
                                seen[ny][nx] = true;
                                q.add(new int[]{nx, ny});
                            }
                        }
                    }
                    if (touchB && !touchW) blackArea += region.size();
                    else if (touchW && !touchB) whiteArea += region.size();
                    else neutral += region.size();
                }
            }
        }
        blackArea += capWhite;
        whiteArea += capBlack;
        winner = blackArea == whiteArea ? 0 : (blackArea > whiteArea ? 1 : 2);
        result = "黑 " + blackArea + " · 白 " + whiteArea + (winner == 0 ? "，和棋" : "，"
                + (winner == 1 ? "黑胜" : "白胜"));
        scoreText = result;
    }

    // ---------------- AI ----------------

    private ArrayList<int[]> candidates() {
        ArrayList<int[]> list = new ArrayList<>();
        boolean any = false;
        for (int y = 0; y < rows; y++)
            for (int x = 0; x < cols; x++)
                if (cells[y][x] != 0) any = true;
        if (!any) {
            int c = cols / 2;
            list.add(new int[]{c, c});
            list.add(new int[]{c - 2, c - 2});
            list.add(new int[]{c + 2, c + 2});
            return list;
        }
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < cols; x++) {
                if (cells[y][x] != 0) continue;
                boolean near = false;
                for (int dy = -2; dy <= 2 && !near; dy++) {
                    for (int dx = -2; dx <= 2; dx++) {
                        int nx = x + dx, ny = y + dy;
                        if (in(nx, ny) && cells[ny][nx] != 0) {
                            near = true;
                            break;
                        }
                    }
                }
                if (near) list.add(new int[]{x, y});
            }
        }
        return list;
    }

    @Override
    public int[] think(int level, int color) {
        ArrayList<int[]> cand = candidates();
        if (cand.isEmpty()) return null;
        int opp = 3 - color;
        ArrayList<int[]> legal = new ArrayList<>();
        int[] best = null;
        double bestScore = -1e9;
        int limit = level >= 3 ? 90 : 60;
        int cnt = 0;
        for (int[] p : cand) {
            if (cnt++ > limit) break;
            int[][] before = copy();
            int cap = simulate(p[0], p[1], color);
            if (cap < 0) {
                cells = before;
                continue;
            }
            cells = before;
            legal.add(p);
            if (cap > 0) return p;   // 能提子先提

            double s = 0;
            // 邻近关系
            for (int[] d : D) {
                int nx = p[0] + d[0], ny = p[1] + d[1];
                if (in(nx, ny)) {
                    if (cells[ny][nx] == color) s += 3;
                    else if (cells[ny][nx] == opp) s += 2.2;
                }
            }
            // 偏好三四线
            int edge = Math.min(Math.min(p[0], cols - 1 - p[0]), Math.min(p[1], rows - 1 - p[1]));
            if (edge == 2 || edge == 3) s += 5;
            else if (edge == 1) s += 1;
            else if (edge == 0) s -= 6;
            // 中腹价值随进程提升
            if (history.size() > cols * 2) {
                float c0 = (cols - 1) / 2f;
                double dist = Math.hypot(p[0] - c0, p[1] - c0) / (cols * 0.5);
                s += (1 - dist) * 4;
            }
            // 自身气与对方气
            cells[p[1]][p[0]] = color;
            int myLib = group(p[0], p[1], null);
            cells[p[1]][p[0]] = 0;
            if (myLib <= 1) s -= 40;
            else if (myLib == 2) s -= 6;
            else if (myLib >= 4) s += 4;
            s += RND.nextDouble() * (level == 0 ? 60 : level == 1 ? 22 : 6);
            if (s > bestScore) {
                bestScore = s;
                best = p;
            }
        }
        if (best == null && !legal.isEmpty()) best = legal.get(0);
        if (level == 0 && legal.size() > 1 && RND.nextDouble() < 0.55) {
            return legal.get(RND.nextInt(legal.size()));
        }
        return best;
    }

    @Override
    public boolean apply(int[] mv, boolean silent) {
        return place(mv[0], mv[1], silent);
    }

    // ---------------- 绘制 ----------------

    @Override
    public void draw(Canvas c, RectF area, int hx, int hy) {
        float pad = area.width() * 0.06f;
        float cell = (area.width() - pad * 2) / (cols - 1);
        float ox = area.left + pad;
        float oy = area.top + (area.height() - cell * (rows - 1)) / 2f;

        P.reset();
        P.setAntiAlias(true);
        P.setStyle(Paint.Style.FILL);
        P.setColor(0xFF17130E);
        c.drawRoundRect(area, area.width() * 0.03f, area.width() * 0.03f, P);

        P.setStyle(Paint.Style.STROKE);
        P.setStrokeWidth(Math.max(1f, cell * 0.035f));
        P.setColor(0xFF6E5740);
        for (int i = 0; i < cols; i++) {
            c.drawLine(ox, oy + i * cell, ox + (cols - 1) * cell, oy + i * cell, P);
            c.drawLine(ox + i * cell, oy, ox + i * cell, oy + (rows - 1) * cell, P);
        }
        P.setStyle(Paint.Style.FILL);
        P.setColor(0xFF8B7355);
        int[] sp = cols == 19 ? new int[]{3, 9, 15} : cols == 13 ? new int[]{3, 6, 9} : new int[]{2, 4, 6};
        for (int a : sp) {
            for (int b : sp) {
                c.drawCircle(ox + a * cell, oy + b * cell, Math.max(2f, cell * 0.1f), P);
            }
        }

        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < cols; x++) {
                int v = cells[y][x];
                if (v == 0) continue;
                stone(c, ox + x * cell, oy + y * cell, cell * 0.47f, v, x == lastX && y == lastY);
            }
        }
        if (hx >= 0 && hy >= 0 && playable(hx, hy)) {
            P.reset();
            P.setAntiAlias(true);
            P.setStyle(Paint.Style.STROKE);
            P.setStrokeWidth(cell * 0.1f);
            P.setColor(0xFFA8C7FA);
            c.drawCircle(ox + hx * cell, oy + hy * cell, cell * 0.42f, P);
        }
    }

    @Override
    public Board duplicate() {
        GoBoard g = new GoBoard(cols);
        for (int y = 0; y < rows; y++) System.arraycopy(cells[y], 0, g.cells[y], 0, cols);
        g.turn = turn;
        g.lastX = lastX;
        g.lastY = lastY;
        g.koX = koX;
        g.koY = koY;
        g.capBlack = capBlack;
        g.capWhite = capWhite;
        return g;
    }

    @Override
    public int[] gridOf(RectF area, float px, float py) {
        float pad = area.width() * 0.06f;
        float cell = (area.width() - pad * 2) / (cols - 1);
        float ox = area.left + pad;
        float oy = area.top + (area.height() - cell * (rows - 1)) / 2f;
        int gx = Math.round((px - ox) / cell);
        int gy = Math.round((py - oy) / cell);
        if (gx < 0 || gy < 0 || gx >= cols || gy >= rows) return null;
        float dx = px - (ox + gx * cell), dy = py - (oy + gy * cell);
        if (Math.hypot(dx, dy) > cell * 0.7f) return null;
        return new int[]{gx, gy};
    }

    @Override
    public void centerOf(RectF area, int gx, int gy, float[] out) {
        float pad = area.width() * 0.06f;
        float cell = (area.width() - pad * 2) / (cols - 1);
        out[0] = area.left + pad + gx * cell;
        out[1] = area.top + (area.height() - cell * (rows - 1)) / 2f + gy * cell;
    }
}
