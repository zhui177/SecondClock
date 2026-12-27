package com.example.secondclock;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

/**
 * 只读 ContentProvider，向 SystemUI 进程暴露开关状态。
 * 仅实现 query()，其余写操作一律抛出 UnsupportedOperationException。
 */
public final class ClockSettingsProvider extends ContentProvider {
    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        // 只接受 /enabled 这一个 URI，其他一律报错
        if (!ClockSettings.ENABLED_URI.equals(uri)) {
            throw new IllegalArgumentException("Unknown settings URI: " + uri);
        }
        boolean enabled = getContext().getSharedPreferences(
                ClockSettings.PREFERENCES, 0)
                .getBoolean(ClockSettings.KEY_SHOW_SECONDS, true);
        MatrixCursor cursor = new MatrixCursor(new String[]{"enabled"});
        cursor.addRow(new Object[]{enabled ? 1 : 0});
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        if (!ClockSettings.ENABLED_URI.equals(uri)) {
            throw new IllegalArgumentException("Unknown settings URI: " + uri);
        }
        return "vnd.android.cursor.item/vnd.com.example.secondclock.enabled";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("Read only");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Read only");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Read only");
    }
}

