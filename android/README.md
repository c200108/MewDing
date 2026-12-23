# 萌叮 Android 端

Kotlin + Jetpack Compose，单模块。最低 Android 10（API 29），目标 Android 15（API 35），仅 arm64-v8a。

项目结构、技术选型和更新机制见[架构说明](../docs/architecture.md)。

## 构建限制

本仓库不包含美术、音乐、场景资源，也不包含 Unity 场景库和正式签名，因此**不能直接编译出完整的应用**。源码用于阅读和讨论。

维护者在完整工程里构建时，需要 JDK 17、Android SDK（路径写在 `local.properties` 的 `sdk.dir`）和 `app/libs/` 下的 Unity 场景库：

```bash
./gradlew testDebugUnitTest   # 单元测试
./gradlew assembleRelease     # 正式安装包，输出在 app/build/outputs/apk/release/
```

Gradle 已经配置了国内镜像。

## 约定

- 所有改数据的操作都走 `logic/Actions.kt`，界面里不直接写存储。
- `assets/pets/` 由美术工程导出，不手工修改。
- 新增第三方库或网络请求时，同步更新应用内隐私政策、`docs/legal/privacy.html` 和[第三方许可](../docs/third-party-licenses.md)。
- 签名文件和密码不进版本库。每一版都用同一份签名，否则用户无法覆盖安装。
- 发版步骤见[发布规范](../docs/release-guide.md)。
