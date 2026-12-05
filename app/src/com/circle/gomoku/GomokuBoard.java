package com.circle.gomoku;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import java.util.ArrayList;
import java.util.Random;

/** 五子棋。 */
public class GomokuBoard extends Board {

    public int winAX = -1, winAY = -1, winBX = -1, winBY = -1;
    private static final Random RND = new Random();

    public GomokuBoard(int n) {
        cols = n;
        rows = n;
        cells = new int[n][n];
        setup();
    }

    @Override
    public String title() {
        return "五子棋";
    }

    @Override
    public String sideName(int color) {
        return color == 1 ? "黑棋" : "白棋";
    }

    @Override
    public boolean playable(int x, int y) {
        return x >= 0 && y >= 0 && x < cols && y < rows && cells[y][x] == 0;
    }

    @Override
    public boolean place(int x, int y, boolean silent) {
        if (over || !playable(x, y)) return false;
        snapshot();
        cells[y][x] = turn;
        history.add(new int[]{x, y, turn});
        lastX = x;
        lastY = y;
        int win = lineLen(x, y, turn);
        if (win >= 5) {
            over = true;
            winner = turn;
            result = sideName(turn) + "五连";
            if (!silent) Sfx.win();
        } else if (history.size() == cols * rows) {
            over = true;
            winner = 0;
            result = "棋盘已满，和棋";
        } else {
            turn = 3 - turn;
        }
        return true;
    }

    private int lineLen(int x, int y, int color) {
        int best = 0;
        int[][] dirs = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};
        for (int[] d : dirs) {
            int cnt = 1;
            int ax = x, ay = y, bx = x, by = y;
            while (true) {
                int nx = ax + d[0], ny = ay + d[1];
                if (nx < 0 || ny < 0 || nx >= cols || ny >= rows || cells[ny][nx] != color) break;
                ax = nx;
                ay = ny;
                cnt++;
            }
            while (true) {
                int nx = bx - d[0], ny = by - d[1];
                if (nx < 0 || ny < 0 || nx >= cols || ny >= rows || cells[ny][nx] != color) break;
                bx = nx;
                by = ny;
                cnt++;
            }
            if (cnt >= 5 && cnt > best) {
                best = cnt;
                winAX = ax;
                winAY = ay;
                winBX = bx;
                winBY = by;
            }
        }
        return best;
    }

    // ---------------- AI ----------------

    private boolean in(int x, int y) {
        return x >= 0 && y >= 0 && x < cols && y < rows;
    }

    private boolean near(int x, int y, int r) {
        for (int dy = -r; dy <= r; dy++) {
            for (int dx = -r; dx <= r; dx++) {
                int nx = x + dx, ny = y + dy;
                if (in(nx, ny) && cells[ny][nx] != 0) return true;
            }
        }
        return false;
    }

    private ArrayList<int[]> candidates() {
        ArrayList<int[]> list = new ArrayList<>();
        boolean any = false;
        for (int y = 0; y < rows; y++)
            for (int x = 0; x < cols; x++)
                if (cells[y][x] != 0) any = true;
        if (!any) {
            list.add(new int[]{cols / 2, rows / 2});
            return list;
        }
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < cols; x++) {
                if (cells[y][x] == 0 && near(x, y, 2)) list.add(new int[]{x, y});
            }
        }
        return list;
    }

    /** 在该点落 color 子的形态分。 */
    private double scoreAt(int x, int y, int color) {
        double total = 0;
        int[][] dirs = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};
        for (int[] d : dirs) {
            int cnt = 1;
            int ax = x, ay = y, bx = x, by = y;
            while (true) {
                int nx = ax + d[0], ny = ay + d[1];
                if (!in(nx, ny) || cells[ny][nx] != color) break;
                ax = nx;
                ay = ny;
                cnt++;
            }
            while (true) {
                int nx = bx - d[0], ny = by - d[1];
                if (!in(nx, ny) || cells[ny][nx] != color) break;
                bx = nx;
                by = ny;
                cnt++;
            }
            int open = 0;
            if (in(ax + d[0], ay + d[1]) && cells[ay + d[1]][ax + d[0]] == 0) open++;
            if (in(bx - d[0], by - d[1]) && cells[by - d[1]][bx - d[0]] == 0) open++;

            if (cnt >= 5) total += 10000000;
            else if (cnt == 4) total += open == 2 ? 1000000 : (open == 1 ? 120000 : 0);
            else if (cnt == 3) total += open == 2 ? 52000 : (open == 1 ? 1400 : 0);
            else if (cnt == 2) total += open == 2 ? 900 : (open == 1 ? 90 : 0);
            else total += open == 2 ? 24 : 6;
        }
        return total;
    }

    private double evalPoint(int x, int y, int color) {
        cells[y][x] = color;
        double s = scoreAt(x, y, color);
        cells[y][x] = 0;
        return s;
    }

    @Override
    public int[] think(int level, int color) {
        ArrayList<int[]> cand = candidates();
        if (cand.isEmpty()) return null;
        if (cand.size() == 1) return cand.get(0);
        int opp = 3 - color;

        if (level == 0) {
            // 白痴：几乎随机，只保留一点点常识
            if (RND.nextDouble() < 0.75) return cand.get(RND.nextInt(cand.size()));
        }

        double defW = level == 0 ? 0.30 : level == 1 ? 0.62 : level == 2 ? 0.86 : 0.96;

        // 先看必胜点
        for (int[] p : cand) {
            if (evalPoint(p[0], p[1], color) >= 10000000) return p;
        }
        // 再堵对手的必胜点
        if (level >= 1) {
            for (int[] p : cand) {
                if (evalPoint(p[0], p[1], opp) >= 10000000) return p;
            }
        }
        // 挡活四
        if (level >= 2) {
            for (int[] p : cand) {
                if (evalPoint(p[0], p[1], opp) >= 1000000) return p;
            }
        }

        double bestScore = -1;
        int[] best = cand.get(0);
        for (int[] p : cand) {
            double my = evalPoint(p[0], p[1], color);
            double th = evalPoint(p[0], p[1], opp);
            double v = my * 1.02 + th * defW;
            v += RND.nextDouble() * (level == 0 ? 90000 : level == 1 ? 3000 : 60);
            if (v > bestScore) {
                bestScore = v;
                best = p;
            }
        }

        if (level >= 4) {
            // 两层：自己下完后，对手最强回应所造成的威胁
            ArrayList<int[]> top = new ArrayList<>();
            double cut = bestScore * 0.55;
            for (int[] p : cand) {
                double my = evalPoint(p[0], p[1], color);
                double th = evalPoint(p[0], p[1], opp);
                if (my + th * defW >= cut) top.add(p);
                if (top.size() >= 7) break;
            }
            double bestV = -1e18;
            for (int[] p : top) {
                cells[p[1]][p[0]] = color;
                double worst = 0;
                for (int[] q : cand) {
                    if (q[0] == p[0] && q[1] == p[1]) continue;
                    double s = evalPoint(q[0], q[1], opp);
                    if (s > worst) worst = s;
                }
                cells[p[1]][p[0]] = 0;
                double my = evalPoint(p[0], p[1], color);
                double v = my - worst * 0.92;
                if (v > bestV) {
                    bestV = v;
                    best = p;
                }
            }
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
        float pad = area.width() * 0.055f;
        float cell = (area.width() - pad * 2) / (cols - 1);
        float ox = area.left + pad;
        float oy = area.top + (area.height() - cell * (rows - 1)) / 2f;

        P.reset();
        P.setAntiAlias(true);
        P.setStyle(Paint.Style.FILL);
        P.setColor(0xFF141416);
        c.drawRoundRect(new RectF(area.left, area.top, area.right, area.bottom),
                area.width() * 0.03f, area.width() * 0.03f, P);

        P.setStyle(Paint.Style.STROKE);
        P.setStrokeWidth(Math.max(1f, cell * 0.028f));
        P.setColor(0xFF43434A);
        for (int i = 0; i < cols; i++) {
            c.drawLine(ox, oy + i * cell, ox + (cols - 1) * cell, oy + i * cell, P);
            c.drawLine(ox + i * cell, oy, ox + i * cell, oy + (rows - 1) * cell, P);
        }
        P.setStyle(Paint.Style.FILL);
        P.setColor(0xFF6E6E78);
        int[][] stars = cols == 19 ? new int[][]{{3, 3}, {9, 3}, {15, 3}, {3, 9}, {9, 9}, {15, 9}, {3, 15}, {9, 15}, {15, 15}}
                : cols == 15 ? new int[][]{{3, 3}, {11, 3}, {7, 7}, {3, 11}, {11, 11}}
                : new int[][]{{3, 3}, {3, 9}, {6, 6}, {9, 3}, {9, 9}};
        for (int[] s : stars) {
            if (s[0] < cols && s[1] < rows)
                c.drawCircle(ox + s[0] * cell, oy + s[1] * cell, Math.max(2f, cell * 0.09f), P);
        }

        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < cols; x++) {
                int v = cells[y][x];
                if (v == 0) continue;
                stone(c, ox + x * cell, oy + y * cell, cell * 0.45f, v, false);
            }
        }
        if (lastX >= 0 && !over) {
            lastMark(c, ox + lastX * cell, oy + lastY * cell, cell * 0.45f, cells[lastY][lastX]);
        }
        if (over && winner != 0 && winAX >= 0) {
            P.reset();
            P.setAntiAlias(true);
            P.setStyle(Paint.Style.STROKE);
            P.setStrokeWidth(cell * 0.16f);
            P.setColor(0x66FF6B5E);
            c.drawLine(ox + winAX * cell, oy + winAY * cell,
                    ox + winBX * cell, oy + winBY * cell, P);
        }
        if (hx >= 0 && hy >= 0 && playable(hx, hy)) {
            P.reset();
            P.setAntiAlias(true);
            P.setStyle(Paint.Style.STROKE);
            P.setStrokeWidth(cell * 0.08f);
            P.setColor(0xFFA8C7FA);
            c.drawCircle(ox + hx * cell, oy + hy * cell, cell * 0.4f, P);
            P.setStyle(Paint.Style.FILL);
            P.setColor(0x55A8C7FA);
            c.drawCircle(ox + hx * cell, oy + hy * cell, cell * 0.18f, P);
        }
    }

    @Override
    public Board duplicate() {
        GomokuBoard g = new GomokuBoard(cols);
        for (int y = 0; y < rows; y++) System.arraycopy(cells[y], 0, g.cells[y], 0, cols);
        g.turn = turn;
        g.lastX = lastX;
        g.lastY = lastY;
        return g;
    }

    public float[] pointOf(RectF area, int x, int y) {
        float pad = area.width() * 0.055f;
        float cell = (area.width() - pad * 2) / (cols - 1);
        float ox = area.left + pad;
        float oy = area.top + (area.height() - cell * (rows - 1)) / 2f;
        return new float[]{ox + x * cell, oy + y * cell, cell};
    }

    @Override
    public int[] gridOf(RectF area, float px, float py) {
        float pad = area.width() * 0.055f;
        float cell = (area.width() - pad * 2) / (cols - 1);
        float ox = area.left + pad;
        float oy = area.top + (area.height() - cell * (rows - 1)) / 2f;
        int gx = Math.round((px - ox) / cell);
        int gy = Math.round((py - oy) / cell);
        if (gx < 0 || gy < 0 || gx >= cols || gy >= rows) return null;
        float dx = px - (ox + gx * cell), dy = py - (oy + gy * cell);
        if (Math.hypot(dx, dy) > cell * 0.62f) return null;
        return new int[]{gx, gy};
    }

    @Override
    public void centerOf(RectF area, int gx, int gy, float[] out) {
        float pad = area.width() * 0.055f;
        float cell = (area.width() - pad * 2) / (cols - 1);
        out[0] = area.left + pad + gx * cell;
        out[1] = area.top + (area.height() - cell * (rows - 1)) / 2f + gy * cell;
    }
}
