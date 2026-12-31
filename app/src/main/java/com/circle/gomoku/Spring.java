package com.circle.gomoku;

/**
 * 弹簧与橡皮筋曲线。
 *
 * <p>公式移植自 <a href="https://github.com/feice11/mochi-compose">mochi-compose</a>
 * （{@code MochiFollowSpring}、{@code rubberBand}，其越界回弹又改编自 Nevodev/Cresto）：
 * 位置与速度连续积分，目标每帧变化也不会重新起跳；橡皮筋用 UIScrollView 的经典公式，
 * 越拉越沉、只逼近上限不达到上限。</p>
 */
public final class Spring {

    private Spring() {
    }

    /**
     * 一维弹簧：往目标积分，response 是"大致几秒到位"、越小越快，damping 越小回弹越明显。
     * 每帧按 1/240s 子步积分，掉帧时也不会发散。
     */
    public static final class Axis {
        public float value;
        public float vel;

        public Axis(float v) {
            this.value = v;
        }

        public void snap(float v) {
            value = v;
            vel = 0f;
        }

        /** 往 target 走 dt 秒（dt 为秒），返回新的值。 */
        public float step(float target, float response, float damping, float dt) {
            if (!(dt > 0f)) return value;
            float omega = 6.2831855f / Math.max(0.01f, response);
            int steps = Math.max(1, (int) (dt / (1f / 240f)));
            float h = dt / steps;
            float x = value, v = vel;
            for (int i = 0; i < steps; i++) {
                float a = (target - x) * (omega * omega) - v * (2f * damping * omega);
                v += a * h;
                x += v * h;
            }
            value = x;
            vel = v;
            return x;
        }
    }

    /**
     * 橡皮筋：把"手指拖出边界的距离"换算成"元素实际移动的距离"。
     * 刚越界时几乎 1:1 跟手，越远越拉不动，只会无限接近 max 而达不到。
     *
     * @param overshoot 超出边界的距离，可为负（符号原样带出）
     * @param dimension 该方向上的视口尺寸
     * @param max       最多移动多远
     */
    public static float rubber(float overshoot, float dimension, float max) {
        if (max <= 0f || dimension <= 0f || overshoot == 0f) return 0f;
        float f = (1f - 1f / (Math.abs(overshoot) * 0.55f / dimension + 1f)) * dimension;
        float r = f / (1f + f / max);
        return overshoot < 0f ? -r : r;
    }
}
