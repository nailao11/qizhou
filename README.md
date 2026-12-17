# 栖舟

Android SSH 客户端，支持 SFTP、FTP 和 FTPS 文件传输。最低系统版本为 Android 8.0。

[下载正式版](https://github.com/nailao11/qizhou/releases/latest) · [更新记录](CHANGELOG.md) · [问题跟踪](https://github.com/nailao11/qizhou/issues)

| 服务器 | 连接配置 | 应用设置 |
| --- | --- | --- |
| ![服务器首页](docs/screenshots/home.png) | ![连接配置](docs/screenshots/server.png) | ![应用设置](docs/screenshots/settings.png) |

| 界面主题 | 终端预览 | 关于栖舟 |
| --- | --- | --- |
| ![松青主题](docs/screenshots/theme.png) | ![终端设置](docs/screenshots/terminal-preview.png) | ![关于栖舟](docs/screenshots/about.png) |

## 功能

- **服务器**　多配置管理、搜索、收藏置顶、密码与私钥认证、凭据加密存储。
- **终端**　单会话 SSH、中文输入、组合键、剪贴板、后台连接及 tmux 会话恢复。
- **文件**　目录导航、排序、新建目录、重命名、批量传输及删除。
- **外观**　石墨蓝、松青、纯黑三种配色，支持终端字号预览及快捷键栏设置。

## 连接

| 协议 | 默认端口 | 用途 |
| --- | ---: | --- |
| SSH | 22 | 交互式终端 |
| SFTP | 22 | 通过 SSH 传输文件 |
| FTP | 21 | 明文传输登录凭据和文件 |
| 显式 FTPS | 21 | 建立连接后协商 TLS |
| 隐式 FTPS | 990 | 建立连接时使用 TLS |

SSH 和 SFTP 首次连接时需核对主机指纹。FTPS 校验服务器证书及主机名。FTP 不加密凭据和文件内容。

## 安装与更新

正式版 APK 与 SHA-256 校验文件发布于 GitHub Releases。覆盖安装要求签名一致。启动检查仅在发现可安装的新版本时提醒，成功检查的间隔为 24 小时。手动检查位于「应用设置 → 关于栖舟」。

## 构建

JDK 17 · Android SDK 35 · Build Tools 35.0.0

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

[贡献指南](CONTRIBUTING.md) · [GPL v3](LICENSE) · [第三方许可](licenses/)
