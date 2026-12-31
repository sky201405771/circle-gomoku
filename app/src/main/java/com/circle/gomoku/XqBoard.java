package com.circle.gomoku;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Random;

/** 中国象棋。 */
public class XqBoard extends Board {

    public int selX = -1, selY = -1;
    public final ArrayList<int[]> selMoves = new ArrayList<>();

    private static final Random RND = new Random();
    private long deadline = 0;
    private int nodes = 0;

    private static final int[] VAL = {0, 100000, 220, 240, 430, 900, 470, 100};

    public XqBoard() {
        cols = 9;
        rows = 10;
        cells = new int[10][9];
        setup();
    }

    @Override
    public String title() {
        return "中国象棋";
    }

    @Override
    public String sideName(int color) {
        return color == 1 ? "红方" : "黑方";
    }

    @Override
    protected void setup() {
        int[] back = {5, 4, 3, 2, 1, 2, 3, 4, 5};
        for (int x = 0; x < 9; x++) cells[0][x] = -back[x];
        for (int x = 0; x < 9; x++) cells[9][x] = back[x];
        cells[2][1] = -6;
        cells[2][7] = -6;
        cells[7][1] = 6;
        cells[7][7] = 6;
        for (int x = 0; x < 9; x += 2) {
            cells[3][x] = -7;
            cells[6][x] = 7;
        }
    }

    private static int colorOf(int v) {
        return v > 0 ? 1 : (v < 0 ? 2 : 0);
    }

    private static int typeOf(int v) {
        return Math.abs(v);
    }

    private boolean in(int x, int y) {
        return x >= 0 && y >= 0 && x < 9 && y < 10;
    }

    private int sign(int color) {
        return color == 1 ? 1 : -1;
    }

    @Override
    public boolean playable(int x, int y) {
        return in(x, y) && cells[y][x] == 0;
    }

    @Override
    public int extraState() {
        return 0;
    }

    // ---------------- 走法 ----------------

    private void addPseudo(ArrayList<int[]> out, int fx, int fy, int tx, int ty, int color) {
        if (!in(tx, ty)) return;
        int t = cells[ty][tx];
        if (t != 0 && colorOf(t) == color) return;
        out.add(new int[]{fx, fy, tx, ty});
    }

    private ArrayList<int[]> genPseudo(int color) {
        ArrayList<int[]> out = new ArrayList<>();
        for (int y = 0; y < 10; y++) {
            for (int x = 0; x < 9; x++) {
                int v = cells[y][x];
                if (v == 0 || colorOf(v) != color) continue;
                int t = typeOf(v);
                switch (t) {
                    case 1: { // 将 / 帅
                        int y0 = color == 1 ? 7 : 0, y1 = color == 1 ? 9 : 2;
                        addPseudo(out, x, y, x + 1, y, color);
                        addPseudo(out, x, y, x - 1, y, color);
                        addPseudo(out, x, y, x, y + 1, color);
                        addPseudo(out, x, y, x, y - 1, color);
                        for (int i = out.size() - 1; i >= 0; i--) {
                            int[] m = out.get(i);
                            if (m[0] == x && m[1] == y && (m[2] < 3 || m[2] > 5 || m[3] < y0 || m[3] > y1))
                                out.remove(i);
                        }
                        break;
                    }
                    case 2: { // 士 / 仕
                        int y0 = color == 1 ? 7 : 0, y1 = color == 1 ? 9 : 2;
                        int[][] ds = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
                        int before = out.size();
                        for (int[] d : ds) addPseudo(out, x, y, x + d[0], y + d[1], color);
                        for (int i = out.size() - 1; i >= before; i--) {
                            int[] m = out.get(i);
                            if (m[2] < 3 || m[2] > 5 || m[3] < y0 || m[3] > y1) out.remove(i);
                        }
                        break;
                    }
                    case 3: { // 象 / 相
                        int[][] ds = {{2, 2}, {2, -2}, {-2, 2}, {-2, -2}};
                        for (int[] d : ds) {
                            int tx = x + d[0], ty = y + d[1];
                            if (!in(tx, ty)) continue;
                            if (color == 1 && ty < 5) continue;
                            if (color == 2 && ty > 4) continue;
                            if (cells[y + d[1] / 2][x + d[0] / 2] != 0) continue;
                            addPseudo(out, x, y, tx, ty, color);
                        }
                        break;
                    }
                    case 4: { // 马
                        int[][] ds = {{1, 2}, {2, 1}, {2, -1}, {1, -2}, {-1, -2}, {-2, -1}, {-2, 1}, {-1, 2}};
                        for (int[] d : ds) {
                            int tx = x + d[0], ty = y + d[1];
                            if (!in(tx, ty)) continue;
                            int lx = x + (Math.abs(d[0]) == 2 ? d[0] / 2 : 0);
                            int ly = y + (Math.abs(d[1]) == 2 ? d[1] / 2 : 0);
                            if (cells[ly][lx] != 0) continue;
                            addPseudo(out, x, y, tx, ty, color);
                        }
                        break;
                    }
                    case 5: { // 车
                        int[][] ds = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                        for (int[] d : ds) {
                            int tx = x + d[0], ty = y + d[1];
                            while (in(tx, ty)) {
                                if (cells[ty][tx] == 0) {
                                    out.add(new int[]{x, y, tx, ty});
                                } else {
                                    if (colorOf(cells[ty][tx]) != color) out.add(new int[]{x, y, tx, ty});
                                    break;
                                }
                                tx += d[0];
                                ty += d[1];
                            }
                        }
                        break;
                    }
                    case 6: { // 炮
                        int[][] ds = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                        for (int[] d : ds) {
                            int tx = x + d[0], ty = y + d[1];
                            boolean jumped = false;
                            while (in(tx, ty)) {
                                int q = cells[ty][tx];
                                if (!jumped) {
                                    if (q == 0) out.add(new int[]{x, y, tx, ty});
                                    else jumped = true;
                                } else if (q != 0) {
                                    if (colorOf(q) != color) out.add(new int[]{x, y, tx, ty});
                                    break;
                                }
                                tx += d[0];
                                ty += d[1];
                            }
                        }
                        break;
                    }
                    case 7: { // 兵 / 卒
                        int dy = color == 1 ? -1 : 1;
                        addPseudo(out, x, y, x, y + dy, color);
                        boolean crossed = color == 1 ? y <= 4 : y >= 5;
                        if (crossed) {
                            addPseudo(out, x, y, x + 1, y, color);
                            addPseudo(out, x, y, x - 1, y, color);
                        }
                        break;
                    }
                    default:
                        break;
                }
            }
        }
        return out;
    }

    /** 该点是否被 by 方攻击。 */
    private boolean attacked(int x, int y, int by) {
        // 直线：车与炮
        int[][] ds = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : ds) {
            int tx = x + d[0], ty = y + d[1];
            int first = 0;
            while (in(tx, ty)) {
                int q = cells[ty][tx];
                if (q != 0) {
                    if (first == 0) {
                        first = q;
                        if (colorOf(q) == by) {
                            int tp = typeOf(q);
                            if (tp == 5) return true;
                            if (tp == 1 && Math.abs(tx - x) + Math.abs(ty - y) == 1) return true;
                        }
                    } else {
                        if (colorOf(q) == by && typeOf(q) == 6) return true;
                        break;
                    }
                }
                tx += d[0];
                ty += d[1];
            }
        }
        // 马
        int[][] hs = {{1, 2}, {2, 1}, {2, -1}, {1, -2}, {-1, -2}, {-2, -1}, {-2, 1}, {-1, 2}};
        for (int[] d : hs) {
            int hx = x + d[0], hy = y + d[1];
            if (!in(hx, hy)) continue;
            int q = cells[hy][hx];
            if (colorOf(q) == by && typeOf(q) == 4) {
                int lx = hx + (Math.abs(d[0]) == 2 ? -d[0] / 2 : 0);
                int ly = hy + (Math.abs(d[1]) == 2 ? -d[1] / 2 : 0);
                if (cells[ly][lx] == 0) return true;
            }
        }
        // 兵 / 卒：红兵向上走，黑卒向下走；过河后可横吃
        int py = y + (by == 1 ? 1 : -1);
        if (in(x, py) && colorOf(cells[py][x]) == by && typeOf(cells[py][x]) == 7) return true;
        int pawnV = by == 1 ? 7 : -7;
        if (in(x - 1, y) && cells[y][x - 1] == pawnV) {
            boolean crossed = by == 1 ? y <= 4 : y >= 5;
            if (crossed) return true;
        }
        if (in(x + 1, y) && cells[y][x + 1] == pawnV) {
            boolean crossed = by == 1 ? y <= 4 : y >= 5;
            if (crossed) return true;
        }
        // 将帅照面
        int[] kp = findKing(by);
        if (kp != null && kp[0] == x) {
            int step = kp[1] > y ? 1 : -1;
            boolean clear = true;
            for (int ty = y + step; ty != kp[1]; ty += step) {
                if (cells[ty][x] != 0) {
                    clear = false;
                    break;
                }
            }
            if (clear) return true;
        }
        return false;
    }

    private int[] findKing(int color) {
        int target = color == 1 ? 1 : -1;
        for (int y = 0; y < 10; y++)
            for (int x = 0; x < 9; x++)
                if (cells[y][x] == target) return new int[]{x, y};
        return null;
    }

    private boolean inCheck(int color) {
        int[] k = findKing(color);
        if (k == null) return true;
        return attacked(k[0], k[1], 3 - color);
    }

    public ArrayList<int[]> legalMoves(int color) {
        ArrayList<int[]> all = genPseudo(color);
        ArrayList<int[]> ok = new ArrayList<>();
        for (int[] m : all) {
            int cap = cells[m[3]][m[2]];
            int moving = cells[m[1]][m[0]];
            cells[m[3]][m[2]] = moving;
            cells[m[1]][m[0]] = 0;
            boolean bad = inCheck(color);
            cells[m[1]][m[0]] = moving;
            cells[m[3]][m[2]] = cap;
            if (!bad) ok.add(m);
        }
        return ok;
    }

    // ---------------- 交互 ----------------

    @Override
    public boolean tap(int x, int y) {
        if (over || !in(x, y)) return false;
        if (selX >= 0) {
            for (int[] m : selMoves) {
                if (m[2] == x && m[3] == y) {
                    boolean ok = move(selX, selY, x, y, false);
                    selX = selY = -1;
                    selMoves.clear();
                    return ok;
                }
            }
            if (cells[y][x] != 0 && colorOf(cells[y][x]) == turn) {
                select(x, y);
                Sfx.tap();
                return true;
            }
            selX = selY = -1;
            selMoves.clear();
            return false;
        }
        if (cells[y][x] != 0 && colorOf(cells[y][x]) == turn) {
            select(x, y);
            Sfx.tap();
            return true;
        }
        return false;
    }

    private void select(int x, int y) {
        if (selX == x && selY == y) {
            selX = selY = -1;
            selMoves.clear();
            return;
        }
        selX = x;
        selY = y;
        selMoves.clear();
        for (int[] m : legalMoves(turn)) {
            if (m[0] == x && m[1] == y) selMoves.add(m);
        }
    }

    public boolean move(int fx, int fy, int tx, int ty, boolean silent) {
        if (!in(fx, fy) || !in(tx, ty)) return false;
        int v = cells[fy][fx];
        if (v == 0 || colorOf(v) != turn) return false;
        boolean ok = false;
        for (int[] m : legalMoves(turn)) {
            if (m[0] == fx && m[1] == fy && m[2] == tx && m[3] == ty) {
                ok = true;
                break;
            }
        }
        if (!ok) return false;

        snapshot();
        int cap = cells[ty][tx];
        cells[ty][tx] = v;
        cells[fy][fx] = 0;
        history.add(new int[]{fx, fy, tx, ty, turn});
        lastX = tx;
        lastY = ty;
        selX = selY = -1;
        selMoves.clear();
        if (!silent) {
            if (cap != 0) Sfx.capture();
            else Sfx.place(turn == 1);
        }
        int next = 3 - turn;
        turn = next;
        checkEnd();
        return true;
    }

    private void checkEnd() {
        ArrayList<int[]> ms = legalMoves(turn);
        if (ms.isEmpty()) {
            over = true;
            winner = 3 - turn;
            boolean check = inCheck(turn);
            result = (winner == 1 ? "红方" : "黑方") + (check ? "将死对方" : "困毙对方");
            Sfx.win();
        } else if (inCheck(turn)) {
            result = (turn == 1 ? "红方" : "黑方") + "被将军";
        } else {
            result = "";
        }
    }

    @Override
    public boolean place(int x, int y, boolean silent) {
        // 象棋不走这个入口，占位实现
        return false;
    }

    @Override
    public boolean apply(int[] mv, boolean silent) {
        if (mv == null) return false;
        if (mv.length == 4) return move(mv[0], mv[1], mv[2], mv[3], silent);
        if (mv.length == 2) {
            // 形如 {棋子索引}：从合法走法里挑一条
            ArrayList<int[]> ms = legalMoves(turn);
            if (ms.isEmpty()) return false;
            int[] m = ms.get(Math.min(mv[0], ms.size() - 1));
            return move(m[0], m[1], m[2], m[3], silent);
        }
        return false;
    }

    // ---------------- 搜索 ----------------

    private int evalFor(int color) {
        int s = 0;
        for (int y = 0; y < 10; y++) {
            for (int x = 0; x < 9; x++) {
                int v = cells[y][x];
                if (v == 0) continue;
                int t = typeOf(v);
                int val = VAL[t];
                // 兵过河加分
                if (t == 7) {
                    if (colorOf(v) == 1 && y <= 4) val += 60;
                    if (colorOf(v) == 2 && y >= 5) val += 60;
                }
                // 车马炮活跃度：中心略优
                if (t == 4 || t == 6) val += (4 - Math.abs(x - 4)) * 4;
                s += colorOf(v) == 1 ? val : -val;
            }
        }
        return color == 1 ? s : -s;
    }

    private int search(int depth, int alpha, int beta, int color) {
        nodes++;
        if (nodes > 90000 || System.currentTimeMillis() > deadline) return evalFor(color);
        if (depth <= 0) return evalFor(color);
        ArrayList<int[]> ms = legalMoves(color);
        if (ms.isEmpty()) return -99000 - depth;
        Collections.sort(ms, (a, b) -> {
            int ca = cells[a[3]][a[2]] == 0 ? 0 : VAL[typeOf(cells[a[3]][a[2]])];
            int cb = cells[b[3]][b[2]] == 0 ? 0 : VAL[typeOf(cells[b[3]][b[2]])];
            return cb - ca;
        });
        int best = -999999;
        for (int[] m : ms) {
            int cap = cells[m[3]][m[2]];
            int moving = cells[m[1]][m[0]];
            cells[m[3]][m[2]] = moving;
            cells[m[1]][m[0]] = 0;
            int v = -search(depth - 1, -beta, -alpha, 3 - color);
            cells[m[1]][m[0]] = moving;
            cells[m[3]][m[2]] = cap;
            if (v > best) best = v;
            if (v > alpha) alpha = v;
            if (alpha >= beta) break;
            if (nodes > 90000 || System.currentTimeMillis() > deadline) break;
        }
        return best;
    }

    @Override
    public int[] think(int level, int color) {
        if (over) return null;
        int depth = level <= 1 ? 1 : level == 2 ? 2 : level == 3 ? 3 : 4;
        deadline = System.currentTimeMillis() + (level >= 3 ? 1100 : 450);
        nodes = 0;
        ArrayList<int[]> ms = legalMoves(color);
        if (ms.isEmpty()) return null;

        if (level == 0 && RND.nextDouble() < 0.6) {
            return ms.get(RND.nextInt(ms.size()));
        }

        Collections.sort(ms, (a, b) -> {
            int ca = cells[a[3]][a[2]] == 0 ? 0 : VAL[typeOf(cells[a[3]][a[2]])];
            int cb = cells[b[3]][b[2]] == 0 ? 0 : VAL[typeOf(cells[b[3]][b[2]])];
            return cb - ca;
        });

        int[] best = ms.get(0);
        int bestV = -999999;
        int alpha = -999999;
        for (int[] m : ms) {
            int cap = cells[m[3]][m[2]];
            int moving = cells[m[1]][m[0]];
            cells[m[3]][m[2]] = moving;
            cells[m[1]][m[0]] = 0;
            int v = -search(depth - 1, -999999, -alpha, 3 - color);
            cells[m[1]][m[0]] = moving;
            cells[m[3]][m[2]] = cap;
            if (level <= 1) v += RND.nextInt(60);
            if (v > bestV) {
                bestV = v;
                best = m;
            }
            if (v > alpha) alpha = v;
            if (System.currentTimeMillis() > deadline) break;
        }
        return new int[]{best[0], best[1], best[2], best[3]};
    }

    // ---------------- 绘制 ----------------

    private static final String[] RED_TXT = {"", "帅", "仕", "相", "马", "车", "炮", "兵"};
    private static final String[] BLACK_TXT = {"", "将", "士", "象", "马", "车", "炮", "卒"};

    @Override
    public void draw(Canvas c, RectF area, int hx, int hy) {
        float pad = area.width() * 0.075f;
        float cell = Math.min((area.width() - pad * 2) / 8f, (area.height() - pad * 2) / 9f);
        float ox = area.left + (area.width() - cell * 8) / 2f;
        float oy = area.top + (area.height() - cell * 9) / 2f;

        P.reset();
        P.setAntiAlias(true);
        P.setStyle(Paint.Style.FILL);
        P.setColor(0xFF1B1512);
        c.drawRoundRect(area, area.width() * 0.03f, area.width() * 0.03f, P);

        P.setStyle(Paint.Style.STROKE);
        P.setStrokeWidth(Math.max(1f, cell * 0.035f));
        P.setColor(0xFF6B543C);
        for (int y = 0; y < 10; y++) {
            c.drawLine(ox, oy + y * cell, ox + 8 * cell, oy + y * cell, P);
        }
        for (int x = 0; x < 9; x++) {
            if (x == 0 || x == 8) {
                c.drawLine(ox + x * cell, oy, ox + x * cell, oy + 9 * cell, P);
            } else {
                c.drawLine(ox + x * cell, oy, ox + x * cell, oy + 4 * cell, P);
                c.drawLine(ox + x * cell, oy + 5 * cell, ox + x * cell, oy + 9 * cell, P);
            }
        }
        // 九宫
        c.drawLine(ox + 3 * cell, oy, ox + 5 * cell, oy + 2 * cell, P);
        c.drawLine(ox + 5 * cell, oy, ox + 3 * cell, oy + 2 * cell, P);
        c.drawLine(ox + 3 * cell, oy + 7 * cell, ox + 5 * cell, oy + 9 * cell, P);
        c.drawLine(ox + 5 * cell, oy + 7 * cell, ox + 3 * cell, oy + 9 * cell, P);

        // 河界文字
        P.setStyle(Paint.Style.FILL);
        float rs = cell * 0.36f;
        T.text(c, "楚 河", ox + 2 * cell, oy + 4.5f * cell + rs * 0.5f, rs, 0xFF7A6248, false, Paint.Align.CENTER);
        T.text(c, "汉 界", ox + 6 * cell, oy + 4.5f * cell + rs * 0.5f, rs, 0xFF7A6248, false, Paint.Align.CENTER);

        // 可走点
        for (int[] m : selMoves) {
            float tx = ox + m[2] * cell, ty = oy + m[3] * cell;
            boolean capture = cells[m[3]][m[2]] != 0;
            P.reset();
            P.setAntiAlias(true);
            P.setStyle(capture ? Paint.Style.STROKE : Paint.Style.FILL);
            P.setStrokeWidth(cell * 0.07f);
            P.setColor(capture ? 0xCCFF7B72 : 0x88A8C7FA);
            c.drawCircle(tx, ty, cell * 0.42f, P);
        }

        // 棋子
        for (int y = 0; y < 10; y++) {
            for (int x = 0; x < 9; x++) {
                int v = cells[y][x];
                if (v == 0) continue;
                float cx = ox + x * cell, cy = oy + y * cell;
                boolean red = v > 0;
                boolean selected = selX == x && selY == y;
                P.reset();
                P.setAntiAlias(true);
                P.setStyle(Paint.Style.FILL);
                P.setColor(red ? 0xFF2A1A16 : 0xFF1A1A1C);
                c.drawCircle(cx, cy, cell * 0.44f, P);
                P.setStyle(Paint.Style.STROKE);
                P.setStrokeWidth(cell * 0.05f);
                P.setColor(red ? 0xFFC4523F : 0xFF9A9AA2);
                c.drawCircle(cx, cy, cell * 0.42f, P);
                P.setStyle(Paint.Style.STROKE);
                P.setStrokeWidth(cell * 0.02f);
                P.setColor(red ? 0x66C4523F : 0x559A9AA2);
                c.drawCircle(cx, cy, cell * 0.33f, P);
                T.text(c, red ? RED_TXT[typeOf(v)] : BLACK_TXT[typeOf(v)],
                        cx, cy + cell * 0.135f, cell * 0.44f,
                        red ? 0xFFE86A52 : 0xFFDDDDE2, true, Paint.Align.CENTER);
                if (selected) {
                    P.reset();
                    P.setAntiAlias(true);
                    P.setStyle(Paint.Style.STROKE);
                    P.setStrokeWidth(cell * 0.07f);
                    P.setColor(0xFFA8C7FA);
                    c.drawCircle(cx, cy, cell * 0.5f, P);
                }
                if (x == lastX && y == lastY) {
                    P.reset();
                    P.setAntiAlias(true);
                    P.setStyle(Paint.Style.STROKE);
                    P.setStrokeWidth(cell * 0.04f);
                    P.setColor(0x88FFFFFF);
                    c.drawCircle(cx, cy, cell * 0.48f, P);
                }
            }
        }
    }

    @Override
    public Board duplicate() {
        XqBoard x = new XqBoard();
        for (int y = 0; y < 10; y++) System.arraycopy(cells[y], 0, x.cells[y], 0, 9);
        x.turn = turn;
        x.lastX = lastX;
        x.lastY = lastY;
        return x;
    }

    @Override
    public int[] gridOf(RectF area, float px, float py) {
        float pad = area.width() * 0.075f;
        float cell = Math.min((area.width() - pad * 2) / 8f, (area.height() - pad * 2) / 9f);
        float ox = area.left + (area.width() - cell * 8) / 2f;
        float oy = area.top + (area.height() - cell * 9) / 2f;
        int gx = Math.round((px - ox) / cell);
        int gy = Math.round((py - oy) / cell);
        if (gx < 0 || gy < 0 || gx > 8 || gy > 9) return null;
        if (Math.hypot(px - (ox + gx * cell), py - (oy + gy * cell)) > cell * 0.58f) return null;
        return new int[]{gx, gy};
    }

    @Override
    public void centerOf(RectF area, int gx, int gy, float[] out) {
        float pad = area.width() * 0.075f;
        float cell = Math.min((area.width() - pad * 2) / 8f, (area.height() - pad * 2) / 9f);
        out[0] = area.left + (area.width() - cell * 8) / 2f + gx * cell;
        out[1] = area.top + (area.height() - cell * 9) / 2f + gy * cell;
    }
}
