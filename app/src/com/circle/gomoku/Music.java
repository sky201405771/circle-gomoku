package com.circle.gomoku;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;

import java.io.File;
import java.util.ArrayList;
import java.util.Locale;

/**
 * 音乐播放的核心状态：曲库、当前曲目、MediaPlayer 与播放模式。
 *
 * <p>界面与 {@link MusicService} 共用这一份状态。所有会碰 MediaPlayer 的公开方法
 * 都切到主线程执行 —— MediaPlayer 的回调绑在创建它的 Looper 上，跨线程 reset 很容易
 * 撞上 "callbacks already attached"。</p>
 */
public class Music {

    public static class Track {
        public String path = "";
        public String title = "";
        public String artist = "";
        public String album = "";
        public long duration = 0;

        public String sub() {
            String a = artist == null || artist.length() == 0
                    || "<unknown>".equals(artist) ? "未知艺术家" : artist;
            return a + " · " + durText(duration);
        }
    }

    public interface Listener {
        void onMusicChanged();
    }

    public static final int REPEAT_ALL = 0;
    public static final int REPEAT_ONE = 1;
    public static final int SHUFFLE = 2;
    public static final String[] MODE_T = {"顺序播放", "单曲循环", "随机播放"};

    private static final ArrayList<Track> all = new ArrayList<>();
    private static final ArrayList<Listener> listeners = new ArrayList<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static MediaPlayer mp;
    private static int index = -1;
    private static int mode = REPEAT_ALL;
    private static boolean playing = false;
    private static boolean preparing = false;
    private static String error = null;
    private static String scannedAt = null;
    private static AudioManager audio;

    // ---------------- 曲库 ----------------

    public static ArrayList<Track> tracks() {
        return all;
    }

    public static int size() {
        return all.size();
    }

    public static int index() {
        return index;
    }

    public static Track current() {
        if (index < 0 || index >= all.size()) return null;
        return all.get(index);
    }

    public static boolean playing() {
        return playing;
    }

    public static boolean preparing() {
        return preparing;
    }

    public static String error() {
        return error;
    }

    public static String scannedAt() {
        return scannedAt;
    }

    public static int mode() {
        return mode;
    }

    public static void cycleMode() {
        mode = (mode + 1) % MODE_T.length;
        notifyAll_();
    }

    public static void setMode(int m) {
        mode = Math.max(0, Math.min(MODE_T.length - 1, m));
        notifyAll_();
    }

    public static void addListener(Listener l) {
        if (l != null && !listeners.contains(l)) listeners.add(l);
    }

    public static void removeListener(Listener l) {
        listeners.remove(l);
    }

    public static String durText(long ms) {
        if (ms <= 0) return "--:--";
        long s = ms / 1000;
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    private static void notifyAll_() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            MAIN.post(Music::notifyNow);
            return;
        }
        notifyNow();
    }

    private static void notifyNow() {
        // 复制一份再回调：回调里可能改监听列表
        for (Listener l : new ArrayList<>(listeners)) {
            try {
                l.onMusicChanged();
            } catch (Throwable ignored) {
            }
        }
        MusicService.refresh();
    }

    /** 扫本机音频。会阻塞，调用方放到后台线程。返回扫描到的数量。 */
    public static int scan(Context c) {
        ArrayList<Track> out = new ArrayList<>();
        Cursor cur = null;
        try {
            ContentResolver cr = c.getContentResolver();
            Uri uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
            String[] proj = {
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.DATA,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.DURATION
            };
            String sel = MediaStore.Audio.Media.IS_MUSIC + "!=0 AND "
                    + MediaStore.Audio.Media.DURATION + ">20000";
            cur = cr.query(uri, proj, sel, null,
                    MediaStore.Audio.Media.TITLE + " COLLATE NOCASE ASC");
            if (cur != null) {
                int iData = cur.getColumnIndex(MediaStore.Audio.Media.DATA);
                int iTitle = cur.getColumnIndex(MediaStore.Audio.Media.TITLE);
                int iArtist = cur.getColumnIndex(MediaStore.Audio.Media.ARTIST);
                int iAlbum = cur.getColumnIndex(MediaStore.Audio.Media.ALBUM);
                int iDur = cur.getColumnIndex(MediaStore.Audio.Media.DURATION);
                while (cur.moveToNext()) {
                    String path = iData >= 0 ? cur.getString(iData) : null;
                    if (path == null || path.length() == 0) continue;
                    File f = new File(path);
                    if (!f.isFile() || f.length() <= 0) continue;
                    Track t = new Track();
                    t.path = path;
                    t.title = iTitle >= 0 ? cur.getString(iTitle) : null;
                    if (t.title == null || t.title.trim().length() == 0) {
                        t.title = FileUtil.baseName(f.getName());
                    }
                    t.artist = iArtist >= 0 ? cur.getString(iArtist) : "";
                    t.album = iAlbum >= 0 ? cur.getString(iAlbum) : "";
                    t.duration = iDur >= 0 ? cur.getLong(iDur) : 0;
                    out.add(t);
                }
            }
        } catch (Throwable t) {
            return -1;
        } finally {
            try {
                if (cur != null) cur.close();
            } catch (Throwable ignored) {
            }
        }
        final ArrayList<Track> res = out;
        // 替换曲库必须回主线程：界面可能正在遍历 all
        MAIN.post(() -> {
            String keep = current() == null ? null : current().path;
            all.clear();
            all.addAll(res);
            index = -1;
            if (keep != null) {
                for (int i = 0; i < all.size(); i++) {
                    if (keep.equals(all.get(i).path)) {
                        index = i;
                        break;
                    }
                }
            }
            scannedAt = FileUtil.time(System.currentTimeMillis());
            notifyNow();
        });
        return out.size();
    }

    /** 把一个文件插进曲库（文件管理器点开音频时用），返回它的下标。 */
    public static int adopt(File f) {
        if (f == null || !f.isFile()) return -1;
        String p = f.getAbsolutePath();
        for (int i = 0; i < all.size(); i++) {
            if (p.equals(all.get(i).path)) return i;
        }
        Track t = new Track();
        t.path = p;
        t.title = FileUtil.baseName(f.getName());
        t.artist = "本地文件";
        t.album = f.getParentFile() == null ? "" : f.getParentFile().getName();
        t.duration = 0;
        all.add(0, t);
        for (int i = 0; i < all.size(); i++) {
            if (p.equals(all.get(i).path)) return i;
        }
        return -1;
    }

    // ---------------- 播放 ----------------

    public static void play(final Context c, final int i) {
        runMain(() -> playOnMain(c, i));
    }

    private static void playOnMain(Context c, int i) {
        if (i < 0 || i >= all.size()) return;
        if (index == i && mp != null && !errorPlayback()) {
            resume(c);
            return;
        }
        index = i;
        error = null;
        preparing = true;
        playing = false;
        releasePlayer();
        try {
            final Track t = all.get(i);
            mp = new MediaPlayer();
            mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
            try {
                mp.setWakeMode(c, android.os.PowerManager.PARTIAL_WAKE_LOCK);
            } catch (Throwable ignored) {
            }
            mp.setDataSource(t.path);
            mp.setOnPreparedListener(p -> {
                preparing = false;
                if (mp == null || mp != p) return;
                try {
                    if (t.duration <= 0) t.duration = p.getDuration();
                    p.start();
                    playing = true;
                    requestFocus(c);
                    MusicService.start(c);
                } catch (Throwable e) {
                    error = "无法开始播放";
                    playing = false;
                }
                notifyAll_();
            });
            mp.setOnCompletionListener(p -> {
                playing = false;
                onComplete(c);
                notifyAll_();
            });
            mp.setOnErrorListener((p, what, extra) -> {
                preparing = false;
                playing = false;
                error = "这个文件放不了（" + what + "）";
                notifyAll_();
                return true;
            });
            mp.prepareAsync();
            notifyAll_();
        } catch (Throwable e) {
            preparing = false;
            playing = false;
            error = "打不开：" + (e.getMessage() == null ? "格式不支持" : e.getMessage());
            releasePlayer();
            notifyAll_();
        }
    }

    private static boolean errorPlayback() {
        return error != null;
    }

    private static void onComplete(Context c) {
        if (mode == REPEAT_ONE) {
            try {
                mp.seekTo(0);
                mp.start();
                playing = true;
                return;
            } catch (Throwable ignored) {
            }
        }
        if (all.isEmpty()) return;
        int next;
        if (mode == SHUFFLE && all.size() > 1) {
            do {
                next = (int) (Math.random() * all.size());
            } while (next == index);
        } else {
            next = index + 1;
            if (next >= all.size()) {
                // 顺序播放到底就停在最后一首，不再自动回到第一首
                next = -1;
            }
        }
        if (next >= 0) playOnMain(c, next);
    }

    public static void toggle(final Context c) {
        runMain(() -> {
            if (mp == null || index < 0) {
                if (!all.isEmpty()) playOnMain(c, Math.max(0, index));
                return;
            }
            try {
                if (mp.isPlaying()) {
                    mp.pause();
                    playing = false;
                    notifyAll_();
                } else {
                    resume(c);
                }
            } catch (Throwable e) {
                playOnMain(c, index);
            }
        });
    }

    private static void resume(Context c) {
        if (mp == null) {
            if (index >= 0) playOnMain(c, index);
            return;
        }
        try {
            mp.start();
            playing = true;
            error = null;
            requestFocus(c);
            MusicService.start(c);
            notifyAll_();
        } catch (Throwable e) {
            if (index >= 0) playOnMain(c, index);
        }
    }

    public static void next(final Context c) {
        runMain(() -> {
            if (all.isEmpty()) return;
            int n = index + 1;
            if (n >= all.size()) n = 0;
            playOnMain(c, n);
        });
    }

    public static void prev(final Context c) {
        runMain(() -> {
            if (all.isEmpty()) return;
            // 播过 3 秒就当"回到本曲开头"，符合常见播放器的手感
            if (position() > 3000 && mp != null) {
                try {
                    mp.seekTo(0);
                    return;
                } catch (Throwable ignored) {
                }
            }
            int n = index - 1;
            if (n < 0) n = all.size() - 1;
            playOnMain(c, n);
        });
    }

    public static void seekTo(final int ms) {
        runMain(() -> {
            if (mp == null) return;
            try {
                mp.seekTo(Math.max(0, ms));
                notifyAll_();
            } catch (Throwable ignored) {
            }
        });
    }

    public static int position() {
        try {
            if (mp != null && (playing || preparing)) return Math.max(0, mp.getCurrentPosition());
        } catch (Throwable ignored) {
        }
        return 0;
    }

    public static int duration() {
        try {
            if (mp != null) {
                int d = mp.getDuration();
                if (d > 0) return d;
            }
        } catch (Throwable ignored) {
        }
        Track t = current();
        return t == null ? 0 : (int) t.duration;
    }

    /** 停止并释放：退出播放器 / 服务被关掉时调用。 */
    public static void stop() {
        runMain(() -> {
            releasePlayer();
            playing = false;
            preparing = false;
            notifyAll_();
        });
    }

    private static void releasePlayer() {
        try {
            if (mp != null) {
                mp.reset();
                mp.release();
            }
        } catch (Throwable ignored) {
        }
        mp = null;
    }

    // ---------------- 音频焦点 ----------------

    private static boolean resumeOnFocus = false;

    private static void requestFocus(Context c) {
        try {
            if (audio == null) audio = (AudioManager) c.getApplicationContext()
                    .getSystemService(Context.AUDIO_SERVICE);
            if (audio == null) return;
            audio.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN);
        } catch (Throwable ignored) {
        }
    }

    private static final AudioManager.OnAudioFocusChangeListener focusListener = change -> {
        switch (change) {
            case AudioManager.AUDIOFOCUS_LOSS:
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
                if (playing) {
                    resumeOnFocus = change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT;
                    try {
                        if (mp != null) mp.pause();
                    } catch (Throwable ignored) {
                    }
                    playing = false;
                    notifyAll_();
                }
                break;
            case AudioManager.AUDIOFOCUS_GAIN:
                if (resumeOnFocus && mp != null) {
                    try {
                        mp.start();
                        playing = true;
                        notifyAll_();
                    } catch (Throwable ignored) {
                    }
                }
                resumeOnFocus = false;
                break;
            default:
                break;
        }
    };

    // ---------------- 线程 ----------------

    private static void runMain(Runnable r) {
        if (Looper.myLooper() == Looper.getMainLooper()) r.run();
        else MAIN.post(r);
    }
}
