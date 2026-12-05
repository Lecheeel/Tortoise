# 项目结构

`:app` 是 Android 应用模块，包含 Compose 界面、服务、设备操作、存储和模型服务接入。`:core:answer` 是 Kotlin/JVM 模块，负责答案协议、提取、校验和清理，可独立运行测试。依赖方向为 `:app` → `:core:answer`。

## 应用目录

`app/src/main/java/io/github/lecheeel/tortoise/` 下按职责组织代码。

| 目录 | 职责与入口 |
| --- | --- |
| `accessibility/` | `VolumeKeyAccessibilityService` 识别音量键单击和长按，`FocusedInputEditor` 负责更新当前焦点输入框。 |
| `service/` | `VolumeKeyMonitorService` 管理前台服务生命周期，`MonitorServiceCommands` 发送命令，`MonitorActions` 分发截图和答案快捷操作。 |
| `ai/` | `AiProcessingCoordinator` 编排图片压缩、分析、答案处理、保存和输出。 |
| `ai/model/` | `ModelGateway` 获取模型列表并发送请求。`ModelSettingsRepository` 管理服务商、当前模型分工和仅本机可读的密钥。`ai/qwen/` 保留旧版千问模型设置的映射。 |
| `data/settings/` | 用户设置的默认值、持久化、校验和观察接口。 |
| `data/results/`、`data/screenshots/` | 最新答案与历史记录、截图文件与清理。 |
| `feedback/` | 截图、解题成功和答案回放的震动反馈。 |
| `permission/`、`root/` | Android 权限检查、授权流程以及具体的 Root 操作。 |
| `ui/` | `MainActivity` 承接 Android 生命周期与权限，`TortoiseApp` 管理导航。Compose 页面按首页、解答、模型和设置职责组织，主题和通用组件位于 `ui/design/`。 |

默认截图流程从 `VolumeKeyAccessibilityService` 开始，经 `MonitorServiceCommands` 和 `MonitorActions` 交给 `ScreenshotHelper`。`AiProcessingCoordinator` 从已选分工取得调用计划。普通解题使用主模型，配置了二次模型时先提取题面再发送文字，快速解题使用独立的快速模型。`AnswerPrompts` 定义各阶段协议。结果由 `:core:answer` 清理并写入 `LatestResultRepository`，解答页面通过 ViewModel 观察更新。

模型连接和分工以 AES-GCM 加密后原子写入应用的 `noBackupFilesDir`，加密密钥保存在 Android Keystore。界面状态只暴露服务地址、模型列表和分工。平台配置面板使用安全窗口显示密钥输入框。

模型列表通过 `GET /models` 获取。OpenAI 使用 Responses API，千问、DeepSeek 和自定义服务使用 Chat Completions。模型声明的输入模态优先，未声明读图能力的型号会在选择器中标记。 [OpenAI Responses](https://platform.openai.com/docs/api-reference/responses) · [DeepSeek 模型列表](https://api-docs.deepseek.com/zh-cn/api/list-models/) · [千问兼容接口](https://www.alibabacloud.com/help/zh/model-studio/qwen-api-via-openai-chat-completions)

## 常见改动的入口

- 调整答案标签、校验或清理时，在 `core/answer/src/main/kotlin/` 修改实现，在对应的 `src/test/kotlin/` 验证协议和异常输出。模型协议类型与请求实现位于 `ai/model/`。
- 新增用户设置时，在 `UserPreferences` 定义默认值，在 `UserPreferencesRepository` 定义存储键和读取规则。已有的 SharedPreferences 文件名、键名、存储类型和快捷操作值需要兼容已安装版本。
- 调整震动设置页面时，从 `ui/settings/SettingsScreens.kt` 进入。默认值和持久化规则由 `data/settings/` 维护。
- 新增依赖时，把坐标和版本放进 `gradle/libs.versions.toml`，在使用它的模块中引用别名。

模型角色图标的 SVG 源文件位于 `app/src/main/svg/`，Android 对应资源在 `res/drawable/`。服务商品牌标志来自 Lobe Icons，应用内附 MIT 许可。 [Lobe Icons](https://github.com/lobehub/lobe-icons)
