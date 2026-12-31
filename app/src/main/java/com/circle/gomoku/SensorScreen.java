package com.circle.gomoku;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

import java.util.List;

/**
 * 传感器诊断页：这台表到底上报了什么、原始读数是不是真在动。
 *
 * 白牌手表常见的坑是「有硬件、没融合」——陀螺仪能读出角速度，但系统不做
 * 旋转矢量，第三方 App 调标准接口只能拿到 null。这一页把原始清单摊开，
 * 截图发群里就能判断问题出在哪一层。
 */
public class SensorScreen extends ListScreen implements SensorEventListener {

    private final SensorManager sm;
    private final float[] accV = new float[3];
    private final float[] gyroV = new float[3];
    private boolean accOk = false, gyroOk = false;
    private long lastUi = 0;

    private Btn accNote, gyroNote, sumNote;

    public SensorScreen(RootView app) {
        super(app, "传感器诊断", "看看这台表到底有什么");
        sm = (SensorManager) app.getContext().getSystemService(Context.SENSOR_SERVICE);
    }

    @Override
    protected void build() {
        accNote = note("加速度计：等待数据…");
        gyroNote = note("陀螺仪：等待数据…");
        sumNote = note("");

        add("姿态来源", AppIcons.GYRO, null).value(Tilt.describe(app.getContext()));

        List<Sensor> all = collect();
        int n = all.size();
        note("系统共上报 " + n + " 个传感器。右侧是类型号：1 加速度计、2 磁力计、"
                + "4 陀螺仪、11 旋转矢量、15 游戏旋转矢量。");

        for (Sensor s : all) {
            String nm = s.getName();
            if (nm == null || nm.trim().length() == 0) nm = plainName(s.getType());
            add(nm, 0, null).value(typeName(s.getType()));
        }

        note("判断方法：慢慢转动手腕，加速度计读数应该平滑变化，陀螺仪读数应该出现角速度。"
                + "如果陀螺仪有读数、清单里却没有 11 或 15，就是系统没做姿态融合，"
                + "本 App 会自动改用积分；如果连 4 都没有，那这台表只能靠重力感应。");
    }

    /**
     * 取全部传感器。个别 ROM 的 TYPE_ALL 会漏报，这时按标准类型逐个问一遍，
     * 免得诊断页显示"0 个传感器"反而误导人。
     */
    private List<Sensor> collect() {
        List<Sensor> out = new java.util.ArrayList<>();
        if (sm == null) return out;
        try {
            List<Sensor> all = sm.getSensorList(Sensor.TYPE_ALL);
            if (all != null) {
                for (Sensor s : all) {
                    if (s != null) out.add(s);
                }
            }
        } catch (Throwable ignored) {
        }
        if (!out.isEmpty()) return out;

        int[] types = {Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_MAGNETIC_FIELD,
                Sensor.TYPE_GYROSCOPE, Sensor.TYPE_LIGHT, Sensor.TYPE_PRESSURE,
                Sensor.TYPE_PROXIMITY, Sensor.TYPE_GRAVITY,
                Sensor.TYPE_LINEAR_ACCELERATION, Sensor.TYPE_ROTATION_VECTOR,
                Sensor.TYPE_AMBIENT_TEMPERATURE, Sensor.TYPE_GAME_ROTATION_VECTOR,
                Sensor.TYPE_SIGNIFICANT_MOTION, Sensor.TYPE_STEP_COUNTER,
                Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR, Sensor.TYPE_HEART_RATE};
        try {
            for (int t : types) {
                Sensor s = sm.getDefaultSensor(t);
                if (s != null && !out.contains(s)) out.add(s);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    @Override
    public void onShow() {
        super.onShow();
        if (sm != null) {
            Sensor a = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            Sensor g = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
            if (a != null) sm.registerListener(this, a, SensorManager.SENSOR_DELAY_GAME);
            if (g != null) sm.registerListener(this, g, SensorManager.SENSOR_DELAY_GAME);
        }
        lastUi = 0;
    }

    @Override
    public void onHide() {
        if (sm != null) sm.unregisterListener(this);
        accNote = gyroNote = sumNote = null;
    }

    @Override
    public boolean animating() {
        return true;   // 实时读数要一直刷
    }

    @Override
    public void update() {
        super.update();
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastUi < 180) return;
        lastUi = now;
        refresh();
    }

    private void refresh() {
        if (accNote == null) return;
        setNote(accNote, accOk
                ? "加速度计 " + f(accV[0]) + "  " + f(accV[1]) + "  " + f(accV[2])
                + "   合 " + one(mag(accV))
                : "加速度计：没有数据");
        setNote(gyroNote, gyroOk
                ? "陀螺仪 " + f(gyroV[0] * 57.2958f) + "  " + f(gyroV[1] * 57.2958f)
                + "  " + f(gyroV[2] * 57.2958f)
                + "   " + one(mag(gyroV) * 57.2958f) + " 度/秒"
                : "陀螺仪：没有数据（系统未上报）");
        String src = Tilt.describe(app.getContext());
        setNote(sumNote, "当前会走：" + src
                + (src.equals("旋转矢量") ? "，完整支持" : "，属于回退方案"));
    }

    private void setNote(Btn b, String text) {
        if (text.equals(b.text)) return;
        b.text = text;
        b.noteLines = null;   // 强制下一帧重新折行
    }

    private static String f(float v) {
        return String.format(java.util.Locale.US, "%+.1f", v);
    }

    private static String one(float v) {
        return String.format(java.util.Locale.US, "%.1f", v);
    }

    private static float mag(float[] v) {
        return (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
    }

    /** 厂商没填名字时的兜底显示，比"未命名"有用。 */
    private static String plainName(int type) {
        switch (type) {
            case Sensor.TYPE_ACCELEROMETER:
                return "加速度计";
            case Sensor.TYPE_MAGNETIC_FIELD:
                return "磁场";
            case Sensor.TYPE_GYROSCOPE:
                return "陀螺仪";
            case Sensor.TYPE_ROTATION_VECTOR:
                return "旋转矢量";
            case Sensor.TYPE_GAME_ROTATION_VECTOR:
                return "游戏旋转矢量";
            case Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR:
                return "地磁旋转矢量";
            case Sensor.TYPE_GRAVITY:
                return "重力";
            case Sensor.TYPE_LINEAR_ACCELERATION:
                return "线性加速度";
            case Sensor.TYPE_STEP_COUNTER:
                return "计步器";
            case Sensor.TYPE_HEART_RATE:
                return "心率";
            case Sensor.TYPE_LIGHT:
                return "光线";
            case Sensor.TYPE_PROXIMITY:
                return "距离";
            case Sensor.TYPE_PRESSURE:
                return "气压";
            default:
                return "未命名传感器";
        }
    }

    private static String typeName(int type) {
        switch (type) {
            case Sensor.TYPE_ACCELEROMETER:
                return "#1 加速度";
            case Sensor.TYPE_MAGNETIC_FIELD:
                return "#2 磁场";
            case Sensor.TYPE_ORIENTATION:
                return "#3 方向旧";
            case Sensor.TYPE_GYROSCOPE:
                return "#4 陀螺仪";
            case Sensor.TYPE_LIGHT:
                return "#5 光感";
            case Sensor.TYPE_PRESSURE:
                return "#6 气压";
            case Sensor.TYPE_PROXIMITY:
                return "#8 距离";
            case Sensor.TYPE_GRAVITY:
                return "#9 重力";
            case Sensor.TYPE_LINEAR_ACCELERATION:
                return "#10 线性加速";
            case Sensor.TYPE_ROTATION_VECTOR:
                return "#11 旋转矢量";
            case Sensor.TYPE_AMBIENT_TEMPERATURE:
                return "#13 温度";
            case Sensor.TYPE_GAME_ROTATION_VECTOR:
                return "#15 游戏矢量";
            case Sensor.TYPE_SIGNIFICANT_MOTION:
                return "#17 显著运动";
            case Sensor.TYPE_STEP_COUNTER:
                return "#19 计步";
            case Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR:
                return "#20 地磁矢量";
            case Sensor.TYPE_HEART_RATE:
                return "#21 心率";
            default:
                return "#" + type;
        }
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        if (e == null || e.sensor == null) return;
        int type = e.sensor.getType();
        if (type == Sensor.TYPE_ACCELEROMETER) {
            if (e.values.length < 3) return;
            accV[0] = e.values[0];
            accV[1] = e.values[1];
            accV[2] = e.values[2];
            accOk = true;
        } else if (type == Sensor.TYPE_GYROSCOPE) {
            if (e.values.length < 3) return;
            gyroV[0] = e.values[0];
            gyroV[1] = e.values[1];
            gyroV[2] = e.values[2];
            gyroOk = true;
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }
}
