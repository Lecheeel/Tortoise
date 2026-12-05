# Tortoise

Tortoise 是一款 Android 解题与题目回填工具，支持截图解题和宿主应用提供的结构化题目读取。模型请求使用用户在设备上配置的服务商和 API Key。

## 使用要求

- Android 11 或更高版本。
- 截图流程需要 Root 和文件访问权限。Accessibility 和 Root `getevent` 是可选的音量键方案。
- API 102 系统音量键方案需要 Root、兼容 libXposed API 102 的框架，并在作用域中启用 `system`。
- 结构化回填需要安装并启用 Tortoise Xposed 模块。当前自有合成页面适配器位于 `:fixture:learning`，用于模拟读题、答案处理、回填和字段回读。
- 用户在模型设置中配置服务商地址、API Key 和主模型。Key 通过 Android Keystore 加密保存在本机，不内置在 APK 中。

## 功能

支持千问、DeepSeek、OpenAI 和兼容 OpenAI Chat Completions API 的自定义服务。连接后可发现模型目录，并分配主模型、二次模型和快速模型。

截图模式向模型发送屏幕图像。结构化题目模式从页面适配器读取题型、题干、选项和值，不需要截图。输出可复制、输入焦点或通过 Xposed 宿主适配器填写。结构化回执按尝试写入、实际回读和失败原因保存到结果记录。

## 输入方式

- Accessibility Service 读取并消费系统音量键。
- Root `getevent` 读取原始按键并由 Accessibility Service 阻止系统音量面板。
- Xposed 系统 Hook 在 Android 音量策略处理按键前接管事件。锁屏期间按键继续交给系统。

libXposed API 102 模块参考[官方 API 文档](https://libxposed.github.io/api/io/github/libxposed/api/package-summary.html)。

## 构建和验证

使用项目 Gradle Wrapper、JDK 17、Android SDK Platform 37.1 和 Build-Tools 37.0.0。运行 JVM 测试及 Debug APK 构建：

```powershell
.\gradlew.bat :core:answer:test :core:question:test :app:testDebugUnitTest :app:assembleDebug :xposed:assembleDebug :fixture:learning:assembleDebug
```

构建优化后的 Release APK：

```powershell
.\gradlew.bat :app:testReleaseUnitTest :app:assembleRelease :xposed:assembleRelease :app:lintDebug
```

主应用 Release 开启 R8 和资源收缩，并限定 `arm64-v8a`。Xposed 模块是独立 APK。GitHub Release 工作流通过 Actions Secrets 读取签名文件和签名凭据。

目录和依赖边界见[项目结构](doc/project-structure.md)，运行数据流见[架构说明](doc/architecture.md)。

## Debug API

Debug APK 提供 ADB LocalSocket HTTP API，不监听设备网络接口。连接多台设备时为每条 ADB 命令添加 `-s <serial>`。

```powershell
adb shell am start-foreground-service -n io.github.lecheeel.tortoise/.debug.DebugBridgeService
adb forward tcp:18766 localabstract:tortoise-debug
$debugUrl = 'http://127.0.0.1:18766/v1'
Invoke-RestMethod "$debugUrl/status"
Invoke-RestMethod "$debugUrl/models"
Invoke-RestMethod "$debugUrl/results"
Invoke-RestMethod "$debugUrl/diagnostics/volume"
Invoke-RestMethod "$debugUrl/diagnostics/xposed"
```

| 请求 | 用途 |
| --- | --- |
| `GET /v1/status` | 读取权限、监控服务、结果和历史状态。 |
| `GET /v1/models` | 读取服务商目录、验证状态和模型分配。 |
| `GET /v1/diagnostics/volume` | 读取按键计数、输入模式与快捷动作。 |
| `GET /v1/diagnostics/xposed` | 读取系统 Hook、宿主 Hook 和服务状态。 |
| `PUT /v1/preferences/volume-input-mode` | 切换 `ROOT`、`AUTO`、`ACCESSIBILITY` 或 `XPOSED`。 |
| `PUT /v1/preferences/structured-fill-mode` | 切换 `OFF` 或 `XPOSED` 结构化页面回填。 |
| `POST /v1/fixture/question` | 注册合成题目 JSON，用于模拟无截图读题。 |
| `POST /v1/fixture/solve` | 使用当前配置模型处理已注册题目。 |
| `POST /v1/fixture/answer` | 用指定答案模拟模型响应。 |
| `POST /v1/fixture/receipt` | 提交合成字段回读回执。 |
| `GET /v1/fixture/status` | 读取当前题目、答案、状态和回执。 |
| `DELETE /v1/fixture/state` | 清除本地合成题目、答案和回执状态。 |
| `DELETE /v1/results/latest`、`DELETE /v1/results/history` | 清除最近结果或历史记录。 |
| `POST /v1/providers/check` | 使用设备上的已有配置检查模型目录请求。 |

题目示例：

```json
{"requestId":"fixture-1","title":"Local fixture","questions":[{"id":"q1","type":"SINGLE_CHOICE","stem":"What is 5 + 7?","options":[{"id":"A","text":"10"},{"id":"B","text":"12"}]},{"id":"q2","type":"FILL_IN_BLANK","stem":"The capital of France"}]}
```

答案和回执示例：

```json
{"requestId":"fixture-1","answers":[{"questionId":"q1","values":["B"]},{"questionId":"q2","values":["Paris"]}]}
```

```json
{"requestId":"fixture-1","attempted":2,"applied":2,"verified":2,"failures":[],"appliedQuestionIds":["q1","q2"],"verifiedQuestionIds":["q1","q2"]}
```

停止 Debug 服务并移除端口转发：

```powershell
adb shell am stopservice -n io.github.lecheeel.tortoise/.debug.DebugBridgeService
adb forward --remove tcp:18766
```

Debug API、模拟题目和 Debug 服务只进入 Debug variant。正式发布前检查合并 Manifest 与 APK DEX。

## 开发文档

- [项目结构与模块边界](doc/project-structure.md)
- [运行架构](doc/architecture.md)
- [千问模型文档](doc/doc_qwen3.7-max.md)

## 致谢

千问、DeepSeek 和 OpenAI 图标来自 [Lobe Icons](https://github.com/lobehub/lobe-icons)，许可文件位于 `app/src/main/assets/licenses/`。
