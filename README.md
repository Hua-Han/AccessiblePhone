# 长辈无障碍安卓桌面（ElderShell）

从零构建的、面向长辈的安卓替换式桌面（Launcher）。不使用、不参考 BaldPhone 或任何既有项目代码。

## 构建环境

已在本机搭好完整安卓工具链（`D:/AccessiblePhone/.toolchain/`），无需额外安装：片

| 组件 | 位置 | 版本 |
|---|---|---|
| JDK | `.toolchain/jdk17/` | Temurin 17.0.21 |
| Android SDK | `.toolchain/android-sdk/` | platform android-34, build-tools 34.0.0 |
| Gradle | `.toolchain/gradle-8.7/` | 8.7 |
| Kotlin | 通过 Gradle 插件 | 1.9.24 |

> 注意：系统 JDK 是 25，与 Kotlin 编译器 codegen 不兼容，必须用 `.toolchain/jdk17` 构建。

### 构建命令

```bash
# Windows 下设置环境变量后构建（或直接用 build.bat）
export ANDROID_HOME="D:/AccessiblePhone/.toolchain/android-sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export JAVA_HOME="D:/AccessiblePhone/.toolchain/jdk17/jdk-17.0.21.1+2"

# 完整构建 + 所有测试 + lint
"D:/AccessiblePhone/.toolchain/gradle-8.7/bin/gradle.bat" build

# 只打 debug APK
"D:/AccessiblePhone/.toolchain/gradle-8.7/bin/gradle.bat" :app:assembleDebug

# 只跑 core 单元测试
"D:/AccessiblePhone/.toolchain/gradle-8.7/bin/gradle.bat" :core:test
```

或使用 `build.bat`（已内置环境变量）：

```cmd
build.bat build
build.bat :app:assembleDebug
```

## 模块

- `core`：纯 Kotlin 领域逻辑（拦截判断、意图解析、用药调度、语音队列、误触判定、浮层调度、防诈分级、消息去重等），零安卓依赖，84 个单元测试。
- `app`：安卓壳层（`com.android.application`），依赖 core，实现：
  - `MainActivity` — 替换式桌面（HOME/DEFAULT intent-filter），首页 2×3 大卡片
  - `ElderAccessibilityService` — 无障碍服务（读屏、代点、广告检测）
  - `NotificationListener` — 通知监听（微信/短信消息读出）
  - `CallReceiver` — 来电监听（防诈提醒）
  - `InterceptOverlayActivity` — 广告拦截确认层（30 秒超时默认不装）
  - `CallActivity` / `MessageActivity` / `AssistantActivity` / `MedicationActivity` / `SettingsActivity` — 核心页面

## 目录

```
AccessiblePhone/
├── core/                    纯 Kotlin 核心 + 单元测试（84 测试）
├── app/                     安卓壳层（Launcher + 无障碍服务 + 页面）
├── settings.gradle.kts      模块配置
├── build.gradle.kts         插件版本统一声明
├── local.properties         本地 SDK 路径
└── build.bat                构建脚本（内置环境变量）
```

## 开发-测试闭环约定

- 每完成一个里程碑，必须新增并运行对应测试；测试失败先定位修复，通过后再继续。
- 不删除测试、不跳过测试、不降低验收标准。
- 纯逻辑在 JVM 上直接验证；需要真机的部分（无障碍稳定性、微信代点接听、AI 弱网）列为待真机回归项，不伪造通过。

## 当前测试状态

- `:core:test` — 84 个测试通过
- `:app:testDebugUnitTest` — 3 个集成测试通过
- `build`（含 lint）— BUILD SUCCESSFUL

## 待真机回归（本机无法验证）

- 无障碍服务在国产机型上的稳定性
- 微信来电一键接听（代点）——依赖微信界面版本
- AI 云端大模型弱网/超时表现
- 通知内容读取（微信「不显示消息内容」时的降级）
- 悬浮窗/来电全屏层的系统权限申请流程
