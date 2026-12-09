# 栖舟

栖舟是一款适用于 Android 8.0 及以上版本的中文 SSH 客户端。可在手机上管理多台服务器的连接配置，使用交互式终端，并通过 SFTP、FTP 或 FTPS 传输文件。

## 界面

| 服务器首页 | 添加服务器 | 应用设置 |
| --- | --- | --- |
| ![栖舟服务器首页](docs/screenshots/home.png) | ![SSH 服务器配置](docs/screenshots/server.png) | ![栖舟应用设置](docs/screenshots/settings.png) |

## 安装与更新

| 渠道 | 安装包 |
| --- | --- |
| [GitHub Releases](https://github.com/nailao11/qizhou/releases) | 正式版发布后，安装包（`.apk`）、SHA-256 校验文件和更新说明随版本提供。 |
| [GitHub Actions](https://github.com/nailao11/qizhou/actions/workflows/android.yml) | 登录 GitHub，在成功构建的 **Artifacts** 中下载 `qizhou-debug`，解压后安装 APK。 |

0.4.0 起，应用进入前台时检查 GitHub Releases 中的最新正式版。两次成功的自动检查至少间隔 24 小时。发现新版时，弹窗显示更新说明，并提供发布页入口。手动检查入口位于「应用设置 → 关于栖舟 → 检查更新」。

覆盖安装要求签名一致。从调试版迁移到正式版前，应另行保存服务器地址、登录凭据和私钥。卸载会清除应用的本地数据。

## 终端与文件管理

栖舟可保存多份服务器配置，同时使用一个 SSH 终端。SSH 支持密码和私钥认证，可选择加密保存凭据。首次连接 SSH 或 SFTP 服务器时，应通过可信渠道核对界面显示的 SHA-256 主机指纹。

终端支持中文输入、剪贴板、快捷键、后台连接和断线重连。服务器安装 `tmux` 后，可在连接配置中启用「断线后恢复终端」，重新连接后继续原会话。后台连接受 Android 系统及设备省电策略影响。

| 协议 | 默认端口 | 用途 |
| --- | ---: | --- |
| SSH | 22 | 交互式终端 |
| SFTP | 22 | 通过 SSH 传输文件 |
| FTP | 21 | 明文传输登录凭据和文件 |
| 显式 FTPS | 21 | 建立连接后协商 TLS |
| 隐式 FTPS | 990 | 建立连接时使用 TLS |

文件管理支持浏览目录、新建文件夹、重命名和批量传输。批量删除支持文件和空目录。FTPS 连接要求证书受系统信任，且与连接的主机名匹配。

应用设置可调整终端字号、快捷键栏和文件排序，也可设置新服务器的默认心跳间隔和凭据保存选项。

## 本地构建

构建环境为 JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0。在仓库根目录运行单元测试、Lint 检查并生成调试包：

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

输出文件为 `app/build/outputs/apk/debug/app-debug.apk`。版本变更见[更新记录](CHANGELOG.md)，问题反馈、测试和发布步骤见[贡献指南](CONTRIBUTING.md)。

## 许可证

栖舟当前采用 [GNU GPLv3](LICENSE)。终端组件及第三方依赖的许可声明见 [licenses/](licenses/)。
