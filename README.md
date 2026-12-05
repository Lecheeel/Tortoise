# Tortoise

Tortoise 是一款 Android 截图解题应用。默认按一下音量下键即可截图，并用 `qwen4-max` 识别题目、生成答案。应用支持查看历史答案、复制到剪贴板和设置震动反馈。

## 名字的由来

Tortoise 取自《瑞克和莫蒂》第 3 季第 8 集《Morty’s Mind Blowers》里的 **Truth Tortoise**（真理龟）。Morty 与它对视一眼，就突然知道了一切。「看一眼就知道答案」也是这款应用名字的由来。[剧集出处](https://nc.inverse.com/article/36527-rick-and-morty-season-3-episode-8-morty-s-mind-blowers-interdimensional)

> Daed si luap, eltaeb a mi

倒过来读就是 “I’m a Beatle, Paul is dead.” 这是剧里拿披头士乐队的「Paul is dead」传闻开的玩笑。[真理龟词条](https://rickandmorty.fandom.com/wiki/Truth_Tortoise)

## 安装与配置

- Android 11 或更高版本。截图需要 Root 权限，音量键快捷操作需要启用 Tortoise 的无障碍服务。
- 应用包名为 `io.github.lecheeel.tortoise`。Android 会将 Tortoise 作为独立应用安装，请在新应用中重新授权和配置。已有截图仍可在原来的目录查看，新截图保存到共享存储的 `Tortoise/Screenshots`。
- 本地构建时，在项目根目录的 `local.properties` 配置 `DASHSCOPE_API_KEY`。使用 DashScope 专属工作空间时，同时设置 `DASHSCOPE_BASE_URL` 为对应的 `/api/v1` 地址。

## 本地开发

用 JDK 17 或更高版本运行 Gradle，并在 Android Studio 的 SDK Manager 安装 Android SDK Platform 37.1 和 Build-Tools 37.0.0。在项目根目录运行以下命令构建 Debug APK 并执行单元测试。

```powershell
.\gradlew.bat :core:answer:test :app:testDebugUnitTest :app:assembleDebug
```

Debug APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。连接测试设备或启动模拟器后，可用 `.\gradlew.bat :app:connectedDebugAndroidTest` 运行 Android 设备测试。

用 `.\gradlew.bat :app:lintDebug` 生成 Android Lint 报告，报告位于 `app/build/reports/lint-results-debug.html`。当前项目仍有 `MissingTranslation` 条目。

模块职责、截图到答案的调用链和各类改动的入口见[开发文档](doc/architecture.md)。

### 构建 Release APK

在 `local.properties` 中配置 `RELEASE_STORE_FILE`、`RELEASE_STORE_PASSWORD`、`RELEASE_KEY_ALIAS` 和 `RELEASE_KEY_PASSWORD`，然后运行：

```powershell
.\gradlew.bat :app:assembleRelease
```

签名 APK 会生成在 `app/build/outputs/apk/release/app-release.apk`。
