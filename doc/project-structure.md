# 项目结构与模块边界

本文记录仓库布局、Gradle 模块、运行数据流和各平台适配的边界。模块按安装包、平台依赖和独立验证需求划分。

## 01 · 仓库顶层

| 路径 | 用途 |
| --- | --- |
| `app/` | Tortoise Android 主应用、Compose 界面、模型接入、服务与 Debug API。 |
| `core/answer/` | 纯 Kotlin/JVM 答案文本协议和清理。 |
| `core/question/` | 纯 Kotlin/JVM 题型、选项、答案和填充回执协议。 |
| `fixture/learning/` | 使用合成题目的独立 Android 宿主测试应用。 |
| `xposed/` | libXposed API 102 模块，接管系统音量键并适配自有宿主测试页。 |
| `doc/` | 架构、开发和服务商 API 文档。 |
| `gradle/` | Gradle Wrapper 和集中管理的插件、依赖版本。 |
| `.github/` | Dependabot 和正式 Release 工作流。 |

`Agent.md`、`AGENTS.md` 和 `.project-memory/` 只保存在开发机，通过 `.git/info/exclude` 忽略。

## 02 · Gradle 模块

```mermaid
flowchart LR
    app[":app Android 主应用"] --> answer[":core:answer JVM"]
    app --> question[":core:question JVM"]
    fixture[":fixture:learning 测试宿主"] --> question
    xposed[":xposed libXposed API 102 模块"] --> question
```

| 模块 | 责任 | 依赖边界 |
| --- | --- | --- |
| `:app` | 主界面、模型调用、本地存储、截图流程、Xposed IPC、服务和 Debug API。 | Android、Compose、网络库与两个纯 Kotlin 核心模块。 |
| `:core:answer` | 答案文本规范化与清理。 | Kotlin/JVM。 |
| `:core:question` | 结构化题目、答案和回执的数据类型、JSON 编解码和基本校验。 | Kotlin/JVM 与 Kotlin Serialization。 |
| `:fixture:learning` | 本地合成学习页，展示选择题和填空题，暴露确定的题目读取与回填验证入口。 | Android 与 `:core:question`。 |
| `:xposed` | 系统进程音量键拦截、合成宿主适配与模块元数据。 | `:core:question`，以及不进入 DEX 的 `io.github.libxposed:api:102.0.0` `compileOnly` 依赖。 |

主应用、宿主 fixture 和 Xposed 模块使用独立 `applicationId`、Manifest、APK 与混淆规则。Xposed 的运行时 API 不进入主应用。纯数据协议不引用 Android、WebView、Xposed 或网络 SDK。

## 03 · 主应用包与 source set

主应用源码位于 `app/src/main/java/io/github/lecheeel/tortoise/`。

| 包 | 责任 | 主要入口 |
| --- | --- | --- |
| `ui/` | Activity、Compose 导航、页面、ViewModel 和设计系统。 | `MainActivity`、`TortoiseApp`、`ui/settings/` |
| `accessibility/` | 无障碍生命周期、可选音量键监听和焦点输入。 | `VolumeKeyAccessibilityService`、`FocusedInputEditor` |
| `service/` | 前台服务、快捷动作、截图分发、Root 和 Xposed 按键状态机。 | `VolumeKeyMonitorService`、`MonitorServiceCommands`、`MonitorActions` |
| `ai/` | 解题编排、提示词和截图预处理。 | `AiProcessingCoordinator`、`AnswerPrompts` |
| `ai/model/` | 服务商 HTTP、目录与响应解析、模型配置和加密凭据。 | `ModelGateway`、`ModelResponseParser`、`ModelSettingsRepository` |
| `data/questions/` | 宿主题目、模型答案和填充回执的进程间状态。 | `QuestionBridgeStore` |
| `data/settings/` | 用户偏好、输入模式、填充模式和快捷动作。 | `UserPreferencesRepository` |
| `data/results/` | 最新答案、历史、错误和回执。 | `LatestResultRepository` |
| `xposed/` | 系统模块与主应用的受限 ContentProvider 接口。 | `XposedBridgeProvider` |
| `root/` | Root 命令、截图、剪贴板和文本输入。 | `RootCommandExecutor`、`ScreenshotHelper` |
| `permission/` | 权限状态与 Activity 授权流程。 | `PermissionChecker`、`PermissionManager` |
| `feedback/` | 震动模式和成功反馈。 | `VibrationHelper` |

| Source set | 运行范围 |
| --- | --- |
| `app/src/main/` | Debug 和 Release 共用功能。 |
| `app/src/debug/` | ADB HTTP Debug API，只进入 Debug variant。 |
| `app/src/test/` | JVM 单元测试。 |
| `app/src/androidTest/` | 设备和 Compose instrumentation 测试。 |

## 04 · 音量键与题目处理

```mermaid
flowchart TD
    key[实体音量键] --> mode{设置的接管方式}
    mode --> a11y[AccessibilityService]
    mode --> root[getevent Root 观察]
    mode --> xposed[API 102 系统进程 Hook]
    xposed --> bridge[XposedBridgeProvider]
    bridge --> service[VolumeKeyMonitorService]
    service --> action[快捷动作与长按状态机]
    fixture[合成学习页] --> adapter[fixture Xposed 页面适配器]
    adapter --> bridge
    action --> question[结构化题目 JSON]
    question --> solver[文本模型解题]
    solver --> answer[结构化答案 JSON]
    answer --> adapter
    adapter --> receipt[控件回读与填充回执]
    receipt --> results[最新结果与历史]
```

Root 模式通过 `getevent` 观察原始输入，系统音量面板由无障碍服务消费事件。API 102 模式在 `system_server` 的 `PhoneWindowManager.interceptKeyBeforeQueueing` 处理音量键，成功派发给主应用时才屏蔽系统音量处理。锁屏期间按键交还给系统。若主应用服务或 IPC 不可用，Hook 会让原始按键继续传递。

自有 fixture 直接提供结构化题目，不需要截图。Xposed 适配器提交题目 JSON，按键快捷动作启动主模型或快速模型的文本请求。答案返回宿主后，适配器读取控件当前值并提交 `FillReceipt`。回执按写入数、回读数和失败原因保存。截图流程继续服务于未接入结构化页面的场景。

当前 Xposed 页面适配器只针对自有 `:fixture:learning`。题型协议不依赖 fixture 的 Activity 或具体控件，因此后续平台适配可复用协议并独立维护宿主读取与写入代码。

## 05 · 代码拆分规则

- 一个文件承担一个可描述的主要职责。设置页面、解析器、状态模型和进程管理器分别维护。
- 约 200 行是检查拆分边界的信号，不是强制上限。
- UI 经 ViewModel 操作领域能力。纯逻辑放在 `core`，Android、Xposed 和宿主适配留在对应模块。
- 依赖版本集中放在 `gradle/libs.versions.toml`。增加模块前确认有独立安装包、平台依赖或可单独验证的边界。
- Debug API、模拟输入和诊断状态不得进入 Release。正式主应用限定 `arm64-v8a` 并开启 R8 与资源收缩。

libXposed 元数据、作用域和入口按 [API 102 官方参考](https://libxposed.github.io/api/io/github/libxposed/api/package-summary.html) 配置。
