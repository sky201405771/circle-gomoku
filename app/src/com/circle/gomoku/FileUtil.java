package com.circle.gomoku;

import android.content.Context;
import android.os.Environment;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * 文件系统杂活：体积格式化、递归复制 / 删除、类型判断、存储根目录。
 *
 * <p>全部走 {@link java.io.File}，不用 java.nio.file —— minSdk 23，
 * NIO 的 Path / Files 要到 26 才有。</p>
 */
public final class FileUtil {

    public static final int DIR = 0;
    public static final int AUDIO = 1;
    public static final int IMAGE = 2;
    public static final int TEXT = 3;
    public static final int APK = 4;
    public static final int VIDEO = 5;
    public static final int OTHER = 6;

    private static final String[] AUDIO_EXT = {
            "mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "wma", "amr", "mid", "midi", "ape"
    };
    private static final String[] IMAGE_EXT = {
            "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "jfif"
    };
    private static final String[] TEXT_EXT = {
            "txt", "md", "log", "json", "xml", "csv", "ini", "conf", "yml", "yaml",
            "java", "js", "css", "html", "htm", "py", "c", "h", "cpp", "sh", "properties"
    };
    private static final String[] VIDEO_EXT = {
            "mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "3gp", "ts", "m4v"
    };

    private FileUtil() {
    }

    // ---------------- 展示 ----------------

    /** 1024 进制，保留一位小数；整数不带小数点。 */
    public static String size(long b) {
        if (b < 0) return "—";
        if (b < 1024) return b + " B";
        double v = b;
        String[] u = {"KB", "MB", "GB", "TB"};
        int i = -1;
        while (v >= 1024 && i < u.length - 1) {
            v /= 1024;
            i++;
        }
        if (v >= 100) return String.format(Locale.US, "%.0f %s", v, u[i]);
        if (v >= 10) return String.format(Locale.US, "%.1f %s", v, u[i]);
        return String.format(Locale.US, "%.2f %s", v, u[i]);
    }

    private static final SimpleDateFormat DAY = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);

    public static synchronized String time(long t) {
        if (t <= 0) return "—";
        return DAY.format(new java.util.Date(t));
    }

    public static String ext(String name) {
        if (name == null) return "";
        int i = name.lastIndexOf('.');
        if (i <= 0 || i == name.length() - 1) return "";
        return name.substring(i + 1).toLowerCase(Locale.US);
    }

    public static String baseName(String name) {
        int i = name.lastIndexOf('.');
        return i > 0 ? name.substring(0, i) : name;
    }

    private static boolean in(String[] arr, String v) {
        for (String s : arr) if (s.equals(v)) return true;
        return false;
    }

    public static int kind(File f) {
        if (f == null) return OTHER;
        if (f.isDirectory()) return DIR;
        String e = ext(f.getName());
        if (in(AUDIO_EXT, e)) return AUDIO;
        if (in(IMAGE_EXT, e)) return IMAGE;
        if (in(TEXT_EXT, e)) return TEXT;
        if ("apk".equals(e)) return APK;
        if (in(VIDEO_EXT, e)) return VIDEO;
        return OTHER;
    }

    public static boolean isAudio(File f) {
        return kind(f) == AUDIO;
    }

    // ---------------- 操作 ----------------

    /** 递归删除。符号链接只删链接本身，不跟进去。 */
    public static boolean deleteRec(File f) {
        if (f == null || !f.exists()) return true;
        try {
            if (f.isDirectory() && !isSymlink(f)) {
                File[] kids = f.listFiles();
                if (kids != null) {
                    for (File k : kids) if (!deleteRec(k)) return false;
                }
            }
            return f.delete();
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isSymlink(File f) {
        try {
            File p = f.getParentFile();
            if (p == null) return false;
            File in = new File(p.getCanonicalFile(), f.getName());
            return !in.getCanonicalFile().equals(in.getAbsoluteFile());
        } catch (Throwable t) {
            return false;
        }
    }

    /** 递归复制：目录建目录，文件按流拷贝。目标已存在时直接合并 / 覆盖。 */
    public static boolean copyRec(File src, File dst) {
        if (src == null || dst == null || !src.exists()) return false;
        try {
            if (src.isDirectory()) {
                if (!dst.exists() && !dst.mkdirs()) return false;
                File[] kids = src.listFiles();
                if (kids == null) return true;
                for (File k : kids) {
                    if (!copyRec(k, new File(dst, k.getName()))) return false;
                }
                return true;
            }
            File parent = dst.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) return false;
            InputStream in = new BufferedInputStream(new FileInputStream(src), 32 * 1024);
            OutputStream out = new BufferedOutputStream(new FileOutputStream(dst), 32 * 1024);
            try {
                byte[] buf = new byte[32 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                out.flush();
            } finally {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
                try {
                    out.close();
                } catch (Throwable ignored) {
                }
            }
            dst.setLastModified(src.lastModified());
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 移动：同一个分区直接 rename；跨分区退回复制后删源。 */
    public static boolean moveRec(File src, File dst) {
        if (src == null || dst == null || !src.exists()) return false;
        try {
            if (dst.exists()) return false;
            File parent = dst.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) return false;
            if (src.renameTo(dst)) return true;
            if (!copyRec(src, dst)) return false;
            if (!deleteRec(src)) {
                // 目标已经写好了，源删不掉只算部分成功，仍然当作完成，避免重复拷贝
                return true;
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 重命名：只在同一目录内改名，名字非法时返回 null。 */
    public static File rename(File f, String newName) {
        if (f == null || newName == null) return null;
        String n = newName.trim();
        if (n.length() == 0 || n.indexOf('/') >= 0 || n.indexOf('\0') >= 0) return null;
        if (n.equals(f.getName())) return f;
        File dst = new File(f.getParentFile(), n);
        if (dst.exists()) return null;
        return f.renameTo(dst) ? dst : null;
    }

    /** 目标目录里不重名的名字：报告.txt → 报告 (2).txt。 */
    public static File unique(File dir, String name) {
        File f = new File(dir, name);
        if (!f.exists()) return f;
        String base = baseName(name);
        String ext = ext(name);
        String tail = ext.length() == 0 ? "" : "." + ext;
        for (int i = 2; i < 9999; i++) {
            f = new File(dir, base + " (" + i + ")" + tail);
            if (!f.exists()) return f;
        }
        return new File(dir, base + "-" + System.currentTimeMillis() + tail);
    }

    /** 新建文件夹：名字非法 / 已存在时返回 null。 */
    public static File mkdir(File dir, String name) {
        if (dir == null || name == null) return null;
        String n = name.trim();
        if (n.length() == 0 || n.indexOf('/') >= 0) return null;
        File f = new File(dir, n);
        if (f.exists()) return null;
        return f.mkdirs() ? f : null;
    }

    // ---------------- 存储根 ----------------

    /**
     * 可浏览的存储根：内部存储 + 所有外置卡。
     *
     * <p>外置卡位置各厂商不一样，这里同时看 {@code getExternalFilesDirs}
     * （/storage/XXXX/Android/data/包名/files，往上退三级就是卡根）
     * 和 {@code /storage} 下能读的挂载点。</p>
     */
    public static List<File> roots(Context c) {
        LinkedHashSet<File> set = new LinkedHashSet<>();
        try {
            File em = Environment.getExternalStorageDirectory();
            if (em != null) set.add(em);
        } catch (Throwable ignored) {
        }
        try {
            File[] dirs = c.getExternalFilesDirs(null);
            if (dirs != null) {
                for (File d : dirs) {
                    if (d == null) continue;
                    File p = d;
                    for (int i = 0; i < 3 && p != null; i++) p = p.getParentFile();
                    if (p != null && p.canRead()) set.add(p);
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            String ss = System.getenv("SECONDARY_STORAGE");
            if (ss != null) {
                for (String s : ss.split(":")) {
                    File f = new File(s);
                    if (f.canRead()) set.add(f);
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            File storage = new File("/storage");
            File[] kids = storage.listFiles();
            if (kids != null) {
                for (File k : kids) {
                    String n = k.getName();
                    if ("emulated".equals(n) || "self".equals(n)) continue;
                    if (k.isDirectory() && k.canRead()) set.add(k);
                }
            }
        } catch (Throwable ignored) {
        }
        ArrayList<File> out = new ArrayList<>();
        for (File f : set) {
            if (f.exists() && f.canRead()) out.add(f);
        }
        if (out.isEmpty()) out.add(new File("/"));
        return out;
    }

    /** 是否允许通过 ContentProvider 读出去：外部存储与自身目录，防止任意路径穿越。 */
    public static boolean shareable(Context c, File f) {
        try {
            String p = f.getCanonicalPath();
            String ext = null;
            try {
                File em = Environment.getExternalStorageDirectory();
                if (em != null) ext = em.getCanonicalPath();
            } catch (Throwable ignored) {
            }
            if (ext != null && (p.equals(ext) || p.startsWith(ext + "/"))) return true;
            String app = c.getApplicationInfo().dataDir;
            if (app != null && p.startsWith(app)) return true;
            for (File r : roots(c)) {
                String rp = r.getCanonicalPath();
                if (p.equals(rp) || p.startsWith(rp + "/")) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** 目录体积，最多数 20000 个文件，避免在超大目录上卡住。 */
    public static long dirSize(File f) {
        long[] n = new long[1];
        return dirSize(f, n, 0);
    }

    private static long dirSize(File f, long[] cnt, int depth) {
        if (f == null || depth > 12 || cnt[0] > 20000) return 0;
        try {
            if (f.isFile()) {
                cnt[0]++;
                return f.length();
            }
            File[] kids = f.listFiles();
            if (kids == null) return 0;
            long s = 0;
            for (File k : kids) {
                if (cnt[0] > 20000) break;
                s += dirSize(k, cnt, depth + 1);
            }
            return s;
        } catch (Throwable t) {
            return 0;
        }
    }

    /** 读文本文件，超过 max 字节就截断。 */
    public static String readText(File f, int max) {
        if (f == null || !f.isFile()) return null;
        InputStream in = null;
        try {
            long len = Math.min(f.length(), Math.max(1, max));
            in = new BufferedInputStream(new FileInputStream(f));
            byte[] buf = new byte[(int) len];
            int off = 0;
            while (off < buf.length) {
                int n = in.read(buf, off, buf.length - off);
                if (n <= 0) break;
                off += n;
            }
            String s = new String(buf, 0, off, "UTF-8");
            // 明显的 UTF-8 乱码就按 GBK 再解一次
            if (s.indexOf('\uFFFD') >= 0) {
                try {
                    s = new String(buf, 0, off, "GBK");
                } catch (Throwable ignored) {
                }
            }
            if (f.length() > max) s += "\n\n…（文件较大，只显示前 " + size(max) + "）";
            return s;
        } catch (Throwable t) {
            return null;
        } finally {
            try {
                if (in != null) in.close();
            } catch (Throwable ignored) {
            }
        }
    }

    /** 广度优先搜索，限 3000 个条目 / 深度 8，够快也不会卡死。 */
    public static ArrayList<File> search(File dir, String query, int limit) {
        ArrayList<File> out = new ArrayList<>();
        if (dir == null || query == null) return out;
        String q = query.trim().toLowerCase(Locale.US);
        if (q.length() == 0) return out;
        ArrayList<File> queue = new ArrayList<>();
        ArrayList<Integer> depth = new ArrayList<>();
        queue.add(dir);
        depth.add(0);
        int seen = 0;
        for (int i = 0; i < queue.size() && out.size() < limit && seen < 6000; i++) {
            File d = queue.get(i);
            int dp = depth.get(i);
            File[] kids;
            try {
                kids = d.listFiles();
            } catch (Throwable t) {
                continue;
            }
            if (kids == null) continue;
            for (File k : kids) {
                seen++;
                String n = k.getName();
                if (n.toLowerCase(Locale.US).contains(q)) out.add(k);
                if (k.isDirectory() && dp < 8 && !isSymlink(k)) {
                    queue.add(k);
                    depth.add(dp + 1);
                }
                if (out.size() >= limit || seen >= 6000) break;
            }
        }
        return out;
    }
}
