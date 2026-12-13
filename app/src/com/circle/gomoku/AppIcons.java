package com.circle.gomoku;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** 线条风格图标集，全部用路径手绘，避免字体/图片依赖。 */
public class AppIcons {

    public static final int GOMOKU = 1;
    public static final int GO = 2;
    public static final int CHESS = 3;
    public static final int TTT = 4;
    public static final int TILE = 5;
    public static final int LIFE = 6;
    public static final int STATS = 7;
    public static final int GEAR = 8;
    public static final int INFO = 9;
    public static final int LIST = 10;
    public static final int CLOCK = 11;
    public static final int TROPHY = 12;
    public static final int PALETTE = 13;
    public static final int BOARD = 14;
    public static final int SOUND = 15;
    public static final int REPLAY = 16;
    public static final int HINT = 17;
    public static final int ROBOT = 18;
    public static final int UNDO = 19;
    public static final int HOME = 20;
    public static final int CHECK = 21;
    public static final int ARROW = 22;
    public static final int GRID = 23;
    public static final int SPARK = 24;
    public static final int REFRESH = 25;
    public static final int IMAGE = 26;
    public static final int SHAPE = 27;
    public static final int GYRO = 28;
    public static final int POOL = 29;
    public static final int SOUP = 30;
    public static final int MOON = 31;
    public static final int FOLDER = 32;
    public static final int MUSIC = 33;
    public static final int FILE = 34;
    public static final int APK = 35;
    public static final int VIDEO = 36;
    public static final int SEARCH = 37;
    public static final int MORE = 38;
    public static final int UP = 39;
    public static final int PASTE = 40;
    public static final int TRASH = 41;
    public static final int RENAME = 42;
    public static final int SORT = 43;
    public static final int PLAY = 44;
    public static final int PAUSE = 45;
    public static final int NEXT = 46;
    public static final int PREV = 47;
    public static final int REPEAT = 48;
    public static final int PLUS = 49;
    public static final int MINUS = 50;
    /** 扫雷：圆雷 + 引线。 */
    public static final int BOMB = 51;
    /** 重力迷宫：方框里一条折线路径。 */
    public static final int MAZE = 52;
    /** 云下载：检查更新。 */
    public static final int CLOUD = 53;
    /** 导出：托盘 + 向上箭头。 */
    public static final int EXPORT = 54;
    /** 星标：最新版本。 */
    public static final int STAR = 55;
    /** 爱心：收藏。空心描边，实心用 {@link #heart}。 */
    public static final int HEART = 56;
    /** GitHub / 仓库：分支图形。 */
    public static final int GITHUB = 57;

    private static final Paint P = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path PATH = new Path();
    private static final RectF R = new RectF();

    public static void draw(Canvas c, int type, float cx, float cy, float size, int color) {
        P.reset();
        P.setAntiAlias(true);
        P.setColor(color);
        P.setStyle(Paint.Style.STROKE);
        P.setStrokeWidth(Math.max(1.4f, size * 0.085f));
        P.setStrokeCap(Paint.Cap.ROUND);
        P.setStrokeJoin(Paint.Join.ROUND);
        float s = size / 2f;
        switch (type) {
            case GOMOKU: {
                drawGrid(c, cx, cy, s * 0.9f, 3);
                P.setStyle(Paint.Style.FILL);
                c.drawCircle(cx - s * 0.3f, cy - s * 0.3f, s * 0.17f, P);
                c.drawCircle(cx + s * 0.3f, cy + s * 0.3f, s * 0.17f, P);
                break;
            }
            case GO: {
                c.drawCircle(cx, cy, s * 0.86f, P);
                P.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy, s * 0.44f, P);
                break;
            }
            case CHESS: {
                c.drawCircle(cx, cy - s * 0.18f, s * 0.52f, P);
                PATH.reset();
                PATH.moveTo(cx - s * 0.72f, cy + s * 0.74f);
                PATH.lineTo(cx - s * 0.5f, cy + s * 0.2f);
                PATH.lineTo(cx + s * 0.5f, cy + s * 0.2f);
                PATH.lineTo(cx + s * 0.72f, cy + s * 0.74f);
                c.drawPath(PATH, P);
                break;
            }
            case TTT: {
                float d = s * 0.78f;
                c.drawLine(cx - d, cy - s * 0.9f, cx - d, cy + s * 0.9f, P);
                c.drawLine(cx + d, cy - s * 0.9f, cx + d, cy + s * 0.9f, P);
                c.drawLine(cx - s * 0.9f, cy - d, cx + s * 0.9f, cy - d, P);
                c.drawLine(cx - s * 0.9f, cy + d, cx + s * 0.9f, cy + d, P);
                break;
            }
            case TILE: {
                float q = s * 0.42f, o = s * 0.58f;
                R.set(cx - o, cy - o, cx - o + q * 2, cy - o + q * 2);
                c.drawRoundRect(R, s * 0.14f, s * 0.14f, P);
                R.set(cx + o - q * 2, cy + o - q * 2, cx + o, cy + o);
                c.drawRoundRect(R, s * 0.14f, s * 0.14f, P);
                P.setStyle(Paint.Style.FILL);
                c.drawCircle(cx - s * 0.32f, cy + s * 0.34f, s * 0.13f, P);
                c.drawCircle(cx + s * 0.34f, cy - s * 0.34f, s * 0.13f, P);
                break;
            }
            case LIFE: {
                c.drawCircle(cx, cy, s * 0.82f, P);
                P.setStyle(Paint.Style.FILL);
                c.drawCircle(cx - s * 0.28f, cy - s * 0.2f, s * 0.09f, P);
                c.drawCircle(cx + s * 0.28f, cy - s * 0.2f, s * 0.09f, P);
                P.setStyle(Paint.Style.STROKE);
                PATH.reset();
                PATH.moveTo(cx - s * 0.34f, cy + s * 0.22f);
                PATH.quadTo(cx, cy + s * 0.62f, cx + s * 0.34f, cy + s * 0.22f);
                c.drawPath(PATH, P);
                break;
            }
            case STATS: {
                float b = cy + s * 0.85f;
                c.drawLine(cx - s * 0.8f, b, cx + s * 0.85f, b, P);
                R.set(cx - s * 0.65f, cy + s * 0.1f, cx - s * 0.2f, b);
                c.drawRect(R, P);
                R.set(cx - s * 0.05f, cy - s * 0.65f, cx + s * 0.4f, b);
                c.drawRect(R, P);
                break;
            }
            case GEAR: {
                c.drawCircle(cx, cy, s * 0.38f, P);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    float x1 = (float) (cx + Math.cos(a) * s * 0.62f);
                    float y1 = (float) (cy + Math.sin(a) * s * 0.62f);
                    float x2 = (float) (cx + Math.cos(a) * s * 0.88f);
                    float y2 = (float) (cy + Math.sin(a) * s * 0.88f);
                    c.drawLine(x1, y1, x2, y2, P);
                }
                break;
            }
            case INFO: {
                c.drawCircle(cx, cy, s * 0.82f, P);
                P.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy - s * 0.36f, s * 0.1f, P);
                c.drawRect(cx - s * 0.08f, cy - s * 0.12f, cx + s * 0.08f, cy + s * 0.42f, P);
                break;
            }
            case LIST:
            case BOARD: {
                for (int i = -1; i <= 1; i++) {
                    c.drawLine(cx - s * 0.78f, cy + i * s * 0.5f, cx + s * 0.78f, cy + i * s * 0.5f, P);
                }
                break;
            }
            case CLOCK: {
                c.drawCircle(cx, cy, s * 0.84f, P);
                c.drawLine(cx, cy, cx, cy - s * 0.45f, P);
                c.drawLine(cx, cy, cx + s * 0.36f, cy + s * 0.18f, P);
                break;
            }
            case TROPHY: {
                c.drawCircle(cx, cy - s * 0.25f, s * 0.55f, P);
                PATH.reset();
                PATH.moveTo(cx - s * 0.55f, cy - s * 0.5f);
                PATH.quadTo(cx - s * 1.0f, cy - s * 0.1f, cx - s * 0.45f, cy + s * 0.1f);
                PATH.moveTo(cx + s * 0.55f, cy - s * 0.5f);
                PATH.quadTo(cx + s * 1.0f, cy - s * 0.1f, cx + s * 0.45f, cy + s * 0.1f);
                c.drawPath(PATH, P);
                c.drawLine(cx, cy + s * 0.3f, cx, cy + s * 0.62f, P);
                c.drawLine(cx - s * 0.45f, cy + s * 0.75f, cx + s * 0.45f, cy + s * 0.75f, P);
                break;
            }
            case PALETTE: {
                // 三个错落的色块，表示配色
                R.set(cx - s * 0.86f, cy - s * 0.62f, cx - s * 0.12f, cy + s * 0.12f);
                c.drawRoundRect(R, s * 0.14f, s * 0.14f, P);
                R.set(cx - s * 0.22f, cy - s * 0.14f, cx + s * 0.52f, cy + s * 0.60f);
                c.drawRoundRect(R, s * 0.14f, s * 0.14f, P);
                P.setStyle(Paint.Style.FILL);
                c.drawCircle(cx + s * 0.58f, cy - s * 0.52f, s * 0.2f, P);
                break;
            }
            case SOUND: {
                PATH.reset();
                PATH.moveTo(cx - s * 0.75f, cy - s * 0.24f);
                PATH.lineTo(cx - s * 0.28f, cy - s * 0.24f);
                PATH.lineTo(cx + s * 0.15f, cy - s * 0.66f);
                PATH.lineTo(cx + s * 0.15f, cy + s * 0.66f);
                PATH.lineTo(cx - s * 0.28f, cy + s * 0.24f);
                PATH.lineTo(cx - s * 0.75f, cy + s * 0.24f);
                PATH.close();
                c.drawPath(PATH, P);
                R.set(cx + s * 0.1f, cy - s * 0.5f, cx + s * 1.05f, cy + s * 0.5f);
                c.drawArc(R, -60, 120, false, P);
                break;
            }
            case REFRESH:
            case REPLAY: {
                R.set(cx - s * 0.7f, cy - s * 0.7f, cx + s * 0.7f, cy + s * 0.7f);
                c.drawArc(R, -50, 290, false, P);
                PATH.reset();
                PATH.moveTo(cx + s * 0.18f, cy - s * 0.95f);
                PATH.lineTo(cx + s * 0.72f, cy - s * 0.62f);
                PATH.lineTo(cx + s * 0.2f, cy - s * 0.3f);
                c.drawPath(PATH, P);
                break;
            }
            case HINT: {
                c.drawCircle(cx, cy - s * 0.12f, s * 0.5f, P);
                PATH.reset();
                PATH.moveTo(cx - s * 0.45f, cy + s * 0.3f);
                PATH.lineTo(cx - s * 0.45f, cy + s * 0.5f);
                PATH.lineTo(cx + s * 0.45f, cy + s * 0.5f);
                PATH.lineTo(cx + s * 0.45f, cy + s * 0.3f);
                c.drawPath(PATH, P);
                c.drawLine(cx - s * 0.3f, cy + s * 0.72f, cx + s * 0.3f, cy + s * 0.72f, P);
                break;
            }
            case ROBOT: {
                R.set(cx - s * 0.62f, cy - s * 0.38f, cx + s * 0.62f, cy + s * 0.62f);
                c.drawRoundRect(R, s * 0.26f, s * 0.26f, P);
                c.drawLine(cx, cy - s * 0.38f, cx, cy - s * 0.78f, P);
                P.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy - s * 0.84f, s * 0.1f, P);
                c.drawCircle(cx - s * 0.26f, cy + s * 0.1f, s * 0.11f, P);
                c.drawCircle(cx + s * 0.26f, cy + s * 0.1f, s * 0.11f, P);
                break;
            }
            case UNDO: {
                R.set(cx - s * 0.7f, cy - s * 0.7f, cx + s * 0.7f, cy + s * 0.7f);
                c.drawArc(R, 230, 290, false, P);
                PATH.reset();
                PATH.moveTo(cx - s * 0.72f, cy - s * 0.18f);
                PATH.lineTo(cx - s * 0.2f, cy - s * 0.55f);
                PATH.lineTo(cx - s * 0.02f, cy + s * 0.02f);
                c.drawPath(PATH, P);
                break;
            }
            case HOME: {
                PATH.reset();
                PATH.moveTo(cx - s * 0.8f, cy - s * 0.05f);
                PATH.lineTo(cx, cy - s * 0.72f);
                PATH.lineTo(cx + s * 0.8f, cy - s * 0.05f);
                PATH.close();
                c.drawPath(PATH, P);
                PATH.reset();
                PATH.moveTo(cx - s * 0.55f, cy + s * 0.05f);
                PATH.lineTo(cx - s * 0.55f, cy + s * 0.75f);
                PATH.lineTo(cx + s * 0.55f, cy + s * 0.75f);
                PATH.lineTo(cx + s * 0.55f, cy + s * 0.05f);
                c.drawPath(PATH, P);
                break;
            }
            case CHECK: {
                PATH.reset();
                PATH.moveTo(cx - s * 0.6f, cy);
                PATH.lineTo(cx - s * 0.1f, cy + s * 0.5f);
                PATH.lineTo(cx + s * 0.62f, cy - s * 0.5f);
                c.drawPath(PATH, P);
                break;
            }
            case IMAGE: {
                R.set(cx - s * 0.82f, cy - s * 0.66f, cx + s * 0.82f, cy + s * 0.66f);
                c.drawRoundRect(R, s * 0.16f, s * 0.16f, P);
                c.drawCircle(cx - s * 0.36f, cy - s * 0.26f, s * 0.13f, P);
                PATH.reset();
                PATH.moveTo(cx - s * 0.70f, cy + s * 0.52f);
                PATH.lineTo(cx - s * 0.16f, cy - s * 0.02f);
                PATH.lineTo(cx + s * 0.20f, cy + s * 0.34f);
                PATH.lineTo(cx + s * 0.46f, cy + s * 0.10f);
                PATH.lineTo(cx + s * 0.76f, cy + s * 0.52f);
                c.drawPath(PATH, P);
                break;
            }
            case GYRO: {
                // 手掌：掌心 + 四指 + 拇指
                R.set(cx - s * 0.44f, cy - s * 0.10f, cx + s * 0.46f, cy + s * 0.80f);
                c.drawRoundRect(R, s * 0.40f, s * 0.40f, P);
                float[] fy = {0.64f, 0.80f, 0.76f, 0.60f};
                for (int i = 0; i < 4; i++) {
                    float fx = cx - s * 0.30f + i * s * 0.25f;
                    c.drawLine(fx, cy - s * 0.06f, fx, cy - s * fy[i], P);
                }
                PATH.reset();
                PATH.moveTo(cx - s * 0.42f, cy + s * 0.32f);
                PATH.lineTo(cx - s * 0.82f, cy + s * 0.04f);
                c.drawPath(PATH, P);
                break;
            }
            case SHAPE: {
                c.drawCircle(cx - s * 0.14f, cy, s * 0.62f, P);
                R.set(cx - s * 0.34f, cy - s * 0.34f, cx + s * 0.9f, cy + s * 0.34f);
                c.drawRoundRect(R, s * 0.12f, s * 0.12f, P);
                break;
            }
            case GRID: {
                R.set(cx - s * 0.8f, cy - s * 0.8f, cx + s * 0.8f, cy + s * 0.8f);
                c.drawRoundRect(R, s * 0.16f, s * 0.16f, P);
                c.drawLine(cx, cy - s * 0.8f, cx, cy + s * 0.8f, P);
                c.drawLine(cx - s * 0.8f, cy, cx + s * 0.8f, cy, P);
                break;
            }
            case SPARK: {
                PATH.reset();
                PATH.moveTo(cx, cy - s * 0.9f);
                PATH.lineTo(cx + s * 0.22f, cy - s * 0.22f);
                PATH.lineTo(cx + s * 0.9f, cy);
                PATH.lineTo(cx + s * 0.22f, cy + s * 0.22f);
                PATH.lineTo(cx, cy + s * 0.9f);
                PATH.lineTo(cx - s * 0.22f, cy + s * 0.22f);
                PATH.lineTo(cx - s * 0.9f, cy);
                PATH.lineTo(cx - s * 0.22f, cy - s * 0.22f);
                PATH.close();
                c.drawPath(PATH, P);
                break;
            }
            case ARROW: {
                c.drawLine(cx + s * 0.6f, cy, cx - s * 0.6f, cy, P);
                PATH.reset();
                PATH.moveTo(cx - s * 0.15f, cy - s * 0.45f);
                PATH.lineTo(cx - s * 0.6f, cy);
                PATH.lineTo(cx - s * 0.15f, cy + s * 0.45f);
                c.drawPath(PATH, P);
                break;
            }
            case POOL: {
                // 球 + 斜插的球杆
                c.drawCircle(cx - s * 0.22f, cy + s * 0.26f, s * 0.5f, P);
                c.drawLine(cx + s * 0.04f, cy + s * 0.06f, cx + s * 0.94f, cy - s * 0.78f, P);
                P.setStyle(Paint.Style.FILL);
                c.drawCircle(cx - s * 0.22f, cy + s * 0.26f, s * 0.13f, P);
                break;
            }
            case SOUP: {
                // 碗 + 两缕热气
                PATH.reset();
                PATH.moveTo(cx - s * 0.86f, cy + s * 0.04f);
                PATH.lineTo(cx + s * 0.86f, cy + s * 0.04f);
                PATH.quadTo(cx + s * 0.64f, cy + s * 0.88f, cx - s * 0.02f, cy + s * 0.88f);
                PATH.quadTo(cx - s * 0.64f, cy + s * 0.88f, cx - s * 0.86f, cy + s * 0.04f);
                c.drawPath(PATH, P);
                c.drawLine(cx - s * 0.94f, cy + s * 0.04f, cx + s * 0.94f, cy + s * 0.04f, P);
                c.drawLine(cx - s * 0.32f, cy - s * 0.28f, cx - s * 0.32f, cy - s * 0.78f, P);
                c.drawLine(cx + s * 0.2f, cy - s * 0.34f, cx + s * 0.2f, cy - s * 0.84f, P);
                break;
            }
            case MOON: {
                PATH.reset();
                PATH.addCircle(cx - s * 0.08f, cy, s * 0.8f, Path.Direction.CW);
                Path cut = new Path();
                cut.addCircle(cx + s * 0.5f, cy - s * 0.16f, s * 0.74f, Path.Direction.CW);
                PATH.op(cut, Path.Op.DIFFERENCE);
                P.setStyle(Paint.Style.FILL);
                c.drawPath(PATH, P);
                break;
            }
            case FOLDER: {
                PATH.reset();
                PATH.moveTo(cx - s * 0.9f, cy - s * 0.52f);
                PATH.lineTo(cx - s * 0.22f, cy - s * 0.52f);
                PATH.lineTo(cx - s * 0.06f, cy - s * 0.34f);
                PATH.lineTo(cx + s * 0.9f, cy - s * 0.34f);
                PATH.lineTo(cx + s * 0.9f, cy + s * 0.58f);
                PATH.lineTo(cx - s * 0.9f, cy + s * 0.58f);
                PATH.close();
                c.drawPath(PATH, P);
                break;
            }
            case MUSIC: {
                // 两个音符：符头 + 符干 + 横梁
                P.setStyle(Paint.Style.FILL);
                c.drawCircle(cx - s * 0.44f, cy + s * 0.52f, s * 0.24f, P);
                c.drawCircle(cx + s * 0.46f, cy + s * 0.36f, s * 0.24f, P);
                P.setStyle(Paint.Style.STROKE);
                c.drawLine(cx - s * 0.22f, cy + s * 0.48f, cx - s * 0.22f, cy - s * 0.62f, P);
                c.drawLine(cx + s * 0.68f, cy + s * 0.32f, cx + s * 0.68f, cy - s * 0.74f, P);
                c.drawLine(cx - s * 0.22f, cy - s * 0.62f, cx + s * 0.68f, cy - s * 0.78f, P);
                break;
            }
            case FILE: {
                PATH.reset();
                PATH.moveTo(cx - s * 0.56f, cy - s * 0.86f);
                PATH.lineTo(cx + s * 0.22f, cy - s * 0.86f);
                PATH.lineTo(cx + s * 0.62f, cy - s * 0.44f);
                PATH.lineTo(cx + s * 0.62f, cy + s * 0.86f);
                PATH.lineTo(cx - s * 0.56f, cy + s * 0.86f);
                PATH.close();
                c.drawPath(PATH, P);
                c.drawLine(cx + s * 0.22f, cy - s * 0.86f, cx + s * 0.22f, cy - s * 0.44f, P);
                c.drawLine(cx + s * 0.22f, cy - s * 0.44f, cx + s * 0.62f, cy - s * 0.44f, P);
                c.drawLine(cx - s * 0.30f, cy + s * 0.12f, cx + s * 0.34f, cy + s * 0.12f, P);
                c.drawLine(cx - s * 0.30f, cy + s * 0.46f, cx + s * 0.34f, cy + s * 0.46f, P);
                break;
            }
            case APK: {
                R.set(cx - s * 0.66f, cy - s * 0.72f, cx + s * 0.66f, cy + s * 0.28f);
                c.drawRoundRect(R, s * 0.12f, s * 0.12f, P);
                PATH.reset();
                PATH.moveTo(cx, cy + s * 0.96f);
                PATH.lineTo(cx, cy + s * 0.42f);
                PATH.moveTo(cx - s * 0.22f, cy + s * 0.64f);
                PATH.lineTo(cx, cy + s * 0.42f);
                PATH.lineTo(cx + s * 0.22f, cy + s * 0.64f);
                c.drawPath(PATH, P);
                break;
            }
            case VIDEO: {
                R.set(cx - s * 0.86f, cy - s * 0.62f, cx + s * 0.86f, cy + s * 0.62f);
                c.drawRoundRect(R, s * 0.16f, s * 0.16f, P);
                PATH.reset();
                PATH.moveTo(cx - s * 0.20f, cy - s * 0.30f);
                PATH.lineTo(cx + s * 0.34f, cy);
                PATH.lineTo(cx - s * 0.20f, cy + s * 0.30f);
                PATH.close();
                P.setStyle(Paint.Style.FILL);
                c.drawPath(PATH, P);
                break;
            }
            case SEARCH: {
                c.drawCircle(cx - s * 0.16f, cy - s * 0.16f, s * 0.58f, P);
                c.drawLine(cx + s * 0.26f, cy + s * 0.26f, cx + s * 0.82f, cy + s * 0.82f, P);
                break;
            }
            case MORE: {
                P.setStyle(Paint.Style.FILL);
                for (int i = -1; i <= 1; i++) {
                    c.drawCircle(cx + i * s * 0.5f, cy, s * 0.11f, P);
                }
                break;
            }
            case UP: {
                c.drawLine(cx, cy + s * 0.66f, cx, cy - s * 0.60f, P);
                PATH.reset();
                PATH.moveTo(cx - s * 0.42f, cy - s * 0.16f);
                PATH.lineTo(cx, cy - s * 0.62f);
                PATH.lineTo(cx + s * 0.42f, cy - s * 0.16f);
                c.drawPath(PATH, P);
                break;
            }
            case PASTE: {
                R.set(cx - s * 0.62f, cy - s * 0.72f, cx + s * 0.62f, cy + s * 0.86f);
                c.drawRoundRect(R, s * 0.12f, s * 0.12f, P);
                R.set(cx - s * 0.26f, cy - s * 0.92f, cx + s * 0.26f, cy - s * 0.60f);
                c.drawRoundRect(R, s * 0.08f, s * 0.08f, P);
                c.drawLine(cx - s * 0.30f, cy + s * 0.06f, cx + s * 0.30f, cy + s * 0.06f, P);
                c.drawLine(cx - s * 0.30f, cy + s * 0.42f, cx + s * 0.30f, cy + s * 0.42f, P);
                break;
            }
            case TRASH: {
                c.drawLine(cx - s * 0.72f, cy - s * 0.56f, cx + s * 0.72f, cy - s * 0.56f, P);
                c.drawLine(cx - s * 0.26f, cy - s * 0.56f, cx - s * 0.26f, cy - s * 0.82f, P);
                c.drawLine(cx - s * 0.26f, cy - s * 0.82f, cx + s * 0.26f, cy - s * 0.82f, P);
                c.drawLine(cx + s * 0.26f, cy - s * 0.82f, cx + s * 0.26f, cy - s * 0.56f, P);
                PATH.reset();
                PATH.moveTo(cx - s * 0.56f, cy - s * 0.44f);
                PATH.lineTo(cx - s * 0.44f, cy + s * 0.82f);
                PATH.lineTo(cx + s * 0.44f, cy + s * 0.82f);
                PATH.lineTo(cx + s * 0.56f, cy - s * 0.44f);
                c.drawPath(PATH, P);
                c.drawLine(cx - s * 0.16f, cy - s * 0.24f, cx - s * 0.12f, cy + s * 0.58f, P);
                c.drawLine(cx + s * 0.16f, cy - s * 0.24f, cx + s * 0.12f, cy + s * 0.58f, P);
                break;
            }
            case RENAME: {
                PATH.reset();
                PATH.moveTo(cx - s * 0.72f, cy + s * 0.72f);
                PATH.lineTo(cx - s * 0.58f, cy + s * 0.26f);
                PATH.lineTo(cx + s * 0.52f, cy - s * 0.84f);
                PATH.lineTo(cx + s * 0.86f, cy - s * 0.50f);
                PATH.lineTo(cx - s * 0.24f, cy + s * 0.58f);
                PATH.close();
                c.drawPath(PATH, P);
                c.drawLine(cx - s * 0.58f, cy + s * 0.26f, cx - s * 0.24f, cy + s * 0.58f, P);
                break;
            }
            case SORT: {
                c.drawLine(cx - s * 0.86f, cy - s * 0.52f, cx + s * 0.30f, cy - s * 0.52f, P);
                c.drawLine(cx - s * 0.86f, cy - s * 0.04f, cx + s * 0.02f, cy - s * 0.04f, P);
                c.drawLine(cx - s * 0.86f, cy + s * 0.44f, cx - s * 0.26f, cy + s * 0.44f, P);
                PATH.reset();
                PATH.moveTo(cx + s * 0.56f, cy - s * 0.62f);
                PATH.lineTo(cx + s * 0.56f, cy + s * 0.72f);
                PATH.moveTo(cx + s * 0.26f, cy + s * 0.40f);
                PATH.lineTo(cx + s * 0.56f, cy + s * 0.74f);
                PATH.lineTo(cx + s * 0.86f, cy + s * 0.40f);
                c.drawPath(PATH, P);
                break;
            }
            case PLAY: {
                PATH.reset();
                PATH.moveTo(cx - s * 0.52f, cy - s * 0.72f);
                PATH.lineTo(cx + s * 0.74f, cy);
                PATH.lineTo(cx - s * 0.52f, cy + s * 0.72f);
                PATH.close();
                P.setStyle(Paint.Style.FILL);
                c.drawPath(PATH, P);
                break;
            }
            case PAUSE: {
                P.setStyle(Paint.Style.FILL);
                R.set(cx - s * 0.48f, cy - s * 0.66f, cx - s * 0.12f, cy + s * 0.66f);
                c.drawRoundRect(R, s * 0.06f, s * 0.06f, P);
                R.set(cx + s * 0.12f, cy - s * 0.66f, cx + s * 0.48f, cy + s * 0.66f);
                c.drawRoundRect(R, s * 0.06f, s * 0.06f, P);
                break;
            }
            case NEXT: {
                P.setStyle(Paint.Style.FILL);
                PATH.reset();
                PATH.moveTo(cx - s * 0.62f, cy - s * 0.58f);
                PATH.lineTo(cx + s * 0.06f, cy);
                PATH.lineTo(cx - s * 0.62f, cy + s * 0.58f);
                PATH.close();
                c.drawPath(PATH, P);
                PATH.reset();
                PATH.moveTo(cx + s * 0.02f, cy - s * 0.58f);
                PATH.lineTo(cx + s * 0.70f, cy);
                PATH.lineTo(cx + s * 0.02f, cy + s * 0.58f);
                PATH.close();
                c.drawPath(PATH, P);
                R.set(cx + s * 0.74f, cy - s * 0.58f, cx + s * 0.92f, cy + s * 0.58f);
                c.drawRoundRect(R, s * 0.06f, s * 0.06f, P);
                break;
            }
            case PLUS: {
                c.drawLine(cx - s * 0.62f, cy, cx + s * 0.62f, cy, P);
                c.drawLine(cx, cy - s * 0.62f, cx, cy + s * 0.62f, P);
                break;
            }
            case MINUS: {
                c.drawLine(cx - s * 0.62f, cy, cx + s * 0.62f, cy, P);
                break;
            }
            case BOMB: {
                c.drawCircle(cx - s * 0.08f, cy + s * 0.14f, s * 0.56f, P);
                P.setStrokeWidth(Math.max(1.4f, size * 0.09f));
                c.drawLine(cx + s * 0.30f, cy - s * 0.26f, cx + s * 0.62f, cy - s * 0.58f, P);
                c.drawLine(cx + s * 0.62f, cy - s * 0.58f, cx + s * 0.86f, cy - s * 0.44f, P);
                c.drawLine(cx + s * 0.62f, cy - s * 0.58f, cx + s * 0.54f, cy - s * 0.86f, P);
                P.setStyle(Paint.Style.FILL);
                c.drawCircle(cx - s * 0.30f, cy - s * 0.08f, s * 0.10f, P);
                P.setStyle(Paint.Style.STROKE);
                break;
            }
            case MAZE: {
                R.set(cx - s * 0.84f, cy - s * 0.84f, cx + s * 0.84f, cy + s * 0.84f);
                c.drawRoundRect(R, s * 0.16f, s * 0.16f, P);
                PATH.reset();
                PATH.moveTo(cx - s * 0.46f, cy - s * 0.44f);
                PATH.lineTo(cx + s * 0.10f, cy - s * 0.44f);
                PATH.lineTo(cx + s * 0.10f, cy + s * 0.12f);
                PATH.lineTo(cx - s * 0.34f, cy + s * 0.12f);
                PATH.lineTo(cx - s * 0.34f, cy + s * 0.50f);
                PATH.lineTo(cx + s * 0.44f, cy + s * 0.50f);
                c.drawPath(PATH, P);
                P.setStyle(Paint.Style.FILL);
                c.drawCircle(cx + s * 0.44f, cy + s * 0.50f, s * 0.16f, P);
                P.setStyle(Paint.Style.STROKE);
                break;
            }
            case CLOUD: {
                PATH.reset();
                PATH.moveTo(cx - s * 0.66f, cy + s * 0.30f);
                PATH.cubicTo(cx - s * 1.00f, cy + s * 0.30f, cx - s * 0.98f, cy - s * 0.34f,
                        cx - s * 0.52f, cy - s * 0.30f);
                PATH.cubicTo(cx - s * 0.44f, cy - s * 0.86f, cx + s * 0.34f, cy - s * 0.92f,
                        cx + s * 0.44f, cy - s * 0.30f);
                PATH.cubicTo(cx + s * 0.96f, cy - s * 0.34f, cx + s * 1.00f, cy + s * 0.30f,
                        cx + s * 0.62f, cy + s * 0.30f);
                c.drawPath(PATH, P);
                c.drawLine(cx, cy + s * 0.12f, cx, cy + s * 0.86f, P);
                PATH.reset();
                PATH.moveTo(cx - s * 0.26f, cy + s * 0.60f);
                PATH.lineTo(cx, cy + s * 0.88f);
                PATH.lineTo(cx + s * 0.26f, cy + s * 0.60f);
                c.drawPath(PATH, P);
                break;
            }
            case EXPORT: {
                c.drawLine(cx, cy - s * 0.84f, cx, cy + s * 0.24f, P);
                PATH.reset();
                PATH.moveTo(cx - s * 0.30f, cy - s * 0.52f);
                PATH.lineTo(cx, cy - s * 0.86f);
                PATH.lineTo(cx + s * 0.30f, cy - s * 0.52f);
                c.drawPath(PATH, P);
                PATH.reset();
                PATH.moveTo(cx - s * 0.76f, cy + s * 0.16f);
                PATH.lineTo(cx - s * 0.76f, cy + s * 0.74f);
                PATH.lineTo(cx + s * 0.76f, cy + s * 0.74f);
                PATH.lineTo(cx + s * 0.76f, cy + s * 0.16f);
                c.drawPath(PATH, P);
                break;
            }
            case STAR: {
                PATH.reset();
                for (int i = 0; i < 10; i++) {
                    double a = -Math.PI / 2 + i * Math.PI / 5;
                    float r = (i % 2 == 0) ? s * 0.86f : s * 0.36f;
                    float px = cx + (float) Math.cos(a) * r;
                    float py = cy + (float) Math.sin(a) * r;
                    if (i == 0) PATH.moveTo(px, py);
                    else PATH.lineTo(px, py);
                }
                PATH.close();
                c.drawPath(PATH, P);
                break;
            }
            case REPEAT: {
                RectF rr = new RectF(cx - s * 0.66f, cy - s * 0.66f, cx + s * 0.66f, cy + s * 0.66f);
                c.drawArc(rr, 40, 250, false, P);
                PATH.reset();
                PATH.moveTo(cx + s * 0.50f, cy - s * 0.88f);
                PATH.lineTo(cx + s * 0.92f, cy - s * 0.62f);
                PATH.lineTo(cx + s * 0.52f, cy - s * 0.34f);
                c.drawPath(PATH, P);
                RectF rr2 = new RectF(cx - s * 0.34f, cy - s * 0.34f, cx + s * 0.98f, cy + s * 0.98f);
                c.drawArc(rr2, 220, 240, false, P);
                break;
            }
            case PREV: {
                P.setStyle(Paint.Style.FILL);
                PATH.reset();
                PATH.moveTo(cx + s * 0.62f, cy - s * 0.58f);
                PATH.lineTo(cx - s * 0.06f, cy);
                PATH.lineTo(cx + s * 0.62f, cy + s * 0.58f);
                PATH.close();
                c.drawPath(PATH, P);
                PATH.reset();
                PATH.moveTo(cx - s * 0.02f, cy - s * 0.58f);
                PATH.lineTo(cx - s * 0.70f, cy);
                PATH.lineTo(cx - s * 0.02f, cy + s * 0.58f);
                PATH.close();
                c.drawPath(PATH, P);
                R.set(cx - s * 0.92f, cy - s * 0.58f, cx - s * 0.74f, cy + s * 0.58f);
                c.drawRoundRect(R, s * 0.06f, s * 0.06f, P);
                break;
            }
            case HEART:
                heart(c, cx, cy, size, color, false);
                break;
            case GITHUB: {
                // 分支图形：左列两个节点 + 右侧一个节点，中间一条弧
                c.drawLine(cx - s * 0.40f, cy - s * 0.52f, cx - s * 0.40f, cy + s * 0.44f, P);
                c.drawCircle(cx - s * 0.40f, cy - s * 0.60f, s * 0.20f, P);
                c.drawCircle(cx - s * 0.40f, cy + s * 0.60f, s * 0.20f, P);
                c.drawCircle(cx + s * 0.48f, cy - s * 0.18f, s * 0.20f, P);
                PATH.reset();
                PATH.moveTo(cx - s * 0.40f, cy - s * 0.10f);
                PATH.cubicTo(cx - s * 0.36f, cy + s * 0.02f,
                        cx + s * 0.10f, cy - s * 0.02f,
                        cx + s * 0.30f, cy - s * 0.16f);
                c.drawPath(PATH, P);
                break;
            }
            default:
                break;
        }
    }

    /** 爱心：收藏按钮。filled 为实心（已收藏），否则空心。 */
    public static void heart(Canvas c, float cx, float cy, float size, int color, boolean filled) {
        P.reset();
        P.setAntiAlias(true);
        P.setColor(color);
        P.setStyle(filled ? Paint.Style.FILL : Paint.Style.STROKE);
        P.setStrokeWidth(Math.max(1.4f, size * 0.085f));
        P.setStrokeCap(Paint.Cap.ROUND);
        P.setStrokeJoin(Paint.Join.ROUND);
        float s = size / 2f;
        PATH.reset();
        PATH.moveTo(cx, cy + s * 0.74f);
        PATH.cubicTo(cx - s * 1.18f, cy - s * 0.06f, cx - s * 0.60f, cy - s * 0.98f,
                cx, cy - s * 0.34f);
        PATH.cubicTo(cx + s * 0.60f, cy - s * 0.98f, cx + s * 1.18f, cy - s * 0.06f,
                cx, cy + s * 0.74f);
        PATH.close();
        c.drawPath(PATH, P);
    }

    private static void drawGrid(Canvas c, float cx, float cy, float s, int n) {
        for (int i = 0; i < n; i++) {
            float t = n == 1 ? 0 : -s + 2 * s * i / (n - 1f);
            c.drawLine(cx + t, cy - s, cx + t, cy + s, P);
            c.drawLine(cx - s, cy + t, cx + s, cy + t, P);
        }
    }
}
