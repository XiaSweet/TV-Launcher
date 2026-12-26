# 电视桌面 TVDesktop

面向 Android TV / 老电视盒子的**桌面启动器 + DTMB 地面数字电视演示**应用。

- 纯 Java + Gradle，无 Kotlin
- 桌面 4 磁贴：直播电视 / 全部应用 / 信号信息 / 系统设置
- DTMB 预留接口：`IDtmb` → JNI 桥接（dlopen 厂商 DTMB 库）→ 无硬件时自动回退模拟后端
- **minSdk 17（Android 4.2）**，targetSdk 23（老盒子免运行时权限、高盒子自由查询应用）
- 原生库同时编译 **armeabi-v7a / arm64-v8a**

---

## 1. 构建

前置条件：JDK 17+（建议 21）、Android SDK 34、NDK（含 CMake 3.22.1）。

### 方式 A：Android Studio（推荐）

1. 用 Android Studio 打开 `D:\test\TV-Home` 目录；
2. 首次同步会提示下载 Gradle 8.5 / SDK 34 / NDK + CMake，全部接受即可；
3. `Build → Make Project`，或菜单 `Build → Build Bundle(s)/APK(s)`。

> 仓库未附带 gradle wrapper jar。若用 Studio 打开会自动补齐；
> 纯命令行环境可先执行一次：`gradle wrapper --gradle-version 8.5`。

### 方式 B：命令行

```bat
gradlew assembleDebug
:: 产物：app\build\outputs\apk\debug\app-debug.apk
```

### 安装到盒子 / 模拟器

```bat
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb shell am start -n com.tvbox.desktop/.LauncherActivity
```

release 包使用 debug 签名（demo 阶段直接可装）：`gradlew assembleRelease`。

---

## 2. 项目结构

```
D:\test\TV-Home
├── settings.gradle / build.gradle / gradle.properties
├── gradle\wrapper\gradle-wrapper.properties   (Gradle 8.5)
└── app
    ├── build.gradle            namespace com.tvbox.desktop, minSdk 17 / targetSdk 23
    ├── CMakeLists.txt          dtmb_jni 共享库（log/dl/pthread）
    └── src\main
        ├── AndroidManifest.xml HOME + LEANBACK_LAUNCHER，<queries>
        ├── cpp
        │   ├── dtmb_jni.c      JNI 桥接：dlopen 厂商库 → HAL 函数表 → 8 个 native 导出
        │   └── dtmb_hal.h      HAL 结构 dtmb_hal_t + 内置 stub（/dev/dtv* 兜底）
        └── java\com\tvbox\desktop
            ├── LauncherActivity.java   桌面：4 磁贴 + 顶栏时钟，吞 HOME/BACK
            ├── AppListActivity.java    全部应用：PackageManager 查询，6 列网格
            ├── LiveTvActivity.java     直播电视：SurfaceView + 频道面板 + 信号轮询
            ├── InfoActivity.java       信号信息：后端/解调器/频道/信号 + 重新搜台
            ├── ui\                    TileItem / AppGridAdapter / AppInfo
            └── dtmb
                ├── IDtmb.java          硬件抽象接口（UI 只依赖它）
                ├── ChannelInfo.java    频道模型（号/名/频率/带宽/广播）
                ├── DtmbJniBackend.java JNI 后端（loadLibrary 失败即让位）
                ├── DtmbSimBackend.java 模拟后端（demo 频道表 + 伪信号）
                └── DtmbManager.java    单例门面：选后端 + 搜台回退策略
```

---

## 3. DTMB 预留接口（对接真实电视主板）

### 3.1 分层

```
LiveTvActivity / InfoActivity          —— UI，只调 DtmbManager
        │
   DtmbManager（单例门面）              —— 选后端、搜台回退
        │
 ┌──────┴────────┐
 DtmbJniBackend   DtmbSimBackend       —— libdtmb_jni.so 可加载则用 JNI，否则模拟
 ┌──────┴────────┐
 dtmb_jni.c ──► dtmb_hal_t 函数表       —— dlopen 厂商库解析符号；失败退内置 stub
        │
 厂商 DTMB 库 / /dev/dtv* 设备节点
```

### 3.2 厂商库探测（`dtmb_jni.c` → `load_vendor_hal()`）

按优先级 dlopen 以下库名，并用 `dlsym` 解析符号（两种命名都试）：

| 库名 | 说明 |
|---|---|
| `libdtmb.so` | 通用 |
| `libdtmbapi.so` | MStar/晨星系常见 |
| `libdttv.so` | 部分地面电视方案 |
| `libtvserver.so` | 部分主板电视服务库 |
| `libtvinput.so` | 部分输入框架 |

符号命名：小写 `dtmb_*` 与驼峰 `Dtmb_*` 双写探测。
**换主板/换解调方案商时，只需在该表里增删库名与符号名，Java 层零改动。**

### 3.3 HAL 函数表（`dtmb_hal.h`）

```c
typedef struct {
    int (*open)(const char *surface_jni);   // 打开解调器（可传 Surface）
    int (*close)(void);
    int (*tune)(int freq_khz, int bw);      // 调谐：频率 kHz + 带宽枚举
    int (*set_channel)(int number);         // 按频道号切台
    int (*start_preview)(void *surface);    // 开始出流到 Surface
    int (*stop_preview)(void);
    int (*scan)(int full);                  // 搜台，返回频道数
    int (*get_signal)(dtmb_signal_t *out);  // 强度/质量/锁定状态
    int (*get_channel_count)(void);
    int (*get_channel)(int idx, dtmb_channel_t *out);
} dtmb_hal_t;
```

信号状态：`DTMB_SIG_NO_LOCK / NO_CARRIER / LOCKED`；带宽：`4M96 / 6M00 / 7M60 / 8M00`。
厂商库若符号不完全一致，可在 `load_vendor_hal()` 里做名字映射或写薄适配层。

### 3.4 JNI 导出（`DtmbJniBackend` ↔ `dtmb_jni.c`）

`nativeBackendName / nativeOpen / nativeClose / nativeTune /
nativeStartPreview / nativeStopPreview / nativeScan / nativeGetSignal`

`System.loadLibrary("dtmb_jni")` 失败（如 x86 模拟器）→ `DtmbManager` 自动选 `DtmbSimBackend`，
demo 频道表（101–199，CCTV/卫视/市台/广播/测试卡）保证任何设备可完整演示。

### 3.5 IDtmb 接口契约（Java）

```java
boolean open();  boolean close();  boolean isOpen();
boolean tune(int frequencyKhz, int bandwidthKhz);
boolean setChannel(ChannelInfo ch);  ChannelInfo getChannel();
boolean startPreview(Surface s);  boolean stopPreview();
SignalInfo getSignalInfo();       // strength/quality/status
int scan(boolean full);  List<ChannelInfo> getChannels();
String backendName();
```

---

## 4. 遥控器按键

### 桌面（LauncherActivity）
方向键选磁贴，OK 进入；HOME/BACK 被吞掉（防止退出桌面）。

### 直播电视（LiveTvActivity）

| 按键 | 行为 |
|---|---|
| OK / MENU | 打开/关闭右侧频道列表（列表内 OK 切台） |
| UP / DOWN（列表关闭时） | 频道 ±1 |
| CHANNEL_UP / DOWN | 频道 ±1 |
| 数字键 0–9 | 直接输入频道号切台（1500ms 超时，最多 3 位，先精确匹配频道号再按下标） |
| BACK | 先关频道列表，再回桌面 |

信号每 2s 轮询一次，左上角显示强度条 + 百分比 + 锁定状态。

---

## 5. 设计要点备忘

- **targetSdk 23**：4.2–6.0 老盒子无运行时权限模型；targetSdk ≤ 29 时 `queryIntentActivities` 不被包可见性过滤，manifest 的 `<queries>` 为将来提高 targetSdk 预留。
- **minSdk 17 的 vector drawable**：图标经 `AppCompatResources.getDrawable()` 加载（API 21 以下走 PNG 兼容路径）；桌面图标另有 `mipmap-*` PNG + API 26+ 自适应图标。
- **CMake 链接 `dl pthread`**：API 17–20 上 `dlopen/dlsym/pthread` 在独立系统库中，必须显式链接（高版本为空壳，无副作用）。
- **`-DANDROID_STL=none`**：JNI 层纯 C，不引入 STL，减小体积、避免老设备 c++_shared 兼容问题。
- **LiveTvActivity `showOnLockScreen="true"`**：锁屏/待机唤醒后仍可显示视频。
- 桌面顶栏时钟每 10s 刷新；应用列表按 `Collator CHINA` 拼音排序、排除自身。

---

## 6. 日志

| TAG | 来源 |
|---|---|
| `DtmbManager` | 后端选择、搜台结果 |
| `DtmbJni` / `DTMB-JNI` | JNI 加载、native 调用 |
| `DTMB-HAL` | 厂商库 dlopen/dlsym 探测、stub 兜底 |
| `DtmbSim` | 模拟后端 |
| `LiveTv` | 切台、后端状态 |

```bat
adb logcat -s DtmbManager DtmbJni DTMB-JNI DTMB-HAL DtmbSim LiveTv
```