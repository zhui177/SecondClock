package com.example.secondclock;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;
import android.util.Log;
import android.widget.TextView;

import java.lang.reflect.Member;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Xposed 模块入口，只在 SystemUI 进程中生效。
 *
 * 实现思路：
 * 1. 状态栏时钟本身是 TextView，系统每次刷新时间都会调用 updateClock()；
 *    在 updateClock() 执行后重新写入带秒的文本，整分钟时也能补上秒数。
 * 2. 每个 Clock 实例单独维护定时器，只刷新可见的时钟，避免多个实例
 *    共用同一个静态 Handler 时互相覆盖。
 * 3. 所有失败路径都会写入 Xposed 日志（前缀 SecondClock:），方便定位问题。
 */
public class SecondClock implements IXposedHookLoadPackage {
    // 不同 MIUI/Android 版本使用的时钟控件类名
    private static final String[] CLOCK_CLASSES = {
            "com.android.systemui.statusbar.policy.Clock",
            "com.android.systemui.statusbar.policy.MiuiClock"
    };
    // 保存在 TextView 实例上的附加字段名，用来记录该实例的定时刷新状态
    private static final String STATE_KEY = SecondClock.class.getName() + ".state";

    /**
     * 单个时钟控件的刷新状态。updateMethod/updateArgs 保存原生方法信息，
     * 关闭开关时用于恢复 MIUI 自己的时间显示。
     */
    private static final class ClockState {
        final TextView clock;
        final Handler handler = new Handler(Looper.getMainLooper());
        Member updateMethod;
        Object[] updateArgs;
        // 模块是否已经改写文本，关闭开关时据此决定是否恢复原生显示
        boolean moduleTextApplied;

        ClockState(TextView clock, Member updateMethod, Object[] updateArgs) {
            this.clock = clock;
            this.updateMethod = updateMethod;
            this.updateArgs = updateArgs.clone();
        }
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) throws Throwable {
        // 只注入 SystemUI，其他进程直接跳过
        if (!"com.android.systemui".equals(lpparam.packageName)) {
            return;
        }
        XposedBridge.log("SecondClock: loading in " + lpparam.packageName);

        // updateClock() 执行后立刻重新设置文本，保证每次原生刷新都带上秒数
        XC_MethodHook clockHook = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    refreshClock(param.thisObject, param.method, param.args);
                } catch (Throwable t) {
                    logError("failed to refresh clock instance", t);
                }
            }
        };

        boolean hooked = false;
        for (String className : CLOCK_CLASSES) {
            try {
                Class<?> clockClass = XposedHelpers.findClassIfExists(className, lpparam.classLoader);
                if (clockClass == null) {
                    XposedBridge.log("SecondClock: class not found: " + className);
                    continue;
                }

                int methodCount = 0;
                for (java.lang.reflect.Method method : clockClass.getDeclaredMethods()) {
                    if ("updateClock".equals(method.getName())) {
                        methodCount++;
                    }
                }
                if (methodCount == 0) {
                    XposedBridge.log("SecondClock: updateClock not declared by " + className);
                    continue;
                }

                // 同一类里可能存在多个重载，全部 Hook 上
                XposedBridge.hookAllMethods(clockClass, "updateClock", clockHook);
                hooked = true;
                XposedBridge.log("SecondClock: hooked " + className + " (" + methodCount + " method(s))");
            } catch (Throwable t) {
                logError("failed to hook " + className, t);
            }
        }
        if (!hooked) {
            XposedBridge.log("SecondClock: no Clock.updateClock method was hooked");
        }
    }

    private static void refreshClock(Object clockInstance, Member updateMethod, Object[] updateArgs) {
        if (!(clockInstance instanceof TextView)) {
            XposedBridge.log("SecondClock: hooked object is not TextView: "
                    + clockInstance.getClass().getName());
            return;
        }

        final TextView clock = (TextView) clockInstance;
        Object value = XposedHelpers.getAdditionalInstanceField(clockInstance, STATE_KEY);
        ClockState state;
        if (value instanceof ClockState) {
            state = (ClockState) value;
            state.updateMethod = updateMethod;
            state.updateArgs = updateArgs.clone();
        } else {
            state = new ClockState(clock, updateMethod, updateArgs);
            XposedHelpers.setAdditionalInstanceField(clockInstance, STATE_KEY, state);
            XposedBridge.log("SecondClock: started " + clock.getClass().getName());
            schedule(state);
        }

        // 原生 updateClock() 刚写完文本，这里必须立刻补上秒数，包括整分钟边界，
        // 否则 MIUI 会把文本改回不带秒的格式。
        if (clock.isShown() && ClockSettings.readEnabled(clock.getContext(), true)) {
            updateText(clock);
            state.moduleTextApplied = true;
        } else {
            state.moduleTextApplied = false;
        }
    }

    private static void schedule(final ClockState state) {
        // 对齐到整秒边界，每秒刷新一次
        final Runnable runnable = new Runnable() {
            @Override
            public void run() {
                try {
                    boolean enabled = ClockSettings.readEnabled(state.clock.getContext(), true);
                    if (state.clock.isShown()) {
                        if (enabled) {
                            updateText(state.clock);
                            state.moduleTextApplied = true;
                        } else if (state.moduleTextApplied) {
                            // 关闭秒显示时，调用原生方法恢复 MIUI 自己的本地化格式。
                            XposedBridge.invokeOriginalMethod(
                                    state.updateMethod, state.clock, state.updateArgs);
                            state.moduleTextApplied = false;
                        }
                    }
                } catch (Throwable t) {
                    logError("failed to update " + state.clock.getClass().getName(), t);
                } finally {
                    // 距离下一个整秒的毫秒数，避免定时漂移
                    state.handler.postDelayed(this, 1000L - (System.currentTimeMillis() % 1000L));
                }
            }
        };
        state.handler.post(runnable);
    }

    /**
     * 根据系统 12/24 小时制与当前语言，把 HH:mm 格式替换为带秒的格式。
     */
    private static void updateText(TextView clock) {
        Context context = clock.getContext();
        boolean is24Hour = DateFormat.is24HourFormat(context);
        Configuration config = context.getResources().getConfiguration();
        Locale currentLocale = config.getLocales().isEmpty()
                ? Locale.getDefault() : config.getLocales().get(0);
        String pattern = is24Hour ? "HH:mm:ss" : "hh:mm:ss a";
        clock.setText(new SimpleDateFormat(pattern, currentLocale).format(new Date()));
    }

    // 统一输出带模块前缀的错误日志，便于在 LSPosed 日志里筛选 SecondClock:
    private static void logError(String message, Throwable t) {
        XposedBridge.log("SecondClock: " + message + "\n" + Log.getStackTraceString(t));
    }
}

