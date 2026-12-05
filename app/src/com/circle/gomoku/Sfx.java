package com.circle.gomoku;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 合成音效（不依赖任何音频资源）与震动。 */
public class Sfx {

    public static boolean soundOn = true;
    public static boolean vibOn = true;

    private static final int RATE = 22050;
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor();
    private static final Handler H = new Handler(Looper.getMainLooper());
    private static Vibrator vib;

    public static void init(Context c) {
        try {
            vib = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
        } catch (Throwable ignored) {
        }
    }

    /** 兜底初始化：别的入口没调用 init 时也不至于一直不震动。 */
    public static void initIfNeeded(Context c) {
        if (vib == null) init(c);
    }

    public static void tap() {
        tone(1180, 26, 0.18f);
        buzz(8);
    }

    public static void place(boolean black) {
        tone(black ? 430 : 620, 85, 0.3f);
        buzz(16);
    }

    public static void capture() {
        tone(250, 90, 0.32f);
        tone(360, 70, 0.22f, 60);
        buzz(22);
    }

    public static void win() {
        tone(523, 130, 0.24f);
        tone(659, 130, 0.24f, 110);
        tone(784, 220, 0.26f, 220);
    }

    public static void lose() {
        tone(330, 170, 0.22f);
        tone(247, 300, 0.22f, 150);
    }

    public static void slide() {
        tone(180, 40, 0.12f);
    }

    public static void tone(final double freq, final int durMs, final float vol) {
        tone(freq, durMs, vol, 0);
    }

    public static void tone(final double freq, final int durMs, final float vol, final int delayMs) {
        if (!soundOn) return;
        POOL.execute(() -> {
            if (delayMs > 0) {
                try {
                    Thread.sleep(delayMs);
                } catch (InterruptedException ignored) {
                }
            }
            playRaw(freq, durMs, vol);
        });
    }

    private static void playRaw(double freq, int durMs, float vol) {
        AudioTrack at = null;
        try {
            int n = Math.max(1, (int) (RATE * durMs / 1000.0));
            short[] buf = new short[n];
            for (int i = 0; i < n; i++) {
                double t = i / (double) RATE;
                double env = Math.min(1.0, t / 0.006) * Math.exp(-t * 14.0);
                double s = Math.sin(2 * Math.PI * freq * t) * 0.72
                        + Math.sin(2 * Math.PI * freq * 2 * t) * 0.18
                        + Math.sin(2 * Math.PI * freq * 3 * t) * 0.06;
                buf[i] = (short) (s * env * vol * Short.MAX_VALUE);
            }
            int bytes = n * 2;
            at = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setBufferSizeInBytes(Math.max(bytes, 512))
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build();
            at.write(buf, 0, n);
            at.play();
            final AudioTrack ref = at;
            at = null;
            H.postDelayed(() -> {
                try {
                    ref.stop();
                } catch (Throwable ignored) {
                }
                try {
                    ref.release();
                } catch (Throwable ignored) {
                }
            }, durMs + 160L);
        } catch (Throwable ignored) {
            if (at != null) {
                try {
                    at.release();
                } catch (Throwable ignored2) {
                }
            }
        }
    }

    public static void buzz(int ms) {
        if (!vibOn || vib == null || !vib.hasVibrator()) return;
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                vib.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vib.vibrate(ms);
            }
        } catch (Throwable ignored) {
        }
    }
}
