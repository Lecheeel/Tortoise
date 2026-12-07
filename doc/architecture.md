# 运行架构

Gradle 模块、包职责和源集见[项目结构](project-structure.md)。本文说明音量键、截图解题、结构化题目和 Xposed 回填的运行链路。

## 01 · 输入与快捷动作

音量键由 Xposed 模块接管。支持 libXposed API 102 的框架在系统作用域启用 Tortoise 后，模块在 `system_server` Hook `PhoneWindowManager.interceptKeyBeforeQueueing`。应用入口核验框架服务连接、系统作用域和当前版本在本次开机中成功安装 Hook 的回报。

系统模块通过 `XposedBridgeProvider` 转发键值和按下/释放状态。Provider 仅接受系统 UID 转发的按键。服务暂停、设备锁屏、该键没有绑定快捷动作或转发失败时，保留系统音量行为。

设置可配置两个音量键的点击、长按动作和长按阈值。截图链路继续调用 Root，无障碍服务继续提供焦点文本编辑。

## 02 · 截图和结构化题目

现有截图链路由主应用调用 Root 截图、模型和答案历史。自有学习页面走结构化链路，不调用截图接口。

1. `:fixture:learning` 暴露一个纯 JSON 题目快照，含题目 ID、题型、选项 ID 和题干。
2. fixture 专用 Xposed 适配器在页面恢复时注册题目并订阅答案。页面暂停或宿主进程退出时，停止使用该页面的题目。
3. 用户按快捷键后，主应用读取注册题目，使用选定主模型或快速模型发送文本请求。
4. 模型响应必须能解析为完整的 `AnswerSet`。答案 ID、题型和值与题目选项不匹配时作为响应错误处理。
5. 回填开启后，Xposed 适配器更新 fixture 中支持的控件并提交 `FillReceipt`。同一页可以在答完后再打开回填。
6. 主应用把结构化答案、文本结果和回执关联到同一请求 ID，结果页展示回读成功数与失败数。

题目、答案和回执协议位于 `:core:question`。该模块只依赖 Kotlin/JVM 和 Kotlin Serialization。主应用持有模型凭据和请求，fixture 不接收 Key。

## 03 · 模型与本地凭据

`ModelSettingsRepository` 管理服务商地址、Key、模型目录与角色选择。Key 通过 AES-GCM 加密后保存在应用私有 `noBackupFilesDir`，加密密钥由 Android Keystore 管理。UI 状态、Debug API 响应与普通日志不暴露 Key。

截图主模型可读取图像。截图二次模型接收前一阶段提取的文字。结构化页面已提供题面文本，解题过程只向配置的主模型或快速模型发送 JSON 题目内容。模型响应由 `ModelGateway` 解析，再由对应题目或答案协议校验。

思考深度默认自动，沿用模型的服务商默认配置。手动档位可用于截图和结构化请求，按模型映射到 `thinking_budget` 或推理强度。自定义兼容服务继续沿用现有请求字段。

## 04 · 回填与结果

复制、Root 输入、Xposed 页面回填和震动是不同输出配置。结构化回填的状态按 `requestId` 关联题目、模型答案和宿主回执。

宿主报告的 `applied` 表示操作接口接受的写入数，`verified` 表示回读得到的匹配数，失败项附带题目 ID 和原因。模型请求成功不会被当作回填成功。`LatestResultRepository` 保存结构化答案和回执，纯截图结果保持既有历史结构。

## 05 · Debug API 与 Release

`app/src/debug/` 提供 ADB HTTP Debug API，服务通过 Android LocalSocket 工作并使用 `adb forward` 访问。Debug 路由可以读取 Hook 状态、按键事件、结构化题目、答案及填充回执，并可用合成答案验证 IPC 数据通路。API 不监听设备网络接口。

Release 工作流使用 GitHub Actions Secrets 签名一个 `arm64-v8a` APK。包内包括主应用和可选激活的 Xposed 模块，启用 R8 和资源收缩。Debug 服务和路由仅进入 Debug 构建。

API 102 入口元数据和 Hook 生命周期遵循 [libXposed 官方 API 参考](https://libxposed.github.io/api/io/github/libxposed/api/package-summary.html)。
