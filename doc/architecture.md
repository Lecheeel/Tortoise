# 运行架构

Gradle 模块、包职责和源集见[项目结构](project-structure.md)。本文说明音量键、截图解题、结构化题目和 Xposed 回填的运行链路。

## 01 · 输入与快捷动作

用户可以在设置中选择 Accessibility、Root `getevent` 或 libXposed API 102。前两种沿用主应用进程和无障碍能力。API 102 模块注入 `system_server` 并 Hook `PhoneWindowManager.interceptKeyBeforeQueueing`。只有用户选中 Xposed 模式、监控服务运行且设备未锁定时才拦截音量键。

系统模块通过 `XposedBridgeProvider` 转发键值和按下/释放状态。Provider 只接受系统 UID 的输入查询与事件派发，题目和回执只接受预置宿主包名。主服务共享点击、长按状态机和快捷动作配置。服务未运行或事件转发失败时，系统 Hook 保留原按键行为。

Root 监听器只读取 Linux 输入事件，不能单独抑制 Android 系统音量面板。Root 模式继续由无障碍按键过滤器消费事件。Xposed 模式不依赖无障碍消费音量键。

## 02 · 截图和结构化题目

现有截图链路由主应用调用 Root 截图、模型和答案历史。自有学习页面走结构化链路，不调用截图接口。

1. `:fixture:learning` 暴露一个纯 JSON 题目快照，含题目 ID、题型、选项 ID 和题干。
2. fixture 专用 Xposed 适配器在页面恢复时读取快照，并通过 ContentProvider 注册当前题目。
3. 用户按快捷键后，主应用读取注册题目，使用选定主模型或快速模型发送文本请求。
4. 模型响应必须能解析为完整的 `AnswerSet`。答案 ID、题型和值与题目选项不匹配时作为响应错误处理。
5. Xposed 适配器接收答案并更新 fixture 中支持的控件，回读控件值后提交 `FillReceipt`。
6. 主应用把结构化答案、文本结果和回执关联到同一请求 ID，结果页展示回读成功数与失败数。

题目、答案和回执协议位于 `:core:question`。该模块只依赖 Kotlin/JVM 和 Kotlin Serialization。主应用持有模型凭据和请求，fixture 不接收 Key。

## 03 · 模型与本地凭据

`ModelSettingsRepository` 管理服务商地址、Key、模型目录与角色选择。Key 通过 AES-GCM 加密后保存在应用私有 `noBackupFilesDir`，加密密钥由 Android Keystore 管理。UI 状态、Debug API 响应与普通日志不暴露 Key。

截图主模型可读取图像。截图二次模型接收前一阶段提取的文字。结构化页面已提供题面文本，解题过程只向配置的主模型或快速模型发送 JSON 题目内容。模型响应由 `ModelGateway` 解析，再由对应题目或答案协议校验。

## 04 · 回填与结果

复制、Root 输入、Xposed 页面回填和震动是不同输出配置。结构化回填的状态按 `requestId` 关联题目、模型答案和宿主回执。

宿主报告的 `applied` 表示操作接口接受的写入数，`verified` 表示回读得到的匹配数，失败项附带题目 ID 和原因。模型请求成功不会被当作回填成功。`LatestResultRepository` 保存结构化答案和回执，纯截图结果保持既有历史结构。

## 05 · Debug API 与 Release

`app/src/debug/` 提供 ADB HTTP Debug API，服务通过 Android LocalSocket 工作并使用 `adb forward` 访问。Debug 路由可以读取 Hook 状态、按键事件、结构化题目、答案及填充回执，并可用合成答案验证 IPC 数据通路。API 不监听设备网络接口。

主应用 Release 不包含 Debug 服务或路由。正式主 APK 限制为 `arm64-v8a`，启用 R8 和资源收缩。Release 工作流从 GitHub Actions Secrets 读取签名材料并单独构建 Xposed 模块 APK。模型 API Key 由用户在设备上配置，不进入 APK。

API 102 入口元数据和 Hook 生命周期遵循 [libXposed 官方 API 参考](https://libxposed.github.io/api/io/github/libxposed/api/package-summary.html)。
