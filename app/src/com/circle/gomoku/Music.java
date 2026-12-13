package com.circle.gomoku;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.AudioManager;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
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

    /** 排序档位：0 标题 1 艺术家 2 时长。 */
    public static final String[] SORT_T = {"标题", "艺术家", "时长"};
    /** 倍速档位。 */
    public static final float[] SPEEDS = {0.75f, 1f, 1.25f, 1.5f};
    public static final String[] SPEED_T = {"0.75×", "1.0×", "1.25×", "1.5×"};

    private static final ArrayList<Track> all = new ArrayList<>();
    private static final ArrayList<Listener> listeners = new ArrayList<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** 收藏的曲目路径（按收藏顺序），与曲库分开存，重新扫描不会丢。 */
    private static final LinkedHashSet<String> favs = new LinkedHashSet<>();
    /** 最近播放（最新在前，最多 30 条）。 */
    private static final ArrayList<String> recents = new ArrayList<>();
    private static final int RECENT_MAX = 30;

    private static MediaPlayer mp;
    private static int index = -1;
    private static int mode = REPEAT_ALL;
    private static boolean playing = false;
    private static boolean preparing = false;
    private static String error = null;
    private static String scannedAt = null;
    private static AudioManager audio;
    private static Context ctx;

    // ---- 播放偏好 / 会话 ----
    private static int sort = 0;
    private static int speedIdx = 1;
    /** 待跳转位置：新起一首时在 onPrepared 里 seek 过去（继续上次播放用）。 */
    private static int pendingSeek = 0;
    private static String lastPath = "";
    private static int lastPos = 0;
    private static boolean loaded = false;

    // ---- 睡眠定时 ----
    private static long sleepUntil = 0;
    private static boolean sleepNotice = false;

    // ---- 封面 ----
    private static final HashMap<String, Bitmap> artCache = new HashMap<>();
    private static final HashMap<String, Integer> colorCache = new HashMap<>();
    private static final HashSet<String> artLoading = new HashSet<>();
    private static final HashSet<String> artMissing = new HashSet<>();
    private static final int ART_KEEP = 4;
    private static final int ART_MAX_SIDE = 512;

    /** 启动时读一次偏好。重复调用无副作用。 */
    public static void init(Context c) {
        if (c != null) ctx = c.getApplicationContext() == null ? c : c.getApplicationContext();
        if (loaded) return;
        loaded = true;
        if (c != null) Store.initIfNeeded(c);
        String fav = Store.getStr("musicFav", "");
        if (fav.length() > 0) {
            for (String s : fav.split("\n")) {
                if (s.trim().length() > 0) favs.add(s);
            }
        }
        String rec = Store.getStr("musicRecent", "");
        if (rec.length() > 0) {
            for (String s : rec.split("\n")) {
                if (s.trim().length() > 0 && recents.size() < RECENT_MAX) recents.add(s);
            }
        }
        sort = Math.max(0, Math.min(SORT_T.length - 1, Store.getInt("musicSort", 0)));
        speedIdx = Math.max(0, Math.min(SPEEDS.length - 1, Store.getInt("musicSpeedIdx", 1)));
        lastPath = Store.getStr("musicLast", "");
        lastPos = Store.getInt("musicLastPos", 0);
    }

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

    /** 播放进度文本：0 就是 0:00，不能显示成 "--:--"（那是"未知时长"）。 */
    public static String posText(long ms) {
        long s = Math.max(0, ms) / 1000;
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    // ---------------- 收藏 / 最近播放 ----------------

    public static boolean isFav(String path) {
        return path != null && favs.contains(path);
    }

    /** 切换收藏，返回切换后的状态。 */
    public static boolean toggleFav(String path) {
        if (path == null || path.length() == 0) return false;
        boolean now;
        if (favs.contains(path)) {
            favs.remove(path);
            now = false;
        } else {
            favs.add(path);
            now = true;
        }
        Store.setStr("musicFav", join(favs));
        notifyAll_();
        return now;
    }

    public static int favCount() {
        return favs.size();
    }

    public static int recentCount() {
        return recents.size();
    }

    /** 收藏在曲库里的下标（按收藏顺序）。没在曲库里的文件会被跳过。 */
    public static int[] favIdx() {
        ArrayList<Integer> out = new ArrayList<>();
        for (String p : favs) {
            int i = indexOfPath(p);
            if (i >= 0) out.add(i);
        }
        return toIntArray(out);
    }

    /** 最近播放在曲库里的下标（最新在前）。 */
    public static int[] recentIdx() {
        ArrayList<Integer> out = new ArrayList<>();
        for (String p : recents) {
            int i = indexOfPath(p);
            if (i >= 0) out.add(i);
        }
        return toIntArray(out);
    }

    public static int indexOfPath(String path) {
        if (path == null) return -1;
        for (int i = 0; i < all.size(); i++) {
            if (path.equals(all.get(i).path)) return i;
        }
        return -1;
    }

    private static void markRecent(String path) {
        if (path == null) return;
        recents.remove(path);
        recents.add(0, path);
        while (recents.size() > RECENT_MAX) recents.remove(recents.size() - 1);
        Store.setStr("musicRecent", join(recents));
    }

    private static String join(java.util.Collection<String> list) {
        StringBuilder sb = new StringBuilder();
        for (String s : list) {
            if (s == null || s.length() == 0) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(s);
        }
        return sb.toString();
    }

    private static int[] toIntArray(ArrayList<Integer> src) {
        int[] r = new int[src.size()];
        for (int i = 0; i < r.length; i++) r[i] = src.get(i);
        return r;
    }

    // ---------------- 排序 ----------------

    public static int sortMode() {
        return sort;
    }

    public static String sortName() {
        return SORT_T[sort];
    }

    public static void setSort(int s) {
        sort = Math.max(0, Math.min(SORT_T.length - 1, s));
        Store.setInt("musicSort", sort);
        applySort();
    }

    public static void cycleSort() {
        sort = (sort + 1) % SORT_T.length;
        Store.setInt("musicSort", sort);
        applySort();
    }

    /** 按当前档位重排曲库，并保持"正在播放"还是同一首。 */
    public static void applySort() {
        sortInPlace();
        notifyAll_();
    }

    private static void sortInPlace() {
        Track cur = current();
        final String keep = cur == null ? null : cur.path;
        Comparator<Track> cmp;
        if (sort == 1) {
            cmp = (a, b) -> {
                int r = safe(a.artist).compareToIgnoreCase(safe(b.artist));
                return r != 0 ? r : safe(a.title).compareToIgnoreCase(safe(b.title));
            };
        } else if (sort == 2) {
            cmp = (a, b) -> Long.compare(a.duration, b.duration);
        } else {
            cmp = (a, b) -> safe(a.title).compareToIgnoreCase(safe(b.title));
        }
        try {
            Collections.sort(all, cmp);
        } catch (Throwable ignored) {
        }
        index = keep == null ? -1 : indexOfPath(keep);
    }

    /** 下一首会播哪一首；随机模式返回 -1（预告不了）。 */
    public static int nextIndex() {
        if (all.isEmpty()) return -1;
        if (mode == SHUFFLE) return -1;
        int n = index + 1;
        if (n >= all.size()) n = 0;
        return n;
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    // ---------------- 倍速 ----------------

    public static int speedIndex() {
        return speedIdx;
    }

    public static String speedName() {
        return SPEED_T[speedIdx];
    }

    public static float speed() {
        return SPEEDS[speedIdx];
    }

    public static void setSpeedIndex(int i) {
        speedIdx = Math.max(0, Math.min(SPEEDS.length - 1, i));
        Store.setInt("musicSpeedIdx", speedIdx);
        applySpeed();
    }

    public static void cycleSpeed() {
        speedIdx = (speedIdx + 1) % SPEEDS.length;
        Store.setInt("musicSpeedIdx", speedIdx);
        applySpeed();
        notifyAll_();
    }

    private static void applySpeed() {
        if (mp == null) return;
        try {
            android.media.PlaybackParams pp = mp.getPlaybackParams();
            pp.setSpeed(SPEEDS[speedIdx]);
            mp.setPlaybackParams(pp);
        } catch (Throwable ignored) {
        }
    }

    // ---------------- 音量 ----------------

    public static int volumePct() {
        try {
            AudioManager am = am();
            if (am == null) return 0;
            int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            if (max <= 0) return 0;
            return Math.round(am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / max);
        } catch (Throwable t) {
            return 0;
        }
    }

    public static void setVolumePct(int pct) {
        try {
            AudioManager am = am();
            if (am == null) return;
            int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int v = Math.round(Math.max(0, Math.min(100, pct)) * max / 100f);
            am.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0);
        } catch (Throwable ignored) {
        }
    }

    private static AudioManager am() {
        if (audio == null && ctx != null) {
            audio = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        }
        return audio;
    }

    // ---------------- 睡眠定时 ----------------

    public static boolean sleepActive() {
        return sleepUntil > 0;
    }

    /** 剩余分钟（向上取整）；未开启返回 0。 */
    public static int sleepLeftMin() {
        if (sleepUntil <= 0) return 0;
        long left = sleepUntil - SystemClock.uptimeMillis();
        if (left <= 0) return 0;
        return (int) Math.max(1, Math.ceil(left / 60000.0));
    }

    /** "关闭" 或 "还剩 12 分钟"。 */
    public static String sleepText() {
        int m = sleepLeftMin();
        return m <= 0 ? "关闭" : "还剩 " + m + " 分钟";
    }

    public static void setSleep(int minutes) {
        MAIN.removeCallbacks(sleepTick);
        if (minutes <= 0) {
            sleepUntil = 0;
        } else {
            sleepUntil = SystemClock.uptimeMillis() + minutes * 60000L;
            MAIN.postDelayed(sleepTick, 1000);
        }
        notifyAll_();
    }

    /** 点一下在 关 / 15 / 30 / 45 / 60 之间轮换，返回新的分钟数。 */
    public static int cycleSleep() {
        int cur = sleepLeftMin();
        int[] steps = {0, 15, 30, 45, 60};
        int next = 0;
        for (int i = 0; i < steps.length; i++) {
            if (cur < steps[i]) {
                next = steps[i];
                break;
            }
        }
        if (cur >= 60) next = 0;
        setSleep(next);
        return next;
    }

    /** 取走一次"定时结束"提示（只提示一次）。 */
    public static boolean takeSleepNotice() {
        if (!sleepNotice) return false;
        sleepNotice = false;
        return true;
    }

    private static final Runnable sleepTick = new Runnable() {
        @Override
        public void run() {
            if (sleepUntil <= 0) return;
            if (SystemClock.uptimeMillis() < sleepUntil) {
                MAIN.postDelayed(this, 1000);
                return;
            }
            sleepUntil = 0;
            if (mp != null && playing) {
                try {
                    mp.pause();
                } catch (Throwable ignored) {
                }
                playing = false;
            }
            sleepNotice = true;
            saveSession();
            notifyAll_();
        }
    };

    // ---------------- 上次播放 ----------------

    public static boolean hasSession() {
        return lastPath != null && lastPath.length() > 0;
    }

    public static String sessionPath() {
        return lastPath;
    }

    public static int sessionPos() {
        return lastPos;
    }

    public static String sessionTitle() {
        int i = indexOfPath(lastPath);
        if (i >= 0) return all.get(i).title;
        int cut = lastPath.lastIndexOf('/');
        String name = cut >= 0 ? lastPath.substring(cut + 1) : lastPath;
        return FileUtil.baseName(name);
    }

    /** 继续上次：曲目在库里就从上次的位置接着放。 */
    public static void resumeSession(final Context c) {
        int i = indexOfPath(lastPath);
        if (i < 0) return;
        playAt(c, i, lastPos);
    }

    private static void saveSession() {
        Track t = current();
        if (t == null) return;
        lastPath = t.path;
        int p = position();
        lastPos = p > 0 ? p : lastPos;
        Store.setStr("musicLast", lastPath);
        Store.setInt("musicLastPos", lastPos);
    }

    // ---------------- 封面 ----------------

    /** 内嵌封面（按需后台解码）。第一次调用返回 null，解码完会通知界面重画。 */
    public static Bitmap art(final String path) {
        if (path == null || path.length() == 0) return null;
        synchronized (artCache) {
            Bitmap b = artCache.get(path);
            if (b != null) return b;
            if (artMissing.contains(path) || artLoading.contains(path)) return null;
            artLoading.add(path);
        }
        new Thread(() -> {
            Bitmap out = null;
            MediaMetadataRetriever r = new MediaMetadataRetriever();
            try {
                r.setDataSource(path);
                byte[] pic = r.getEmbeddedPicture();
                if (pic != null && pic.length > 0) out = BitmapFactory.decodeByteArray(pic, 0, pic.length);
                if (out != null) {
                    int mx = Math.max(out.getWidth(), out.getHeight());
                    if (mx > ART_MAX_SIDE) {
                        float k = ART_MAX_SIDE / (float) mx;
                        Bitmap small = Bitmap.createScaledBitmap(out,
                                Math.max(1, Math.round(out.getWidth() * k)),
                                Math.max(1, Math.round(out.getHeight() * k)), true);
                        if (small != out) {
                            out.recycle();
                            out = small;
                        }
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                try {
                    r.release();
                } catch (Throwable ignored) {
                }
            }
            final Bitmap fin = out;
            MAIN.post(() -> {
                synchronized (artCache) {
                    artLoading.remove(path);
                    if (fin != null) {
                        if (artCache.size() >= ART_KEEP) {
                            // 只丢引用，让 GC 回收；正在绘制的那张不会立刻消失
                            artCache.clear();
                        }
                        artCache.put(path, fin);
                    } else {
                        artMissing.add(path);
                    }
                }
                notifyAll_();
            });
        }).start();
        return null;
    }

    /** 取封面主色；没有封面返回 0。 */
    public static int coverColor(String path) {
        if (path == null) return 0;
        Integer c = colorCache.get(path);
        if (c != null) return c;
        Bitmap b = art(path);
        if (b == null) return 0;
        int col = 0;
        Bitmap tiny = null;
        try {
            tiny = Bitmap.createScaledBitmap(b, 12, 12, true);
            long rr = 0, gg = 0, bb = 0, wsum = 0;
            for (int y = 0; y < 12; y++) {
                for (int x = 0; x < 12; x++) {
                    int p = tiny.getPixel(x, y);
                    int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, bl = p & 0xFF;
                    int mx = Math.max(r, Math.max(g, bl));
                    int mn = Math.min(r, Math.min(g, bl));
                    // 越鲜艳的像素权重越高，避免整张图被黑边和灰底拉成灰色
                    int w = 8 + (mx - mn);
                    rr += (long) r * w;
                    gg += (long) g * w;
                    bb += (long) bl * w;
                    wsum += w;
                }
            }
            if (wsum > 0) {
                int r = (int) (rr / wsum), g = (int) (gg / wsum), bl = (int) (bb / wsum);
                col = 0xFF000000 | (r << 16) | (g << 8) | bl;
            }
        } catch (Throwable ignored) {
        } finally {
            if (tiny != null && tiny != b) tiny.recycle();
        }
        if (col != 0) {
            if (colorCache.size() > 32) colorCache.clear();
            colorCache.put(path, col);
        }
        return col;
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
            if (sort != 0) sortInPlace();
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

    /** 从指定位置开始播（继续上次播放用）。 */
    public static void playAt(final Context c, final int i, final int startMs) {
        runMain(() -> playOnMain(c, i, startMs));
    }

    private static void playOnMain(Context c, int i) {
        playOnMain(c, i, 0);
    }

    private static void playOnMain(Context c, int i, int startMs) {
        if (i < 0 || i >= all.size()) return;
        if (ctx == null && c != null) ctx = c.getApplicationContext();
        if (index == i && mp != null && !errorPlayback()) {
            if (startMs > 0) seekTo(startMs);
            resume(c);
            return;
        }
        saveSession();  // 换歌前先记住上一首播到哪
        index = i;
        error = null;
        preparing = true;
        playing = false;
        pendingSeek = Math.max(0, startMs);
        releasePlayer();
        try {
            final Track t = all.get(i);
            markRecent(t.path);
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
                    if (pendingSeek > 0) {
                        p.seekTo(Math.min(pendingSeek, Math.max(0, p.getDuration() - 500)));
                        pendingSeek = 0;
                    }
                    p.start();
                    playing = true;
                    applySpeed();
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
                lastPos = 0;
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
                    saveSession();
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
            applySpeed();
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
                lastPos = Math.max(0, ms);
                if (current() != null) {
                    Store.setStr("musicLast", current().path);
                    Store.setInt("musicLastPos", lastPos);
                }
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
            saveSession();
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
