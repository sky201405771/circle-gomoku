package com.circle.gomoku;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;

/**
 * 传感器封装：姿态 → 手腕倾角；加速度计 → 握拳冲击。
 *
 * Android 上真正好用的是「旋转矢量」，但它是厂商在 HAL 里算出来的融合量，
 * 白牌手表常常只透传原始三轴，于是 getDefaultSensor() 直接返回 null —— 这
 * 并不代表机器里没有陀螺仪。所以这里按三级回退：
 *
 * <pre>
 *   1. 游戏旋转矢量 / 旋转矢量   现成姿态，直接取欧拉角
 *   2. 原始陀螺仪积分            零偏自校准 + 加速度计重力做低频校正
 *   3. 只有加速度计              用重力方向的相对旋转估倾角
 * </pre>
 *
 * 三条路都归一到「相对开启基准的 roll / pitch 角度」，上层完全无感。
 *
 * 握拳没有专门的传感器可用，只能靠加速度计抓手腕短促发力产生的冲击峰：
 * 高于检测下限开始记录，回落后把峰值交出去，由 {@link Gesture} 按
 * 「握拳灵敏度」决定这次算不算数。
 */
public class Tilt implements SensorEventListener {

    public interface Listener {
        /** 相对开启时基准的倾角，单位度。 */
        void onTilt(float relRollDeg, float relPitchDeg);

        /** 一次冲击的峰值（去重力后的模长，米/秒²）。 */
        void onGrip(float strength);
    }

    /** 姿态来源：融合传感器 / 陀螺仪积分 / 纯重力感应。 */
    public static final int SRC_ROT = 0;
    public static final int SRC_GYRO = 1;
    public static final int SRC_ACC = 2;

    /** 检测下限，低于这个值连记录都不做。灵敏度阈值在 Gesture 里。 */
    private static final float TRIG = 4.0f;
    /** 回落到峰值的这个比例才认为冲击结束。 */
    private static final float END_RATIO = 0.42f;

    private static final float RAD2DEG = (float) (180.0 / Math.PI);
    /** 静止判定：角速度模长低于它算"手没动"，用来估零偏。 */
    private static final float STILL_W = 0.12f;
    /** 连续静止多久才开始更新零偏（太短会把慢速倾斜学成零偏）。 */
    private static final long STILL_MS = 900;
    /** 零偏跟踪速度：约 5 秒时间常数，慢到不会吃掉真实的缓慢倾斜。 */
    private static final float BIAS_K = 0.010f;
    /** 加速度计对积分角的拉回强度（每帧），只治漂移，不改手感。 */
    private static final float FUSE_K = 0.030f;
    /** 纯重力感应模式的低通时间常数（毫秒）。 */
    private static final float ACC_TAU = 110f;

    private SensorManager sm;
    private Sensor rot;
    private Sensor gyro;
    private Sensor acc;
    private Listener ln;

    public boolean available = false;
    public int sourceType = SRC_ROT;
    public String source = "—";

    private final float[] rv = new float[4];
    private final float[] rm = new float[9];
    private final float[] ang = new float[3];

    private boolean haveBase = false;
    private float basePitch, baseRoll;

    /** 开启瞬间的重力方向，回退路径的倾角基准。 */
    private final float[] g0 = new float[3];
    private boolean baseG = false;

    /** 陀螺仪零偏与积分角。 */
    private final float[] bias = new float[3];
    private final float[] calSum = new float[3];
    private int calN = 0;
    private float intPitch, intRoll;
    private long lastGyro = 0;
    private long stillFrom = 0;

    /** 加速度计低通后的重力。 */
    private final float[] grav = new float[3];
    private boolean gravInit = false;
    private float accPitch, accRoll, smPitch, smRoll;
    private long lastAcc = 0;

    private float peak = 0f;
    private boolean pulsing = false;

    /** 开启并注册；三种姿态来源都拿不到才返回 false。 */
    public boolean start(Context c, Listener l) {
        ln = l;
        reset();
        try {
            sm = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
            if (sm == null) return false;

            rot = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR);
            if (rot != null) {
                sourceType = SRC_ROT;
                source = "游戏旋转矢量";
            } else {
                rot = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
                if (rot != null) {
                    sourceType = SRC_ROT;
                    source = "旋转矢量";
                }
            }
            acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE);

            if (rot == null) {
                if (gyro != null) {
                    sourceType = SRC_GYRO;
                    source = acc != null ? "陀螺仪积分" : "陀螺仪积分·无重力校正";
                } else if (acc != null) {
                    sourceType = SRC_ACC;
                    source = "重力感应";
                } else {
                    // 连加速度计都没有，握拳和倾斜都无从谈起
                    return false;
                }
            }

            if (rot != null) sm.registerListener(this, rot, SensorManager.SENSOR_DELAY_GAME);
            if (gyro != null && sourceType == SRC_GYRO) {
                sm.registerListener(this, gyro, SensorManager.SENSOR_DELAY_GAME);
            }
            if (acc != null) sm.registerListener(this, acc, SensorManager.SENSOR_DELAY_GAME);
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
        rot = null;
        gyro = null;
        acc = null;
        available = false;
    }

    private void reset() {
        haveBase = false;
        baseG = false;
        gravInit = false;
        pulsing = false;
        peak = 0f;
        calN = 0;
        for (int i = 0; i < 3; i++) {
            bias[i] = 0f;
            calSum[i] = 0f;
            g0[i] = 0f;
            grav[i] = 0f;
        }
        intPitch = intRoll = 0f;
        accPitch = accRoll = 0f;
        smPitch = smRoll = 0f;
        lastGyro = 0L;
        lastAcc = 0L;
        stillFrom = 0L;
    }

    /** 把当前姿态设为新的零点（用户换了姿势时用）。 */
    public void rebase() {
        haveBase = false;
        baseG = false;
        intPitch = intRoll = 0f;
        accPitch = accRoll = 0f;
        smPitch = smRoll = 0f;
        lastGyro = 0L;
        emit(0f, 0f);   // 立刻告诉上层归零，别让指针还按旧角度飘
    }

    public boolean hasGripSensor() {
        return acc != null;
    }

    /** 只探测不注册，给设置页显示"这台机器会走哪条路"。 */
    public static String describe(Context c) {
        try {
            SensorManager m = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
            if (m == null) return "无传感器服务";
            if (m.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) != null) return "旋转矢量";
            if (m.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null) return "旋转矢量";
            if (m.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null) {
                return m.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
                        ? "陀螺仪积分" : "陀螺仪积分·无重力";
            }
            if (m.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null) return "重力感应";
            return "不支持";
        } catch (Throwable t) {
            return "不支持";
        }
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        if (e == null || e.sensor == null) return;
        int type = e.sensor.getType();
        if (type == Sensor.TYPE_GAME_ROTATION_VECTOR || type == Sensor.TYPE_ROTATION_VECTOR) {
            if (sourceType == SRC_ROT) handleRot(e.values);
        } else if (type == Sensor.TYPE_GYROSCOPE) {
            // 事件时间戳是纳秒，这里统一折算成毫秒
            if (sourceType == SRC_GYRO) handleGyro(e.values, e.timestamp / 1000000L);
        } else if (type == Sensor.TYPE_ACCELEROMETER) {
            handleAcc(e.values, SystemClock.uptimeMillis());
        }
    }

    // ---------------- 路径一：现成姿态 ----------------

    private void handleRot(float[] v) {
        int n = Math.min(4, v.length);
        for (int i = 0; i < 4; i++) rv[i] = i < n ? v[i] : 0f;
        try {
            SensorManager.getRotationMatrixFromVector(rm, rv);
            SensorManager.getOrientation(rm, ang);
        } catch (Throwable t) {
            return;
        }
        float pitch = (float) Math.toDegrees(ang[1]);
        float roll = (float) Math.toDegrees(ang[2]);
        if (!haveBase) {
            basePitch = pitch;
            baseRoll = roll;
            haveBase = true;
            emit(0f, 0f);
            return;
        }
        float dPitch = wrap(pitch - basePitch);
        float dRoll = wrap(roll - baseRoll);
        emit(dRoll, dPitch);
    }

    // ---------------- 路径二：原始陀螺仪积分 ----------------

    /**
     * @param ts 事件时间戳，单位毫秒；传 0 表示用当前 uptime 兜底。
     */
    void handleGyro(float[] w, long ts) {
        if (w.length < 3) return;
        long now = ts > 0 ? ts : SystemClock.uptimeMillis();
        if (now <= 0L) now = 1L;
        if (lastGyro == 0L) {
            lastGyro = now;
            return;
        }
        float dt = (now - lastGyro) / 1000f;
        lastGyro = now;
        if (dt <= 0f) return;
        if (dt > 0.2f) dt = 0.2f;

        // 开机头几帧先静置求一次零偏，之后靠静止期慢速跟踪
        if (calN >= 0) {
            if (calN < 12) {
                calSum[0] += w[0];
                calSum[1] += w[1];
                calSum[2] += w[2];
                calN++;
                for (int i = 0; i < 3; i++) bias[i] = calSum[i] / calN;
                return;
            }
            calN = -1;
        }

        float wx = w[0] - bias[0];
        float wy = w[1] - bias[1];
        float wz = w[2] - bias[2];
        float mag = (float) Math.sqrt(wx * wx + wy * wy + wz * wz);

        if (mag < STILL_W) {
            if (stillFrom == 0L) stillFrom = now;
            if (now - stillFrom > STILL_MS) {
                for (int i = 0; i < 3; i++) bias[i] += (w[i] - bias[i]) * BIAS_K;
            }
        } else {
            stillFrom = 0L;
        }

        intPitch += wx * dt * RAD2DEG;
        intRoll += wy * dt * RAD2DEG;

        if (baseG) {
            // 静止时更信重力，动起来时更信陀螺，避免抬手带来的假加速度把角度拽歪
            float k = stillFrom != 0L && now - stillFrom > STILL_MS ? FUSE_K * 3.2f : FUSE_K;
            intPitch += (accPitch - intPitch) * k;
            intRoll += (accRoll - intRoll) * k;
        }
        emit(intRoll, intPitch);
    }

    // ---------------- 加速度计：握拳 + 重力姿态 ----------------

    void handleAcc(float[] a, long now) {
        if (a.length < 3) return;
        if (now <= 0L) now = SystemClock.uptimeMillis();

        if (!gravInit) {
            grav[0] = a[0];
            grav[1] = a[1];
            grav[2] = a[2];
            gravInit = true;
        } else {
            // 低通估重力，剩下的就是手腕自己的动作
            final float k = 0.90f;
            grav[0] = grav[0] * k + a[0] * (1 - k);
            grav[1] = grav[1] * k + a[1] * (1 - k);
            grav[2] = grav[2] * k + a[2] * (1 - k);
        }
        gripFrom(a);

        if (sourceType == SRC_ROT) return;   // 姿态有现成的，加速度计只管握拳
        updateGravityTilt(now);
    }

    /**
     * 用「基准重力向量 → 当前重力向量」的旋转来还原倾角。
     *
     * 加速度计静止时读数就是反重力方向，两个方向的夹角天然给出两个倾斜
     * 自由度（绕重力轴那一圈本来就不可观测，而倾斜控制也用不到）。相比
     * 换算欧拉角，这个做法没有万向锁：表盘竖直握着时 roll 照样稳定。
     */
    private void updateGravityTilt(long now) {
        float nx = grav[0], ny = grav[1], nz = grav[2];
        float n = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (n < 1e-3f) return;
        // 离开 1g 太多说明正在甩手，这一帧的重力方向不可信
        boolean shaky = n < 6.5f || n > 13.5f;
        nx /= n;
        ny /= n;
        nz /= n;

        if (!baseG) {
            g0[0] = nx;
            g0[1] = ny;
            g0[2] = nz;
            baseG = true;
            accPitch = accRoll = 0f;
            intPitch = intRoll = 0f;
            smPitch = smRoll = 0f;
            return;
        }

        float cx = g0[1] * nz - g0[2] * ny;
        float cy = g0[2] * nx - g0[0] * nz;
        float cz = g0[0] * ny - g0[1] * nx;
        float s = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
        float d = g0[0] * nx + g0[1] * ny + g0[2] * nz;
        if (s > 1e-4f && !shaky) {
            float ang = (float) Math.atan2(s, d) / s;
            accPitch = clamp(cx * ang * RAD2DEG);
            accRoll = clamp(cy * ang * RAD2DEG);
        }

        if (sourceType != SRC_ACC) return;
        float dt = lastAcc == 0L ? 20f : Math.max(1f, Math.min(80f, now - lastAcc));
        lastAcc = now;
        float k = 1f - (float) Math.exp(-dt / ACC_TAU);
        smPitch += (accPitch - smPitch) * k;
        smRoll += (accRoll - smRoll) * k;
        emit(smRoll, smPitch);
    }

    private void gripFrom(float[] a) {
        float lx = a[0] - grav[0];
        float ly = a[1] - grav[1];
        float lz = a[2] - grav[2];
        float mag = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);

        if (!pulsing) {
            if (mag > TRIG) {
                pulsing = true;
                peak = mag;
            }
            return;
        }
        if (mag > peak) peak = mag;
        if (mag < peak * END_RATIO) {
            float p = peak;
            pulsing = false;
            peak = 0f;
            if (ln != null && p >= TRIG) ln.onGrip(p);
        }
    }

    private void emit(float roll, float pitch) {
        if (ln == null) return;
        ln.onTilt(clamp(roll), clamp(pitch));
    }

    /** 手腕不可能拧到 90° 以上，超出的都是解算翻转 / 积分跑飞，直接夹住。 */
    private static float clamp(float v) {
        if (v > 80f) return 80f;
        if (v < -80f) return -80f;
        return v;
    }

    private static float wrap(float deg) {
        while (deg > 180f) deg -= 360f;
        while (deg < -180f) deg += 360f;
        return deg;
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }
}
