package com.example.secondclock;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;

/**
 * 模块内共享的常量与设置读取工具。
 * SystemUI 进程无法直接访问模块自己的 SharedPreferences，
 * 因此通过 ContentProvider（ClockSettingsProvider）跨进程查询开关状态。
 */
final class ClockSettings {
    static final String PREFERENCES = "clock_settings";
    static final String KEY_SHOW_SECONDS = "show_seconds";
    static final String AUTHORITY = "com.example.secondclock.settings";
    static final Uri ENABLED_URI = Uri.parse("content://" + AUTHORITY + "/enabled");

    private ClockSettings() { }

    // 读取失败（例如 Provider 尚未注册）时返回 fallback，默认开启
    static boolean readEnabled(Context context, boolean fallback) {
        Cursor cursor = null;
        try {
            cursor = context.getContentResolver().query(ENABLED_URI, null, null, null, null);
            return cursor != null && cursor.moveToFirst()
                    ? cursor.getInt(0) != 0 : fallback;
        } catch (Throwable ignored) {
            return fallback;
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
    }
}

