package com.circle.gomoku;

/** 全局设置。 */
public class Settings {

    public static int boardN = 15;
    public static int goBoardN = 19;
    public static int board2048 = 4;
    /** 扫雷难度：0 轻松 8×8、1 标准 10×10、2 硬核 12×12。 */
    public static int mineLevel = 0;
    /** 扫雷是否用自定义盘面（行 / 列 / 雷数）。 */
    public static boolean mineCustom = false;
    public static int mineRows = 10;
    public static int mineCols = 10;
    public static int mineMines = 18;
    /** 重力迷宫关卡档位：0..3，对应 9/11/13/15 的迷宫。 */
    public static int mazeLevel = 0;
    public static int humanColor = 1;      // 1 黑 2 白（围棋/五子棋）
    public static int hostSpeed = 3;       // 1..5
    public static String diff = "normal";
    public static String goDiff = "normal";
    public static String xqDiff = "normal";
    public static String tttDiff = "normal";
    public static String hostDiff = "normal";
    public static boolean sound = true;
    public static boolean vib = true;
    public static boolean confirmMove = false;
    public static boolean showCoord = true;

    // 手势对弈
    public static boolean gyroOn = false;
    public static int gyroPointer = 1;     // 0 迟钝 1 正常 2 灵敏
    public static int gyroGrip = 1;

    // 外观
    public static int theme = 0;
    public static String bgHome = "";
    public static String bgBoard = "";
    public static int bgBlur = 0;          // 0..100
    public static int bgBright = 100;      // 0..200，100 为原图
    public static boolean glassOn = false; // 卡片毛玻璃
    public static int glassBlur = 35;      // 0..100，叠在 bgBlur 之上
    public static boolean roundScreen = true;
    public static boolean crownReverse = false;
    public static int crownSens = 100;     // 30..250 表冠灵敏度（%）

    // 文字与界面
    public static int uiScalePct = 100;    // 80..130 界面大小
    public static int fontPct = 100;       // 85..135 字体大小
    public static int fontWeight = 1;      // 0 细 1 常规 2 中粗 3 粗
    /** 列表滚动动效：0 纵深（缩放）1 简洁（不缩放，最省） */
    public static int listMotion = 0;

    public static final String[] MOTION_T = {"纵深", "简洁"};
    public static final String[] WEIGHT_T = {"细", "常规", "中粗", "粗"};
    public static final String[] WEIGHT_S = {"细", "常", "中", "粗"};

    // 更新
    /** 启动时自动检测新版本：只读不装，非强制，随时可关。 */
    public static boolean autoUpdate = true;

    // 转腕黑屏
    public static boolean blackoutOn = false;

    // 后台悬浮球
    public static boolean floatOn = false;

    // 人生重开
    public static boolean lifeAuto = false;
    public static int lifeSpeed = 3;       // 1..5

    /** 设备本身是否圆屏，由 MainActivity 在启动时写入。 */
    public static boolean deviceRound = true;

    public static final String[] DIFF_V = {"idiot", "easy", "normal", "hard", "hell"};
    public static final String[] DIFF_T = {"白痴", "简单", "普通", "困难", "地狱"};

    public static void load() {
        boardN = Store.getInt("boardN", 15);
        goBoardN = Store.getInt("goBoardN", 19);
        board2048 = Store.getInt("board2048", 4);
        mineLevel = Store.getInt("mineLevel", 0);
        mineCustom = Store.getInt("mineCustom", 0) != 0;
        mineRows = Store.getInt("mineRows", 10);
        mineCols = Store.getInt("mineCols", 10);
        mineMines = Store.getInt("mineMines", 18);
        mazeLevel = Store.getInt("mazeLevel", 0);
        humanColor = Store.getInt("humanColor", 1);
        hostSpeed = Store.getInt("hostSpeed", 3);
        diff = Store.getStr("diff", "normal");
        goDiff = Store.getStr("goDiff", "normal");
        xqDiff = Store.getStr("xqDiff", "normal");
        tttDiff = Store.getStr("tttDiff", "normal");
        hostDiff = Store.getStr("hostDiff", "normal");
        sound = Store.getBool("sound", true);
        vib = Store.getBool("vib", true);
        confirmMove = Store.getBool("confirmMove", false);
        showCoord = Store.getBool("showCoord", true);
        gyroOn = Store.getBool("gyroOn", false);
        gyroPointer = Store.getInt("gyroPointer", 1);
        gyroGrip = Store.getInt("gyroGrip", 1);

        autoUpdate = Store.getBool("autoUpdate", true);
        blackoutOn = Store.getBool("blackoutOn", false);
        floatOn = Store.getBool("floatOn", false);

        theme = Store.getInt("theme", 0);
        bgHome = Store.getStr("bgHome", "");
        bgBoard = Store.getStr("bgBoard", "");
        bgBlur = Store.getInt("bgBlur", 0);
        bgBright = Store.getInt("bgBright", 100);
        glassOn = Store.getBool("glassOn", false);
        glassBlur = Store.getInt("glassBlur", 35);
        roundScreen = Store.getBool("roundScreen", deviceRound);
        crownReverse = Store.getBool("crownReverse", false);
        crownSens = Store.getInt("crownSens", 100);
        uiScalePct = Store.getInt("uiScalePct", 100);
        fontPct = Store.getInt("fontPct", 100);
        fontWeight = Store.getInt("fontWeight", 1);
        listMotion = Store.getInt("listMotion", 0);
        lifeAuto = Store.getBool("lifeAuto", false);
        lifeSpeed = Store.getInt("lifeSpeed", 3);

        Sfx.soundOn = sound;
        Sfx.vibOn = vib;
        Theme.apply();
        applyText();
    }

    /** 把字号 / 字重写进绘制层。 */
    public static void applyText() {
        T.fontScale = Math.max(0.80f, Math.min(1.40f, fontPct / 100f));
        T.weight = Math.max(0, Math.min(3, fontWeight));
    }

    public static void save() {
        Store.setInt("boardN", boardN);
        Store.setInt("goBoardN", goBoardN);
        Store.setInt("board2048", board2048);
        Store.setInt("mineLevel", mineLevel);
        Store.setInt("mineCustom", mineCustom ? 1 : 0);
        Store.setInt("mineRows", mineRows);
        Store.setInt("mineCols", mineCols);
        Store.setInt("mineMines", mineMines);
        Store.setInt("mazeLevel", mazeLevel);
        Store.setInt("humanColor", humanColor);
        Store.setInt("hostSpeed", hostSpeed);
        Store.setStr("diff", diff);
        Store.setStr("goDiff", goDiff);
        Store.setStr("xqDiff", xqDiff);
        Store.setStr("tttDiff", tttDiff);
        Store.setStr("hostDiff", hostDiff);
        Store.setBool("sound", sound);
        Store.setBool("vib", vib);
        Store.setBool("confirmMove", confirmMove);
        Store.setBool("showCoord", showCoord);
        Store.setBool("gyroOn", gyroOn);
        Store.setInt("gyroPointer", gyroPointer);
        Store.setInt("gyroGrip", gyroGrip);

        Store.setInt("theme", theme);
        Store.setStr("bgHome", bgHome);
        Store.setStr("bgBoard", bgBoard);
        Store.setInt("bgBlur", bgBlur);
        Store.setInt("bgBright", bgBright);
        Store.setBool("glassOn", glassOn);
        Store.setInt("glassBlur", glassBlur);
        Store.setBool("roundScreen", roundScreen);
        Store.setBool("crownReverse", crownReverse);
        Store.setInt("crownSens", crownSens);
        Store.setInt("uiScalePct", uiScalePct);
        Store.setInt("fontPct", fontPct);
        Store.setInt("fontWeight", fontWeight);
        Store.setInt("listMotion", listMotion);
        Store.setBool("autoUpdate", autoUpdate);
        Store.setBool("blackoutOn", blackoutOn);
        Store.setBool("floatOn", floatOn);
        Store.setBool("lifeAuto", lifeAuto);
        Store.setInt("lifeSpeed", lifeSpeed);
    }

    public static void resetAll() {
        boardN = 15;
        goBoardN = 19;
        board2048 = 4;
        mineLevel = 0;
        mineCustom = false;
        mineRows = 10;
        mineCols = 10;
        mineMines = 18;
        mazeLevel = 0;
        humanColor = 1;
        hostSpeed = 3;
        diff = goDiff = xqDiff = tttDiff = hostDiff = "normal";
        sound = true;
        vib = true;
        confirmMove = false;
        showCoord = true;
        gyroOn = false;
        gyroPointer = 1;
        gyroGrip = 1;

        theme = 0;
        bgBlur = 0;
        bgBright = 100;
        glassOn = false;
        glassBlur = 35;
        roundScreen = deviceRound;
        crownReverse = false;
        crownSens = 100;
        uiScalePct = 100;
        fontPct = 100;
        fontWeight = 1;
        listMotion = 0;
        autoUpdate = true;
        blackoutOn = false;
        floatOn = false;
        lifeAuto = false;
        lifeSpeed = 3;

        save();
        Sfx.soundOn = sound;
        Sfx.vibOn = vib;
        Theme.apply();
        applyText();
    }

    public static String diffOf(String gid) {
        if ("gomoku".equals(gid)) return diff;
        if ("go".equals(gid)) return goDiff;
        if ("xiangqi".equals(gid)) return xqDiff;
        return tttDiff;
    }

    public static void setDiff(String gid, String v) {
        if ("gomoku".equals(gid)) diff = v;
        else if ("go".equals(gid)) goDiff = v;
        else if ("xiangqi".equals(gid)) xqDiff = v;
        else tttDiff = v;
        save();
    }

    public static int level(String v) {
        for (int i = 0; i < DIFF_V.length; i++) if (DIFF_V[i].equals(v)) return i;
        return 2;
    }

    public static String diffName(String v) {
        int i = level(v);
        return DIFF_T[i];
    }

    public static int hostDelay() {
        int[] ms = {900, 650, 430, 280, 160};
        int i = Math.max(1, Math.min(5, hostSpeed)) - 1;
        return ms[i];
    }

    /** 人生自动推进间隔。 */
    public static int lifeDelay() {
        int[] ms = {1500, 1000, 700, 450, 260};
        int i = Math.max(1, Math.min(5, lifeSpeed)) - 1;
        return ms[i];
    }
}
