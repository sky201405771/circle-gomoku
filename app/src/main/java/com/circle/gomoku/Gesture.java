package com.circle.gomoku;

/**
 * 陀螺仪手势的纯逻辑层（v7.0 位置映射）。
 *
 * 三代模型：
 * <pre>
 *   v6.4 摇杆   倾角当速度，倾一点指针就冲出去，根本停不住；
 *   v6.5 步进   一格一格走，但按住会按节拍一直走 —— 手腕只要没完全持平，
 *               指针就顺着偏的方向一路走到边；
 *   v7.0 定位   倾角直接对应"相对基准格偏几格"，倾多少走多少，
 *               手一停指针就定住，回正就回原位。
 * </pre>
 *
 * 位置映射的好处是光标位置和手腕姿态一一对应：不存在"越走越远"这回事，
 * 因为它压根不是速度积分。为了防手腕微抖在格边界来回跳，取整带 0.62 格的
 * 滞回；为了不让抬手变成瞬移，一帧最多挪一格（约 16ms，看起来是滑过去）。
 *
 * 握拳逻辑不变：阈值 + 去抖，选中/确认由棋盘层处理。
 */
public class Gesture {

    /** 三档灵敏度名称，设置页与棋盘提示共用。 */
    public static final String[] SENS_T = {"迟钝", "正常", "灵敏"};

    /** 灵敏度增益：同样倾角下，灵敏档走得更远（每格角度更小）。 */
    private static final float[] P_GAIN = {0.70f, 1.00f, 1.38f};

    /** 取整滞回：越过 0.62 格才算换格，退到 0.38 格才算退回，防边界抖动。 */
    private static final float HYST = 0.62f;

    /** 握拳：触发阈值(米/秒²) / 两次最短间隔(ms) */
    private static final float[] G_THR = {11.0f, 7.2f, 4.6f};
    private static final long[] G_GAP = {520, 380, 250};

    /** 相对基准的格偏移（已量化）。棋盘层：光标 = 基准格 + 偏移。 */
    public int dx, dy;

    private float aimX, aimY;        // 输入角（度），已相对基准
    private float smX, smY;          // 平滑后的输入
    private float tau = 90f;         // 输入低通，压手腕微抖

    /** 每格对应角度（度）。开启手势时按棋盘大小自适应，见 {@link #setSpan}。 */
    private float perCell = 6.5f;
    private float gain = P_GAIN[1];

    private float gripThr = G_THR[1];
    private long gripGap = G_GAP[1];
    private long lastGrip = -100000L;
    private int gripCount = 0;

    private long lastT = 0;
    private boolean started = false;

    /**
     * 按棋盘大小定"一格几度"。
     *
     * 目标是「手腕转 45° 能摸到最外圈」：9 路只要 36°，19 路则压到每格 5°。
     * 不这么自适应的话，大棋盘用 9 路的角度根本走不到角上，小棋盘又细得发飘。
     */
    public void setSpan(int cols, int rows) {
        float half = Math.max(1f, Math.max(cols - 1, rows - 1) / 2f);
        perCell = Math.max(3.4f, Math.min(8.5f, 45f / half));
        reset();
    }

    /** 移动灵敏度：0 迟钝 / 1 正常 / 2 灵敏。 */
    public void setPointerSens(int level) {
        int i = Math.max(0, Math.min(2, level));
        gain = P_GAIN[i];
    }

    /** 握拳灵敏度：0 迟钝 / 1 正常 / 2 灵敏。 */
    public void setGripSens(int level) {
        int i = Math.max(0, Math.min(2, level));
        gripThr = G_THR[i];
        gripGap = G_GAP[i];
    }

    public float gripThreshold() {
        return gripThr;
    }

    public int grips() {
        return gripCount;
    }

    /** 设备相对基准的倾角（度）。左右为 roll，前后为 pitch（正 = 屏幕朝上）。 */
    public void setTilt(float relRollDeg, float relPitchDeg) {
        aimX = relRollDeg;
        aimY = relPitchDeg;
    }

    /**
     * 一次加速度冲击。strength 是去重力后的峰值（米/秒²）。
     * 返回 true 表示这次算作一次有效握拳（已过阈值与去抖）。
     */
    public boolean grip(float strength, long nowMs) {
        if (strength < gripThr) return false;
        if (nowMs - lastGrip < gripGap) return false;
        lastGrip = nowMs;
        gripCount++;
        return true;
    }

    /**
     * 推进一帧。偏移量有变化时返回 true —— 手不动就一直返回 false，光标自然定住。
     */
    public boolean update(long nowMs) {
        if (!started) {
            lastT = nowMs;
            started = true;
        }
        float step = (nowMs - lastT) / 1000f;
        lastT = nowMs;
        if (step < 0f) step = 0f;
        if (step > 0.08f) step = 0.08f;

        // 输入低通：手腕的微抖不该让光标在格边界上来回蹭
        float ki = 1f - (float) Math.exp(-step / (tau / 1000f));
        smX += (aimX - smX) * ki;
        smY += (aimY - smY) * ki;

        float span = perCell / gain;
        int nx = latch(smX / span, dx);
        // pitch 正 = 屏幕朝上，对应屏幕坐标的"上"，所以取负
        int ny = latch(-smY / span, dy);
        if (nx == dx && ny == dy) return false;
        dx = nx;
        dy = ny;
        return true;
    }

    /**
     * 把以格为单位的连续偏移吸附到整数格。
     *
     * 一次只挪一格：手甩到 4 格开外时，光标会连着几帧一格一格滑过去，
     * 而不是"啪"地瞬移，视觉上更像被手带着走。
     */
    private static int latch(float u, int cur) {
        int target = Math.round(u);
        if (target == cur) return cur;
        if (target > cur) return u > cur + HYST ? cur + 1 : cur;
        return u < cur - HYST ? cur - 1 : cur;
    }

    /** 复位输入状态（开启手势、或测试切换用例时用）。偏移也一起归零。 */
    public void reset() {
        smX = smY = 0;
        dx = dy = 0;
        lastT = 0;
        started = false;
    }
}
