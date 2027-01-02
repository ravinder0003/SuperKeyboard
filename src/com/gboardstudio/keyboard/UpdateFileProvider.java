package com.gboardstudio.keyboard;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;

/**
 * Lightweight zero-dependency ContentProvider to share:
 * 1. Downloaded APK update from cacheDir/updates/update.apk
 * 2. Cached Google Noto animated emojis from cacheDir/noto_emoji/<cp>.{gif,webp}
 */
public class UpdateFileProvider extends ContentProvider {
    public static final String AUTHORITY = "com.gboardstudio.keyboard.updates";

    public static File getUpdateApkFile(Context ctx) {
        File dir = new File(ctx.getCacheDir(), "updates");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, "update.apk");
    }

    public static Uri getUpdateApkUri() {
        return Uri.parse("content://" + AUTHORITY + "/update.apk");
    }

    public static Uri getEmojiUri(String fileName) {
        return Uri.parse("content://" + AUTHORITY + "/emoji/" + fileName);
    }

    private File resolveFile(Context ctx, Uri uri) {
        String path = uri.getPath();
        if (path != null && path.startsWith("/emoji/")) {
            String name = path.substring("/emoji/".length());
            // Strict single-segment allowlist to prevent path traversal
            if (name.contains("/") || name.contains("..")) return null;
            if (!name.endsWith(".gif") && !name.endsWith(".webp")) return null;
            return new File(NotoEmojiStore.getCacheDir(ctx), name);
        }
        return getUpdateApkFile(ctx);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        Context ctx = getContext();
        if (ctx == null) throw new FileNotFoundException("Context unavailable");
        File f = resolveFile(ctx, uri);
        if (f == null || !f.exists()) throw new FileNotFoundException("File not found: " + uri);
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        String path = uri.getPath();
        if (path != null && path.startsWith("/emoji/")) {
            if (path.endsWith(".gif")) return "image/gif";
            if (path.endsWith(".webp")) return "image/webp";
        }
        return "application/vnd.android.package-archive";
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        Context ctx = getContext();
        if (ctx == null) return null;
        File f = resolveFile(ctx, uri);
        if (f == null) return null;
        String displayName = (uri.getPath() != null && uri.getPath().startsWith("/emoji/"))
                ? f.getName()
                : "SuperKeyboard-update.apk";
        String[] cols = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor mc = new MatrixCursor(cols, 1);
        mc.addRow(new Object[]{displayName, f.exists() ? f.length() : 0L});
        return mc;
    }

    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
}
