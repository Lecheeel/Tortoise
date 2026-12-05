# 项目结构

`:app` 是 Android 应用模块，包含界面、服务、存储和 DashScope 集成。`:core:answer` 是 Kotlin/JVM 模块，负责答案协议、提取、校验和清理。它可以独立运行测试。模块间的依赖方向为 `:app` → `:core:answer`。

## 应用目录

`app/src/main/java/io/github/lecheeel/tortoise/` 下按职责组织代码。

| 目录 | 职责与入口 |
| --- | --- |
| `accessibility/` | `VolumeKeyAccessibilityService` 识别音量键单击和长按，`FocusedInputEditor` 负责更新当前焦点输入框。 |
| `service/` | `VolumeKeyMonitorService` 管理前台服务生命周期，`MonitorServiceCommands` 发送命令，`MonitorActions` 分发截图和答案快捷操作。 |
| `ai/` | `AiProcessingCoordinator` 编排图片压缩、分析、答案处理、保存和输出。 |
| `ai/qwen/` | `QwenApiClient` 调用 DashScope SDK，`QwenPrompts` 保存各阶段提示词，`QwenModels` 管理模型 ID 和旧值映射。 |
| `data/settings/` | 用户设置的默认值、持久化、校验和观察接口。 |
| `data/results/`、`data/screenshots/` | 最新答案与历史记录、截图文件与清理。 |
| `feedback/` | 截图、解题成功和答案回放的震动反馈。 |
| `permission/`、`root/` | Android 权限检查、授权流程以及具体的 Root 操作。 |
| `ui/` | Activity、按页面组织的 Fragment、ViewModel 和列表适配器。XML 放在 `app/src/main/res/layout/`。 |

默认截图流程从 `VolumeKeyAccessibilityService` 开始，经 `MonitorServiceCommands` 和 `MonitorActions` 交给 `ScreenshotHelper`。截图成功后，`AiProcessingCoordinator` 调用 Qwen，再用 `:core:answer` 处理模型输出。`LatestResultRepository` 保存结果，结果页面通过 ViewModel 观察更新。

## 常见改动的入口

- 调整答案标签、校验或清理时，在 `core/answer/src/main/kotlin/` 修改实现，在对应的 `src/test/kotlin/` 验证协议和异常输出。修改提示词或模型调用时，从 `app` 的 `ai/qwen/` 进入。
- 新增用户设置时，在 `UserPreferences` 定义默认值，在 `UserPreferencesRepository` 定义存储键和读取规则。已有的 SharedPreferences 文件名、键名、存储类型和快捷操作值需要兼容已安装版本。
- 调整震动设置页面时，截图、答案回放、解题成功分别使用 `section_vibration_capture.xml`、`section_vibration_answer.xml` 和 `section_vibration_success.xml`。页面通过 View Binding 访问各区块。
- 新增依赖时，把坐标和版本放进 `gradle/libs.versions.toml`，在使用它的模块中引用别名。
