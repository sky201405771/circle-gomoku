package com.circle.gomoku;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.ArrayList;

/** 棋类对局的公共基类：状态、快照悔棋、存档。 */
public abstract class Board {

    public int cols, rows;
    public int[][] cells;
    public int turn = 1;
    public boolean over = false;
    public int winner = 0;          // 0 未分胜负
    public String result = "";
    public final ArrayList<int[]> history = new ArrayList<>();  // {x,y,color}
    public int lastX = -1, lastY = -1;

    protected final ArrayList<Snap> snaps = new ArrayList<>();

    protected static class Snap {
        int[][] c;
        int turn;
        int lastX, lastY;
        int extra;
    }

    public abstract String title();

    public abstract boolean playable(int x, int y);

    /** 落子（内部不切换玩家，由子类处理）。 */
    public abstract boolean place(int x, int y, boolean silent);

    /** AI 选点，只计算不执行。返回 {x,y} 或 {fx,fy,tx,ty}。 */
    public abstract int[] think(int level, int color);

    /** 执行一步 AI 走法。 */
    public abstract boolean apply(int[] mv, boolean silent);

    /** AI 走一步。 */
    public boolean aiTurn(int level) {
        int[] mv = think(level, turn);
        return mv != null && apply(mv, false);
    }

    public abstract void draw(Canvas c, RectF area, int hintX, int hintY);

    /** 把点击坐标换算成格点，返回 {x,y}，空白处返回 null。 */
    public abstract int[] gridOf(RectF area, float px, float py);

    /** 把格点换算回屏幕坐标（out[0]=x, out[1]=y），手势光标用。 */
    public abstract void centerOf(RectF area, int gx, int gy, float[] out);

    /** 复制一份用于后台 AI 计算，避免搜索过程污染正在绘制的棋盘。 */
    public abstract Board duplicate();

    public abstract String sideName(int color);

    public boolean isHumanSide(int humanColor, boolean pvp) {
        return true;
    }

    public boolean tap(int x, int y) {
        if (over) return false;
        if (x < 0 || y < 0 || x >= cols || y >= rows) return false;
        if (!playable(x, y)) return false;
        return place(x, y, false);
    }

    public int sideCount() {
        return 2;
    }

    public void snapshot() {
        Snap s = new Snap();
        s.c = copy();
        s.turn = turn;
        s.lastX = lastX;
        s.lastY = lastY;
        s.extra = extraState();
        snaps.add(s);
        if (snaps.size() > 400) snaps.remove(0);
    }

    protected int extraState() {
        return 0;
    }

    protected void restoreExtra(int v) {
    }

    public boolean undo() {
        if (snaps.isEmpty()) return false;
        Snap s = snaps.remove(snaps.size() - 1);
        cells = s.c;
        turn = s.turn;
        lastX = s.lastX;
        lastY = s.lastY;
        restoreExtra(s.extra);
        over = false;
        winner = 0;
        result = "";
        if (!history.isEmpty()) history.remove(history.size() - 1);
        return true;
    }

    public void resetGame() {
        cells = new int[rows][cols];
        turn = 1;
        over = false;
        winner = 0;
        result = "";
        history.clear();
        snaps.clear();
        lastX = lastY = -1;
        setup();
    }

    protected void setup() {
    }

    public int[][] copy() {
        int[][] n = new int[rows][cols];
        for (int y = 0; y < rows; y++) System.arraycopy(cells[y], 0, n[y], 0, cols);
        return n;
    }

    // ---------------- 存档 ----------------

    public String dump() {
        StringBuilder sb = new StringBuilder("v1|");
        sb.append(cols).append(',').append(rows).append(',').append(turn).append(',')
                .append(over ? 1 : 0).append(',').append(winner).append(',')
                .append(lastX).append(',').append(lastY).append('|');
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < cols; x++) sb.append(cells[y][x]).append(',');
        }
        sb.append('|');
        for (int[] m : history) {
            for (int i = 0; i < m.length; i++) {
                if (i > 0) sb.append(',');
                sb.append(m[i]);
            }
            sb.append(';');
        }
        return sb.toString();
    }

    public boolean load(String s) {
        try {
            String[] p = s.split("\\|", -1);
            if (p.length < 4 || !"v1".equals(p[0])) return false;
            String[] head = p[1].split(",");
            int c0 = Integer.parseInt(head[0]);
            int r0 = Integer.parseInt(head[1]);
            if (c0 != cols || r0 != rows) return false;
            turn = Integer.parseInt(head[2]);
            over = Integer.parseInt(head[3]) == 1;
            winner = Integer.parseInt(head[4]);
            lastX = Integer.parseInt(head[5]);
            lastY = Integer.parseInt(head[6]);
            String[] line = p[2].split(",");
            int i = 0;
            for (int y = 0; y < rows; y++) {
                for (int x = 0; x < cols; x++) cells[y][x] = Integer.parseInt(line[i++]);
            }
            history.clear();
            if (p.length > 3 && p[3].length() > 0) {
                for (String t : p[3].split(";")) {
                    if (t.length() == 0) continue;
                    String[] q = t.split(",");
                    int[] mv = new int[q.length];
                    for (int k = 0; k < q.length; k++) mv[k] = Integer.parseInt(q[k]);
                    history.add(mv);
                }
            }
            snaps.clear();
            result = over ? "" : "";
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    // ---------------- 绘制工具 ----------------

    protected static final Paint P = new Paint(Paint.ANTI_ALIAS_FLAG);

    protected static void stone(Canvas c, float cx, float cy, float r, int color, boolean last) {
        P.reset();
        P.setAntiAlias(true);
        P.setStyle(Paint.Style.FILL);
        if (color == 1) {
            P.setShader(new RadialGradient(cx - r * 0.35f, cy - r * 0.38f, r * 1.4f,
                    new int[]{0xFF5A5A5E, 0xFF1B1B1D, 0xFF050505},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        } else {
            P.setShader(new RadialGradient(cx - r * 0.35f, cy - r * 0.38f, r * 1.4f,
                    new int[]{0xFFFFFFFF, 0xFFE6E6E8, 0xFFB4B4B8},
                    new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        }
        c.drawCircle(cx, cy, r, P);
        P.setShader(null);
        P.setStyle(Paint.Style.STROKE);
        P.setStrokeWidth(Math.max(1f, r * 0.07f));
        P.setColor(color == 1 ? 0x66000000 : 0x44000000);
        c.drawCircle(cx, cy, r, P);
        if (last) {
            P.setStyle(Paint.Style.STROKE);
            P.setStrokeWidth(Math.max(1.5f, r * 0.16f));
            P.setColor(color == 1 ? 0xFFFF7B72 : 0xFFE23B2E);
            c.drawCircle(cx, cy, r * 0.36f, P);
        }
    }

    protected static void lastMark(Canvas c, float cx, float cy, float r, int color) {
        P.reset();
        P.setAntiAlias(true);
        P.setStyle(Paint.Style.FILL);
        P.setColor(color == 1 ? 0xFFE8E8E8 : 0xFF303034);
        c.drawCircle(cx, cy, r * 0.17f, P);
    }
}
