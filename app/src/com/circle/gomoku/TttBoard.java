package com.circle.gomoku;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import java.util.ArrayList;
import java.util.Random;

/** 井字棋。 */
public class TttBoard extends Board {

    private static final Random RND = new Random();
    public int winA = -1, winB = -1;

    public TttBoard() {
        cols = 3;
        rows = 3;
        cells = new int[3][3];
        setup();
    }

    @Override
    public String title() {
        return "井字棋";
    }

    @Override
    public String sideName(int color) {
        return color == 1 ? "X" : "O";
    }

    @Override
    public boolean playable(int x, int y) {
        return x >= 0 && y >= 0 && x < 3 && y < 3 && cells[y][x] == 0;
    }

    @Override
    public boolean place(int x, int y, boolean silent) {
        if (over || !playable(x, y)) return false;
        snapshot();
        cells[y][x] = turn;
        history.add(new int[]{x, y, turn});
        lastX = x;
        lastY = y;
        if (!silent) Sfx.place(turn == 1);
        int w = winnerLine();
        if (w != 0) {
            over = true;
            winner = w;
            result = sideName(w) + " 连成一线";
            if (!silent) Sfx.win();
        } else if (history.size() == 9) {
            over = true;
            winner = 0;
            result = "平局";
        } else {
            turn = 3 - turn;
        }
        return true;
    }

    public int winnerLine() {
        int[][] ls = {{0, 0, 1, 0, 2, 0}, {0, 1, 1, 1, 2, 1}, {0, 2, 1, 2, 2, 2},
                {0, 0, 0, 1, 0, 2}, {1, 0, 1, 1, 1, 2}, {2, 0, 2, 1, 2, 2},
                {0, 0, 1, 1, 2, 2}, {2, 0, 1, 1, 0, 2}};
        for (int[] l : ls) {
            int a = cells[l[1]][l[0]];
            if (a != 0 && a == cells[l[3]][l[2]] && a == cells[l[5]][l[4]]) {
                winA = l[1] * 3 + l[0];
                winB = l[5] * 3 + l[4];
                return a;
            }
        }
        return 0;
    }

    @Override
    public int[] think(int level, int color) {
        ArrayList<int[]> empty = new ArrayList<>();
        for (int y = 0; y < 3; y++)
            for (int x = 0; x < 3; x++)
                if (cells[y][x] == 0) empty.add(new int[]{x, y});
        if (empty.isEmpty()) return null;
        if (level == 0 && RND.nextDouble() < 0.75) return empty.get(RND.nextInt(empty.size()));

        int bestScore = -1000;
        int[] best = empty.get(0);
        for (int[] p : empty) {
            cells[p[1]][p[0]] = color;
            int s = -negamax(3 - color, 1);
            cells[p[1]][p[0]] = 0;
            if (level == 1) s += RND.nextInt(3) - 1;
            if (s > bestScore) {
                bestScore = s;
                best = p;
            }
        }
        if (level == 1 && RND.nextDouble() < 0.30) return empty.get(RND.nextInt(empty.size()));
        if (level == 0) {
            if (RND.nextDouble() < 0.5) return empty.get(RND.nextInt(empty.size()));
        }
        return best;
    }

    private int negamax(int color, int depth) {
        int w = winnerLine();
        if (w != 0) return w == color ? 20 - depth : -(20 - depth);
        boolean full = true;
        for (int y = 0; y < 3; y++)
            for (int x = 0; x < 3; x++)
                if (cells[y][x] == 0) full = false;
        if (full) return 0;
        int best = -100;
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 3; x++) {
                if (cells[y][x] != 0) continue;
                cells[y][x] = color;
                int v = -negamax(3 - color, depth + 1);
                cells[y][x] = 0;
                if (v > best) best = v;
            }
        }
        return best;
    }

    @Override
    public boolean apply(int[] mv, boolean silent) {
        return place(mv[0], mv[1], silent);
    }

    @Override
    public void draw(Canvas c, RectF area, int hx, int hy) {
        float pad = area.width() * 0.08f;
        float cell = (area.width() - pad * 2) / 3f;
        float ox = area.left + pad;
        float oy = area.top + (area.height() - cell * 3) / 2f;

        P.reset();
        P.setAntiAlias(true);
        P.setStyle(Paint.Style.FILL);
        P.setColor(0xFF151517);
        c.drawRoundRect(area, area.width() * 0.04f, area.width() * 0.04f, P);

        P.setStyle(Paint.Style.STROKE);
        P.setStrokeWidth(Math.max(2f, cell * 0.035f));
        P.setColor(0xFF3E3E46);
        c.drawLine(ox + cell, oy, ox + cell, oy + 3 * cell, P);
        c.drawLine(ox + 2 * cell, oy, ox + 2 * cell, oy + 3 * cell, P);
        c.drawLine(ox, oy + cell, ox + 3 * cell, oy + cell, P);
        c.drawLine(ox, oy + 2 * cell, ox + 3 * cell, oy + 2 * cell, P);

        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 3; x++) {
                int v = cells[y][x];
                if (v == 0) continue;
                float cx = ox + (x + 0.5f) * cell, cy = oy + (y + 0.5f) * cell;
                float r = cell * 0.28f;
                P.reset();
                P.setAntiAlias(true);
                P.setStyle(Paint.Style.STROKE);
                P.setStrokeWidth(cell * 0.07f);
                P.setStrokeCap(Paint.Cap.ROUND);
                if (v == 1) {
                    P.setColor(0xFFA8C7FA);
                    c.drawLine(cx - r, cy - r, cx + r, cy + r, P);
                    c.drawLine(cx + r, cy - r, cx - r, cy + r, P);
                } else {
                    P.setColor(0xFFF2B8A0);
                    c.drawCircle(cx, cy, r, P);
                }
            }
        }
        if (over && winner != 0 && winA >= 0) {
            float x1 = ox + (winA % 3 + 0.5f) * cell, y1 = oy + (winA / 3 + 0.5f) * cell;
            float x2 = ox + (winB % 3 + 0.5f) * cell, y2 = oy + (winB / 3 + 0.5f) * cell;
            P.reset();
            P.setAntiAlias(true);
            P.setStyle(Paint.Style.STROKE);
            P.setStrokeWidth(cell * 0.09f);
            P.setColor(0x88FFFFFF);
            c.drawLine(x1, y1, x2, y2, P);
        }
        if (hx >= 0 && hy >= 0 && playable(hx, hy)) {
            P.reset();
            P.setAntiAlias(true);
            P.setStyle(Paint.Style.STROKE);
            P.setStrokeWidth(cell * 0.05f);
            P.setColor(0x99A8C7FA);
            c.drawCircle(ox + (hx + 0.5f) * cell, oy + (hy + 0.5f) * cell, cell * 0.3f, P);
        }
    }

    @Override
    public Board duplicate() {
        TttBoard t = new TttBoard();
        for (int y = 0; y < 3; y++) System.arraycopy(cells[y], 0, t.cells[y], 0, 3);
        t.turn = turn;
        t.lastX = lastX;
        t.lastY = lastY;
        return t;
    }

    @Override
    public int[] gridOf(RectF area, float px, float py) {
        float pad = area.width() * 0.08f;
        float cell = (area.width() - pad * 2) / 3f;
        float ox = area.left + pad;
        float oy = area.top + (area.height() - cell * 3) / 2f;
        int gx = (int) ((px - ox) / cell), gy = (int) ((py - oy) / cell);
        if (gx < 0 || gy < 0 || gx > 2 || gy > 2) return null;
        return new int[]{gx, gy};
    }

    @Override
    public void centerOf(RectF area, int gx, int gy, float[] out) {
        float pad = area.width() * 0.08f;
        float cell = (area.width() - pad * 2) / 3f;
        out[0] = area.left + pad + (gx + 0.5f) * cell;
        out[1] = area.top + (area.height() - cell * 3) / 2f + (gy + 0.5f) * cell;
    }
}
