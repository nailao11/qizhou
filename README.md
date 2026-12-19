# 栖舟

Android SSH 客户端，支持 SFTP、FTP 和 FTPS 文件传输。最低系统版本为 Android 8.0。

[下载正式版](https://github.com/nailao11/qizhou/releases/latest) · [更新记录](CHANGELOG.md) · [问题跟踪](https://github.com/nailao11/qizhou/issues)

| 服务器 | 服务器详情 | 连接配置 |
| --- | --- | --- |
| ![服务器列表](docs/screenshots/servers.png) | ![服务器详情](docs/screenshots/detail.png) | ![连接配置](docs/screenshots/server.png) |

| 应用设置 | 终端设置 | 关于栖舟 |
| --- | --- | --- |
| ![应用设置](docs/screenshots/settings.png) | ![终端设置](docs/screenshots/terminal-preview.png) | ![关于栖舟](docs/screenshots/about.png) |

| SSH 终端 | 会话管理 | 安全与数据 |
| --- | --- | --- |
| ![SSH 终端](docs/screenshots/terminal.png) | ![会话管理](docs/screenshots/sessions.png) | ![安全与数据](docs/screenshots/security.png) |

| SFTP 文件管理 | 终端字号 | 松青主题 |
| --- | --- | --- |
| ![SFTP 目录](docs/screenshots/files.png) | ![终端字号](docs/screenshots/font-size.png) | ![松青主题](docs/screenshots/theme.png) |

| 云白主题 | 断开确认 | 终端配色 |
| --- | --- | --- |
| ![云白主题](docs/screenshots/light.png) | ![断开确认](docs/screenshots/disconnect.png) | ![终端配色](docs/screenshots/palette.png) |

## 功能

- **服务器**　服务器详情、配置复制、分组检索、收藏置顶、密码与私钥认证、凭据加密存储。
- **终端**　多会话 SSH、会话命名、双指缩放、历史搜索与定位、中文输入、组合键、剪贴板、后台连接及 tmux 会话恢复。
- **文件**　逐级返回、目录搜索、隐藏文件过滤、排序、批量传输及进度显示。
- **外观**　石墨蓝、松青、纯黑、云白或跟随系统。终端配色与字号独立设置。
- **安全与数据**　管理受信任的主机指纹，支持屏幕保护和连接配置迁移。

## 连接

| 协议 | 默认端口 | 用途 |
| --- | ---: | --- |
| SSH | 22 | 交互式终端 |
| SFTP | 22 | 通过 SSH 传输文件 |
| FTP | 21 | 明文传输登录凭据和文件 |
| 显式 FTPS | 21 | 建立连接后协商 TLS |
| 隐式 FTPS | 990 | 建立连接时使用 TLS |

SSH 和 SFTP 首次连接时需核对主机指纹。FTPS 校验服务器证书及主机名。FTP 不加密凭据和文件内容。

## 会话与配置

隐藏标题栏时，使用系统返回或点按工具栏的「显示标题栏」即可恢复。返回首页会保留连接，断开操作仅结束当前会话。需要向远端发送 Esc 时使用终端快捷键或外接键盘。未启用 tmux 恢复的 SSH 连接可在会话管理中打开同一服务器的第二个会话。

文件管理按返回键依次退出多选、清除搜索并返回上级目录。右上角可直接退出文件管理。

「安全与数据」导出的 JSON 包含服务器地址、用户名、分组、收藏和连接参数。文件为明文，不包含密码、私钥或主机指纹。单个文件上限为 500 条、1 MiB。导入前可查看新增、重复与无效记录数量。重复项支持跳过、保留副本或更新连接参数，新增连接需要重新认证。

## 安装与更新

GitHub Releases 提供正式版 APK、SHA-256 校验文件和 `qizhou-update.json`。应用优先读取版本清单，清单不可用时查询 GitHub API，再通过正式发布页核对版本。覆盖安装要求签名一致。启动检查仅在发现可安装的新版本时提醒，成功检查的间隔为 24 小时。手动检查位于「应用设置 → 关于栖舟」。

应用内下载完成后核对 SHA-256、包名、版本和签名。安装由 Android 系统确认，也可从 GitHub Releases 手动下载。

## 构建

JDK 17 · Android SDK 35 · Build Tools 35.0.0

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

[贡献指南](CONTRIBUTING.md) · [GPL v3](LICENSE) · [第三方许可](licenses/)
