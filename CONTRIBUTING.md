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

### 签名配置

首次发版前，使用 Android Studio 创建发布密钥库并离线备份。在 GitHub 仓库的 `release` 环境中配置以下 Secrets。后续正式版沿用同一签名密钥。

| 名称 | 内容 |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | 经 Base64 编码的密钥库文件 |
| `ANDROID_STORE_PASSWORD` | 密钥库密码 |
| `ANDROID_KEY_ALIAS` | 签名密钥别名 |
| `ANDROID_KEY_PASSWORD` | 签名密钥密码 |

### 版本与发布

1. 递增 `app/build.gradle` 中的 `versionCode`，并设置三段式 `versionName`。
2. 在 `CHANGELOG.md` 中添加与 `versionName` 完全一致的二级标题，例如 `## 0.4.0`。该节正文将作为 GitHub Release 的更新说明，并展示在应用的更新弹窗中。
3. 在通过检查的提交上创建并推送对应标签，例如 `v0.4.0`。标签触发 `Signed Android release` 工作流，执行测试、Lint、构建和签名校验。
4. 在发布页核对 APK、SHA-256 校验文件和更新说明。有上一正式版时，验证应用内更新提示及覆盖安装。
