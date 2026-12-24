package com.usman.usfilemanagerpro;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ApkShareProvider extends ContentProvider {

    private static class SharedApkMeta {
        final File file;
        final String displayName;

        SharedApkMeta(File file, String displayName) {
            this.file = file;
            this.displayName = displayName;
        }
    }

    private static final ConcurrentHashMap<String, SharedApkMeta> sharedMap = new ConcurrentHashMap<>();

    public static Uri registerApkForInstantShare(Context context, File apkFile, String cleanDisplayName) {
        if (sharedMap.size() > 100) {
            sharedMap.clear();
        }
        String token = UUID.randomUUID().toString().replace("-", "");
        String safeName = (cleanDisplayName == null || cleanDisplayName.trim().isEmpty())
                ? "app.apk"
                : cleanDisplayName.trim();
        if (!safeName.toLowerCase(java.util.Locale.ROOT).endsWith(".apk")) {
            safeName = safeName + ".apk";
        }
        sharedMap.put(token, new SharedApkMeta(apkFile, safeName));
        return new Uri.Builder()
                .scheme("content")
                .authority(context.getPackageName() + ".apkshare")
                .appendPath(token)
                .appendPath(safeName)
                .build();
    }

    @Nullable
    private SharedApkMeta resolve(Uri uri) {
        if (uri == null) return null;
        java.util.List<String> segs = uri.getPathSegments();
        if (segs == null || segs.isEmpty()) return null;
        return sharedMap.get(segs.get(0));
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Nullable
    @Override
    public Cursor query(@NonNull Uri uri, @Nullable String[] projection, @Nullable String selection,
                        @Nullable String[] selectionArgs, @Nullable String sortOrder) {
        SharedApkMeta meta = resolve(uri);
        if (meta == null) return null;

        String[] cols = (projection != null && projection.length > 0)
                ? projection
                : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};

        MatrixCursor cursor = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) {
                row[i] = meta.displayName;
            } else if (OpenableColumns.SIZE.equals(cols[i])) {
                row[i] = meta.file.length();
            } else {
                row[i] = null;
            }
        }
        cursor.addRow(row);
        return cursor;
    }

    @Nullable
    @Override
    public String getType(@NonNull Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Nullable
    @Override
    public ParcelFileDescriptor openFile(@NonNull Uri uri, @NonNull String mode) throws FileNotFoundException {
        SharedApkMeta meta = resolve(uri);
        if (meta == null || !meta.file.exists()) {
            throw new FileNotFoundException("APK not found for URI: " + uri);
        }
        return ParcelFileDescriptor.open(meta.file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Nullable
    @Override
    public Uri insert(@NonNull Uri uri, @Nullable ContentValues values) {
        return null;
    }

    @Override
    public int delete(@NonNull Uri uri, @Nullable String selection, @Nullable String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(@NonNull Uri uri, @Nullable ContentValues values, @Nullable String selection, @Nullable String[] selectionArgs) {
        return 0;
    }
}
