package com.circle.gomoku;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * 极简 ContentProvider：把任意文件以 content:// 暴露给外部应用（系统安装器、视频播放器…）。
 *
 * <p>Android 7 起 file:// 会被 FileUriExposedException 拦下，而 androidx 的 FileProvider
 * 是额外依赖 —— 这里自己实现 query / openFile / getType 三个方法，够用且只有几十行。</p>
 */
public class FileProviderX extends ContentProvider {

    public static final String AUTH = "com.circle.gomoku.files";

    public static Uri uriFor(File f) {
        Uri.Builder b = new Uri.Builder().scheme("content").authority(AUTH);
        String p = f.getAbsolutePath();
        for (String seg : p.split("/")) {
            if (seg.length() > 0) b.appendPath(seg);
        }
        return b.build();
    }

    private File fileOf(Uri uri) {
        StringBuilder sb = new StringBuilder();
        for (String s : uri.getPathSegments()) sb.append('/').append(s);
        return new File(sb.toString());
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File f = fileOf(uri);
        if (getContext() == null || !FileUtil.shareable(getContext(), f) || !f.isFile()) {
            throw new FileNotFoundException(uri.toString());
        }
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        File f = fileOf(uri);
        String[] cols = projection != null ? projection
                : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor c = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = f.getName();
            else if (OpenableColumns.SIZE.equals(cols[i])) row[i] = f.length();
            else row[i] = null;
        }
        c.addRow(row);
        return c;
    }

    @Override
    public String getType(Uri uri) {
        File f = fileOf(uri);
        String ext = FileUtil.ext(f.getName());
        if ("apk".equals(ext)) return "application/vnd.android.package-archive";
        String m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        return m == null ? "application/octet-stream" : m;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("read only");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("read only");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("read only");
    }
}
