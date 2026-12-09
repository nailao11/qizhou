# 贡献指南

## 问题反馈

报告连接、终端或文件传输问题时，请附应用版本、Android 版本、连接协议、复现步骤、预期结果和实际结果。日志或截图中涉及的密码、私钥和非公开服务器地址应先移除。

## 提交与验证

在仓库根目录运行：

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

涉及界面或设备行为的改动，应在拉取请求中注明验证所用的 Android 版本和操作步骤。Android 工作流在拉取请求或手动运行时，会在模拟器中截取服务器首页、添加服务器页和设置页。截图保存在 `qizhou-screenshots` 构建产物中。

## 正式版发布

1. 递增 `app/build.gradle` 中的 `versionCode` 并更新 `versionName`。在 `CHANGELOG.md` 中用同一版本号建立二级标题。
2. 从目标提交的 **Android release build** 工作流下载 `qizhou-release-unsigned`。解压后，在持有发布密钥的本地环境使用 Android Build Tools 的 `apksigner` 签名并验证 APK。
3. 使用同一提交创建 `v<versionName>` 正式版。附件应包含 `qizhou-v<versionName>.apk` 及对应的 `.sha256` 文件。发布说明取自更新记录中的对应版本。
4. 核对发布页的附件与本地校验值。有上一正式版时，验证更新提示和覆盖安装。

发布密钥由维护者离线保管。后续正式版本须沿用首次发布的签名证书。
