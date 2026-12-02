# 安心桌面（ElderShell）

面向长辈的 Android 应用，把手机做成「看得清、按得准、退不出去」的大字桌面。核心是**防退出锁**与**防广告/防误下载**两套看护机制，配合大字 UI、语音播报、AI 对话和用药提醒，让不熟悉智能手机的老人也能安心使用。

- 包名：`com.eldershell.app`
- 应用名：安心桌面
- 版本：0.2.0
- 形态：普通 App（非系统 Launcher，通过「防退出锁」留住用户，而非替换桌面）

---

## 核心功能

| 模块 | 说明 |
|---|---|
| 大字首页 | 超大时钟 + 日期 + 问候语，点击报时、整点自动报时，2×3 彩色大卡片 |
| 打电话 | 联系人照片拨号 + 防误触确认弹窗（语音播报「打电话给×××，确定吗？」） |
| 手电筒 | 一键开关，图标随开/关状态切换（灰/亮黄） |
| 看消息 | 通知监听朗读微信/短信，未读加粗红点 |
| 问 AI | 「AI 小安」气泡式对话，接 DeepSeek 云端大模型 |
| 吃药提醒 | 多选时间胶囊 + 到点语音/通知提醒 |
| 来电播报 | 来电报姓名（通讯录命中）或「陌生号码」，语音播报 |
| 防退出锁 | 退到系统桌面自动拉回，长按退出按钮才可退出 |
| 防广告/防误下载 | 疑似诱导页弹大字确认层，默认「不装」 |
| 首次设置 | 7 项权限集中引导，首次进入自动集中申请 |

---

## 架构设计

项目采用**两层模块 + 四层职责**的经典分层：

```
app（Android 壳层）
 ├── ui/            页面（Activity）
 ├── accessibility/ 无障碍服务
 ├── service/       后台服务 / 广播接收器
 ├── data/          数据仓库（DataStore + JSON）
 ├── ai/            AI 对话（DeepSeek）
 ├── tts/           语音播报
 └── perm/          权限统一入口

core（纯 Kotlin 领域层，零 Android 依赖，可独立 JVM 单测）
 └── domain/        拦截引擎、误触判定、语音队列、用药调度、意图解析、会话等
```

### 模块划分

- **`core`**：纯 Kotlin 领域逻辑，不含任何 Android 依赖，所有业务规则都在这里，可脱离设备直接跑单元测试。核心类：
  - `InterceptEngine` — 广告/误下载拦截判断（关键词 + 白名单）
  - `MisTouchDetector` — 误触判定（点击时长/去抖/连点）
  - `SpeechQueue` — 语音优先级队列（来电 > 吃药 > 拦截确认 > …）
  - `MedicationScheduler` / `DoseLog` — 用药调度与打卡
  - `AssistantIntent` / `CloudAssistant` / `DeepSeekPromptBuilder` / `Conversation` — AI 意图解析与会话
  - `ScamDetector` / `MessageDeduper` / `OverlayDispatcher` — 防诈分级、消息去重、浮层调度

- **`app`**：Android 壳层，负责 UI、系统服务对接、数据持久化与网络，把 core 的领域对象接进系统。依赖方向单向：`app → core`。

### 关键机制

**1. 防退出锁（番茄 ToDo 式）**

```
用户按 Home / 上滑 → 退到系统桌面
   ↓ 无障碍服务监听 TYPE_WINDOW_STATE_CHANGED
   ↓ isHomeLauncher(pkg) 命中系统桌面
   ↓ 自动 startActivity 拉回安心桌面（MainActivity）
```

- 退出走「长按右上角退出按钮 → 弹确认框 → 点退出」，退出时置 `exitLockPaused` 暂停拉回，重新进入桌面后恢复。
- 增强项：**设备管理器**（防卸载、具备锁屏能力 `force-lock`）、**忽略电池优化**（防止后台被清）、**开机自启动**（`BootReceiver`）。

**2. 防广告 / 防误下载**

```
无障碍服务抓取当前窗口全部文字
   ↓ InterceptEngine.decide()
   ├─ 命中诱导词（立即下载/领红包/中奖…）→ SUSPICIOUS
   ├─ 含「安装/下载」但非诱导词 → UNCERTAIN
   └─ 其余 → NORMAL 放行
   ↓ SUSPICIOUS / UNCERTAIN 弹 InterceptOverlayActivity 大字确认层
```

- 官方应用商店、系统安装器/设置等白名单来源不拦。
- 同一来源连续 2 次点「是」→ 自动加入白名单，不再弹。

**3. AI 对话（AI 小安）**

- `DeepSeekClient` 走 OpenAI 兼容接口（`deepseek-flash` 模型），`DeepSeekPromptBuilder` 组装提示词，`Conversation` 维护进程内会话上下文（不落盘，保护隐私）。

**4. 语音播报**

- `SpeechManager`（TTS）+ `SpeechQueue` 优先级队列，覆盖：来电播报、整点报时、吃药提醒、拦截确认、AI 应答等。首次启动预热 TTS 引擎避免漏报。

**5. 数据存储**

- 设置/字号/开关：DataStore（`SettingsRepository`、`AppDataStore`）。
- 联系人/消息/用药：DataStore 承载的 JSON（`ContactRepository`、`MessageRepository`、`MedicationRepository`）。

---

## 目录结构

```
AccessiblePhone/
├── core/                    纯 Kotlin 领域层 + 单元测试（99 个）
│   └── src/main/java/com/eldershell/core/domain/
├── app/                     安卓壳层
│   └── src/main/java/com/eldershell/app/
│       ├── ui/              页面 Activity
│       ├── accessibility/   ElderAccessibilityService
│       ├── service/         CallReceiver / BootReceiver / NotificationListener / AdminReceiver 等
│       ├── data/            SettingsRepository / ContactRepository 等
│       ├── ai/              DeepSeekClient / CloudAssistantService
│       ├── tts/             SpeechManager
│       └── perm/            PermissionManager
├── settings.gradle.kts      模块配置
├── build.gradle.kts         插件版本统一声明
├── local.properties         本地 SDK 路径
└── build.bat                构建脚本（内置环境变量）
```

---

## 构建环境

工具链已内置在 `.toolchain/`，无需额外安装。

| 组件 | 位置 | 版本 |
|---|---|---|
| JDK | `.toolchain/jdk17/` | Temurin 17 |
| Android SDK | `.toolchain/android-sdk/` | platform android-34, build-tools 34.0.0 |
| Gradle | `.toolchain/gradle-8.7/` | 8.7 |
| Kotlin | 通过 Gradle 插件 | 1.9.24 |

> 注意：系统 JDK 为 25，与 Kotlin codegen 不兼容，必须用 `.toolchain/jdk17` 构建。

### 构建命令

```cmd
build.bat :app:assembleDebug
```

APK 输出：`app/build/outputs/apk/debug/app-debug.apk`

```bash
# 完整构建 + 测试 + lint
build.bat build

# 只跑 core 单元测试
build.bat :core:test
```

---

## 真机调试

真机：荣耀 BVL-AN16（MagicOS / Android 17），通过无线调试（adb-tls）连接：

```bash
adb mdns services                # 发现设备
adb connect <ip>:<port>          # 连接
adb install -r app-debug.apk     # 覆盖安装
```

> 注意：激活「设备管理器」后应用无法覆盖安装/卸载，更新前需先在手机「设置 → 安全 → 更多安全设置 → 设备管理器」里取消激活，装完再重新激活。开发测试阶段建议保持未激活。

---

## 测试

- `:core:test` — 99 个单元测试，覆盖拦截引擎、误触判定、语音队列、意图解析、用药调度、防诈分级、消息去重、浮层调度、会话等。
- `:app:testDebugUnitTest` — 11 个集成测试（含 DeepSeek 客户端、core 集成）。

### 开发约定

- 每完成一个里程碑，新增并运行对应测试；测试失败先修复，通过后再继续。
- 纯逻辑在 JVM 上直接验证；需要真机的部分（无障碍稳定性、代点、AI 弱网、通知降级）列为真机回归项，不伪造通过。
