package com.circle.gomoku;

/** 主题配色：只换强调色，其余保持纯黑胶囊语言。 */
public class Theme {

    public static final String[] NAMES = {"雾蓝", "青碧", "紫藤", "松绿", "琥珀", "樱粉"};

    /** 标题 / 高亮色。 */
    public static final int[] ACCENT = {
            0xFFA8C7FA, 0xFF7FD3CA, 0xFFBFA8F5, 0xFF9BD9AE, 0xFFF2C879, 0xFFF0A6C0
    };

    public static int index() {
        int i = Settings.theme;
        if (i < 0) i = 0;
        if (i >= NAMES.length) i = NAMES.length - 1;
        return i;
    }

    public static String name() {
        return NAMES[index()];
    }

    /** 把主题色写入绘制层。 */
    public static void apply() {
        int a = ACCENT[index()];
        T.ACCENT = a;
        T.ACCENT_BG = blend(a, 0xFF000000, 0.62f);
        T.ACCENT_BG_DOWN = blend(a, 0xFF000000, 0.46f);
    }

    public static int blend(int c1, int c2, float t) {
        int r = (int) (((c1 >> 16) & 0xFF) * (1 - t) + ((c2 >> 16) & 0xFF) * t);
        int g = (int) (((c1 >> 8) & 0xFF) * (1 - t) + ((c2 >> 8) & 0xFF) * t);
        int b = (int) ((c1 & 0xFF) * (1 - t) + (c2 & 0xFF) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
