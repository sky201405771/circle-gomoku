package com.circle.gomoku;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/**
 * 音乐的前台服务：通知栏控制、耳机按键（MediaSession）、拔出耳机暂停。
 *
 * <p>播放状态本身在 {@link Music} 里，服务只负责"让系统知道我们在放歌"，
 * 这样界面销毁、应用退到后台，声音也不会断。</p>
 */
public class MusicService extends Service {

    static final String CHANNEL = "music";
    static final int NOTIF_ID = 0x901;
    static final String ACTION = "com.circle.gomoku.MUSIC";
    static final String A_TOGGLE = "toggle";
    static final String A_NEXT = "next";
    static final String A_PREV = "prev";
    static final String A_STOP = "stop";

    private static MusicService inst;

    private MediaSession session;
    private final Handler tick = new Handler(Looper.getMainLooper());
    private boolean noisyOn = false;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (inst == null) return;
            update();
            if (Music.playing()) tick.postDelayed(this, 2000);
        }
    };

    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction())
                    && Music.playing()) {
                Music.toggle(context);
            }
        }
    };

    // ---------------- 启动 / 停止 ----------------

    public static void start(Context c) {
        if (c == null) return;
        try {
            Intent i = new Intent(c, MusicService.class);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Throwable ignored) {
        }
    }

    public static void stop(Context c) {
        if (c == null) return;
        try {
            c.stopService(new Intent(c, MusicService.class));
        } catch (Throwable ignored) {
        }
    }

    /** 状态变了：如果服务在跑就重画通知。 */
    public static void refresh() {
        MusicService s = inst;
        if (s != null) s.update();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        inst = this;
        createChannel();
        setupSession();
        update();
        try {
            IntentFilter f = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(noisy, f, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(noisy, f);
            }
            noisyOn = true;
        } catch (Throwable ignored) {
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent == null ? null : intent.getAction();
        if (A_TOGGLE.equals(a)) Music.toggle(this);
        else if (A_NEXT.equals(a)) Music.next(this);
        else if (A_PREV.equals(a)) Music.prev(this);
        else if (A_STOP.equals(a)) {
            Music.stop();
            stopSelf();
            return START_NOT_STICKY;
        }
        update();
        if (Music.playing() || Music.preparing()) {
            tick.removeCallbacks(ticker);
            tick.postDelayed(ticker, 1000);
        } else {
            tick.removeCallbacks(ticker);
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        inst = null;
        tick.removeCallbacksAndMessages(null);
        if (noisyOn) {
            try {
                unregisterReceiver(noisy);
            } catch (Throwable ignored) {
            }
            noisyOn = false;
        }
        try {
            if (session != null) {
                session.setActive(false);
                session.release();
            }
        } catch (Throwable ignored) {
        }
        session = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // ---------------- MediaSession ----------------

    private void setupSession() {
        try {
            session = new MediaSession(this, "棋丸音乐");
            session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS
                    | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
            session.setCallback(new MediaSession.Callback() {
                @Override
                public void onPlay() {
                    if (!Music.playing()) Music.toggle(MusicService.this);
                }

                @Override
                public void onPause() {
                    if (Music.playing()) Music.toggle(MusicService.this);
                }

                @Override
                public void onSkipToNext() {
                    Music.next(MusicService.this);
                }

                @Override
                public void onSkipToPrevious() {
                    Music.prev(MusicService.this);
                }

                @Override
                public void onSeekTo(long pos) {
                    Music.seekTo((int) pos);
                }

                @Override
                public void onStop() {
                    Music.stop();
                    stopSelf();
                }
            });
            session.setActive(true);
        } catch (Throwable ignored) {
        }
    }

    // ---------------- 通知 ----------------

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;
            NotificationChannel ch = new NotificationChannel(CHANNEL, "音乐播放",
                    NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("后台播放控制");
            ch.setShowBadge(false);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            ch.setSound(null, null);
            ch.enableVibration(false);
            nm.createNotificationChannel(ch);
        } catch (Throwable ignored) {
        }
    }

    private PendingIntent openApp() {
        Intent i = new Intent(this, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int f = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
        return PendingIntent.getActivity(this, 0, i, f | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private PendingIntent act(String a, int code) {
        Intent i = new Intent(this, MusicService.class).setAction(a);
        int f = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
        return PendingIntent.getService(this, code, i, f | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private void update() {
        Music.Track t = Music.current();
        String title = t == null ? "棋丸音乐" : t.title;
        String sub = t == null ? "还没有播放" : t.sub();
        if (Music.error() != null) sub = Music.error();

        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(title)
                .setContentText(sub)
                .setContentIntent(openApp())
                .setOngoing(Music.playing())
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(new Notification.Action.Builder(
                        android.R.drawable.ic_media_previous, "上一首", act(A_PREV, 1)).build())
                .addAction(new Notification.Action.Builder(
                        Music.playing() ? android.R.drawable.ic_media_pause
                                : android.R.drawable.ic_media_play,
                        Music.playing() ? "暂停" : "播放", act(A_TOGGLE, 2)).build())
                .addAction(new Notification.Action.Builder(
                        android.R.drawable.ic_media_next, "下一首", act(A_NEXT, 3)).build())
                .addAction(new Notification.Action.Builder(
                        android.R.drawable.ic_menu_close_clear_cancel, "关闭", act(A_STOP, 4)).build());

        android.graphics.Bitmap cover = t == null ? null : Music.art(t.path);
        if (cover != null) b.setLargeIcon(cover);

        if (Music.sleepActive()) b.setSubText("定时 " + Music.sleepLeftMin() + " 分钟");

        int dur = Music.duration();
        if (dur > 0) {
            b.setProgress(dur, Math.min(dur, Music.position()), false);
        }

        if (Build.VERSION.SDK_INT >= 21 && session != null) {
            Notification.MediaStyle st = new Notification.MediaStyle()
                    .setMediaSession(session.getSessionToken())
                    .setShowActionsInCompactView(0, 1, 2);
            b.setStyle(st);
        }

        Notification n = b.build();
        try {
            startForeground(NOTIF_ID, n);
        } catch (Throwable ignored) {
        }
        if (session != null) {
            try {
                PlaybackState.Builder sb = new PlaybackState.Builder()
                        .setActions(PlaybackState.ACTION_PLAY
                                | PlaybackState.ACTION_PAUSE
                                | PlaybackState.ACTION_PLAY_PAUSE
                                | PlaybackState.ACTION_SKIP_TO_NEXT
                                | PlaybackState.ACTION_SKIP_TO_PREVIOUS
                                | PlaybackState.ACTION_SEEK_TO)
                        .setState(Music.playing() ? PlaybackState.STATE_PLAYING
                                        : PlaybackState.STATE_PAUSED,
                                Music.position(), Music.playing() ? 1f : 0f);
                session.setPlaybackState(sb.build());
            } catch (Throwable ignored) {
            }
        }
    }
}
