package com.circle.gomoku;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;

import java.util.ArrayList;

/**
 * 转腕黑屏：快速转两下手腕让界面黑掉，再转三下恢复。
 *
 * 识别的是「一次完整的旋转」，不是「手腕在动」：
 * <pre>
 *   起转   角速度模长 &gt; 3.0 rad/s
 *   累计   期间对角速度积分，必须转过 140° 以上
 *   收尾   角速度回落到 1.2 rad/s 以下，且整段不超过 900ms
 * </pre>
 * 三个条件把「抬手看表」「慢慢翻腕」「走路晃手」都挡在外面：它们的角速度
 * 峰值太低、或者转过的角度太小。手腕换向时角速度必然过零，所以连转两下
 * 之间一定能被切分成两次独立的旋转。
 *
 * 两下的间隔要落在 1.4 秒内。黑屏后计数清零，重新数三下。
 */
public class Blackout implements SensorEventListener {

    public interface Listener {
        void onBlackout();

        void onWake();
    }

    /** 起转阈值，rad/s。 */
    private static final float ON = 3.0f;
    /** 收尾阈值，rad/s。与 ON 留出回差，避免在阈值附近反复开关。 */
    private static final float OFF = 1.2f;
    /** 一次旋转至少要转过这么多度。 */
    private static final float MIN_DEG = 140f;
    /** 一次旋转最长持续时间，超过就不算「快速」。 */
    private static final long MAX_SPIN_MS = 900;
    /** 相邻两下的最大间隔。 */
    private static final long GAP_MS = 1400;

    /** 加速度计回退路径：冲击峰值门槛（m/s²，含重力）。 */
    private static final float ACC_PEAK = 17f;

    private static final float RAD2DEG = (float) (180.0 / Math.PI);

    private SensorManager sm;
    private Sensor gyro, acc;
    private Listener ln;

    public boolean available = false;
    /** 走的是陀螺仪还是加速度计。 */
    public boolean usingGyro = false;

    private boolean spinning = false;
    private long spinT0 = 0, lastTs = 0;
    private float spinDeg = 0;

    private float peak = 0;
    private boolean pulsing = false;

    private boolean black = false;
    private final ArrayList<Long> hits = new ArrayList<>();

    public boolean isBlack() {
        return black;
    }

    /** 外部（点屏幕 / 返回键）恢复时同步状态，免得内部还以为黑着。 */
    public void forceWake() {
        black = false;
        hits.clear();
        spinning = false;
        spinDeg = 0;
    }

    public boolean start(Context c, Listener l) {
        ln = l;
        reset();
        try {
            sm = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
            if (sm == null) return false;
            gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
            acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if (gyro != null) {
                usingGyro = true;
                sm.registerListener(this, gyro, SensorManager.SENSOR_DELAY_GAME);
            } else if (acc != null) {
                usingGyro = false;
                sm.registerListener(this, acc, SensorManager.SENSOR_DELAY_GAME);
            } else {
                return false;
            }
            available = true;
            return true;
        } catch (Throwable t) {
            available = false;
            return false;
        }
    }

    public void stop() {
        try {
            if (sm != null) sm.unregisterListener(this);
        } catch (Throwable ignored) {
        }
        sm = null;
        gyro = null;
        acc = null;
        available = false;
        reset();
    }

    private void reset() {
        spinning = false;
        spinT0 = 0;
        lastTs = 0;
        spinDeg = 0;
        peak = 0;
        pulsing = false;
        black = false;
        hits.clear();
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        if (e == null || e.sensor == null) return;
        int type = e.sensor.getType();
        long now = SystemClock.uptimeMillis();
        if (type == Sensor.TYPE_GYROSCOPE) {
            if (usingGyro) feed(e.values, now);
        } else if (type == Sensor.TYPE_ACCELEROMETER) {
            if (!usingGyro) feedAcc(e.values, now);
        }
    }

    /** 角速度原始读数（rad/s）。包内可见，测试直接喂序列。 */
    void feed(float[] w, long now) {
        if (w.length < 3) return;
        float mag = (float) Math.sqrt(w[0] * w[0] + w[1] * w[1] + w[2] * w[2]);

        if (spinning) {
            if (lastTs > 0 && now > lastTs) {
                float dt = (now - lastTs) / 1000f;
                if (dt > 0.2f) dt = 0.2f;
                spinDeg += mag * dt * RAD2DEG;
            }
            if (mag < OFF) {
                spinning = false;
                long dur = now - spinT0;
                if (spinDeg >= MIN_DEG && dur <= MAX_SPIN_MS) hit(now);
                spinDeg = 0;
            } else if (now - spinT0 > MAX_SPIN_MS) {
                // 转太久：多半是在慢慢转手腕，直接作废
                spinning = false;
                spinDeg = 0;
            }
        } else if (mag > ON) {
            spinning = true;
            spinT0 = now;
            spinDeg = 0;
        }
        lastTs = now;
    }

    /** 加速度计回退：抓短促的冲击峰。 */
    void feedAcc(float[] a, long now) {
        if (a.length < 3) return;
        float mag = (float) Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
        if (!pulsing) {
            if (mag > ACC_PEAK) {
                pulsing = true;
                peak = mag;
            }
            return;
        }
        if (mag > peak) peak = mag;
        if (mag < peak * 0.72f) {
            float p = peak;
            pulsing = false;
            peak = 0;
            if (p >= ACC_PEAK) hit(now);
        }
    }

    private void hit(long now) {
        hits.add(now);
        // 只留窗口内的，太早的直接丢掉
        while (!hits.isEmpty() && now - hits.get(0) > GAP_MS) hits.remove(0);
        int need = black ? 3 : 2;
        if (hits.size() >= need) {
            hits.clear();
            if (black) {
                black = false;
                if (ln != null) ln.onWake();
            } else {
                black = true;
                if (ln != null) ln.onBlackout();
            }
        }
    }

    /** 只探测不注册，给设置页显示这台机器会走哪条路。 */
    public static String describe(Context c) {
        try {
            SensorManager m = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
            if (m == null) return "无传感器服务";
            if (m.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null) return "陀螺仪";
            if (m.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null) return "仅加速度计";
            return "不支持";
        } catch (Throwable t) {
            return "不支持";
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }
}
