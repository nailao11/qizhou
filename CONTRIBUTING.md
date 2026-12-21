# 开发与发布

## 缺陷报告

记录应用版本、系统版本、协议、复现步骤和预期结果。日志与截图需移除主机地址、用户名和凭据。

## 验证

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
./gradlew testReleaseUnitTest lintRelease assembleRelease
```

Android 工作流在 API 30 和 36 模拟器上执行界面检查，截图分别归档为 `qizhou-screenshots-30` 和 `qizhou-screenshots-36`。

## 发布

版本号、构建号与 CHANGELOG 同步更新。Release 构建产出未签名 APK，签名密钥离线保管。发布工作流校验构建来源、文件摘要与签名证书，合并后生成版本标签及发布附件。
