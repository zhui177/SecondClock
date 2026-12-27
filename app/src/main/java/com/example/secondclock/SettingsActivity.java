package com.example.secondclock;

import android.app.Activity;
import android.os.Bundle;
import android.widget.CompoundButton;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/**
 * 模块设置页：只有一个“在状态栏显示秒”开关。
 * 开关写入 SharedPreferences，SystemUI 进程通过 ContentProvider 读取（跨进程）。
 */
public final class SettingsActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 用代码直接搭出界面，避免为一个小设置页引入布局文件
        int padding = (int) (24 * getResources().getDisplayMetrics().density + 0.5f);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(padding, padding, padding, padding);

        TextView title = new TextView(this);
        title.setText("SecondClock");
        title.setTextSize(22);
        layout.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Switch showSeconds = new Switch(this);
        showSeconds.setText("在状态栏显示秒");
        showSeconds.setChecked(ClockSettings.readEnabled(this, true));
        LinearLayout.LayoutParams switchParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        switchParams.topMargin = (int) (24 * getResources().getDisplayMetrics().density + 0.5f);
        layout.addView(showSeconds, switchParams);
        showSeconds.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                // 写入供 SystemUI 进程读取的偏好设置
                getSharedPreferences(ClockSettings.PREFERENCES, MODE_PRIVATE)
                        .edit().putBoolean(ClockSettings.KEY_SHOW_SECONDS, isChecked).apply();
            }
        });

        TextView note = new TextView(this);
        note.setText("设置会在约 1 秒内生效。首次启用模块或重新勾选 SystemUI 作用域后，需要重启 SystemUI。");
        note.setTextSize(14);
        LinearLayout.LayoutParams noteParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteParams.topMargin = (int) (12 * getResources().getDisplayMetrics().density + 0.5f);
        layout.addView(note, noteParams);

        setContentView(layout);
    }
}

