# 贡献指南

提交改动前，执行 `./gradlew testDebugUnitTest lintDebug assembleDebug`。界面或设备行为有变动时，在 PR 中写明验证过的 Android 版本和操作步骤。

提交问题时请注明应用版本、Android 版本、连接协议和复现步骤。发布日志或截图前，删除凭据、私钥及不宜公开的服务器信息。

## 发布 Android 正式版

首次发布时，由维护者在自己的电脑上通过 Android Studio 的 Generate Signed App Bundle or APK 创建并备份 release keystore。在 GitHub 的 release 环境中设置 ANDROID_KEYSTORE_BASE64（密钥库文件的 Base64）、ANDROID_STORE_PASSWORD、ANDROID_KEY_ALIAS 和 ANDROID_KEY_PASSWORD。后续版本使用同一把密钥。

1. 递增 app/build.gradle 的 versionCode，更新三段式 versionName，并在 CHANGELOG.md 写同名二级标题和用户可读的更新说明。
2. 在通过检查的提交上创建并推送对应标签，例如版本 0.4.0 使用 v0.4.0。
3. Signed Android release 工作流会测试、构建、签名、验证，并在 GitHub Releases 发布 APK、SHA-256 文件和该版本的说明。打开发布页核对附件，再用上一正式版验证覆盖安装。

Android 工作流会在 PR 或手动运行时，在干净的模拟器上截取首页、添加服务器和设置页面。截图位于 qizhou-screenshots 构建产物。
