# SecondClock

在 MIUI 状态栏时钟里显示秒的 Xposed/LSPosed 模块。

最初的目标是让小米 6（Android 9 / MIUI 10）状态栏时间显示到秒，例如 `3:15:00` 而不再是 `3:15`。目前在 MIUI 10 的 SystemUI 上验证通过，其他 MIUI 版本未测试。

## 功能

- 状态栏时间显示秒，12/24 小时制跟随系统设置
- 整分钟边界也能保持 `HH:mm:ss` 格式
- 设置页里有“在状态栏显示秒”开关，切换后约 1 秒生效
- 关闭开关后恢复 MIUI 原生时间显示
- 每个 Clock 实例独立定时刷新，只更新可见控件

## 环境要求

- 已 Root 并安装 LSPosed / EdXposed（Xposed API 82 兼容）
- 模块作用域勾选 `com.android.systemui`
- 编译环境：Android Studio 4.x，AGP 4.0.1，compileSdk 30，buildTools 30.0.3，JDK 8
- Gradle 构建需要能访问 `https://api.xposed.info/`（Xposed API 的仓库）

## 安装与使用

1. 用 Android Studio 打开项目，`Build > Generate Signed Bundle / APK`，按平时的签名方式打 release 包。
2. 通过 `adb install -r app-release.apk` 安装到手机。
3. 打开 LSPosed（或 Xposed 管理器）启用本模块，作用域只勾 `com.android.systemui`。
4. 重启 SystemUI 让 Hook 生效：

   ```powershell
   adb shell am crash com.android.systemui
   ```

   或者直接重启手机。
5. 打开 “SecondClock” 应用，在设置页切换“在状态栏显示秒”。

> 用 Android Studio 签名打包时，如果之前装过别人签名的包或临时测试签名的包，需要先 `adb uninstall com.example.secondclock` 再安装，否则会因签名不一致安装失败。

## 原理

- 模块通过 `assets/xposed_init` 注册入口 `com.example.secondclock.SecondClock`。
- 只在 `com.android.systemui` 进程中 Hook `Clock` / `MiuiClock` 的 `updateClock()`，在其执行后把 `HH:mm` 改写为带秒的格式。
- 每个 Clock 实例用 `Handler` 对齐整秒刷新，只处理 `isShown()` 为 true 的控件。
- 设置页的开关写入 `SharedPreferences`，SystemUI 通过只读 `ContentProvider` 跨进程读取。

## 排查

如果状态栏不显示秒，先确认 LSPosed 是否已启用模块且作用域包含 `com.android.systemui`，然后重启 SystemUI，在 LSPosed 日志中筛选 `SecondClock:`，能看到：

- `SecondClock: loading in com.android.systemui`：模块已在 SystemUI 加载
- `SecondClock: hooked ...`：Hook 命中
- `SecondClock: started ...`：已接管某个时钟实例

没有这些日志，说明模块未加载或作用域未生效。关闭开关后文本仍带秒，通常是模块未刷新到该时钟实例，重启 SystemUI 后再试。

## 项目结构

```
app/
  src/main/assets/xposed_init                    Xposed 入口声明
  src/main/java/com/example/secondclock/
    SecondClock.java                             Hook SystemUI 时钟的入口
    SettingsActivity.java                        开关设置页
    ClockSettings.java                           开关读取与常量
    ClockSettingsProvider.java                   向 SystemUI 暴露开关的只读 Provider
  src/main/AndroidManifest.xml                   Xposed 模块元数据与作用域
  build.gradle                                   Xposed API 82 依赖
build.gradle                                     AGP 与 Xposed 仓库配置
```

## 已知限制

- 只在小米 6（Android 9 / MIUI 10）上验证，其他机型或 MIUI 版本要自行测试
- 状态栏时钟类名随 MIUI 版本变化，类名不匹配时可能 Hook 不到
- 项目没有配置签名，构建产物需要自行签名后才能安装
- 目前没有额外测试；单元测试是 Android Studio 生成的模板

