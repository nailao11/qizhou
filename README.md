# 栖舟

栖舟是一款 Android SSH 客户端，支持同时连接多台服务器，也可以通过 SFTP、FTP 和 FTPS 管理远程文件。适用于 Android 8.0 及以上版本。

[下载正式版](https://github.com/nailao11/qizhou/releases/latest) · [更新记录](CHANGELOG.md) · [反馈问题](https://github.com/nailao11/qizhou/issues)

## 快速开始

1. 在「服务器」页点右上角的加号，填写主机地址、端口和用户名，选择密码或私钥登录。
2. 点「保存并连接」。首次连接时，先向服务器管理员核对主机指纹，再确认信任。
3. 从终端返回首页后，连接仍会保留。点「继续会话」回到上次使用的终端，或在「会话」页切换连接。

| 服务器 | 会话 | 服务器详情 |
| --- | --- | --- |
| ![服务器首页](docs/screenshots/servers.png) | ![会话列表](docs/screenshots/session-list.png) | ![服务器详情](docs/screenshots/detail.png) |

| SSH 终端 | 文件管理 | 设置 |
| --- | --- | --- |
| ![SSH 终端](docs/screenshots/terminal.png) | ![SFTP 目录](docs/screenshots/files.png) | ![应用设置](docs/screenshots/settings.png) |

| 深色模式 | 浅色模式 | 主题与配色 |
| --- | --- | --- |
| ![深色服务器配置](docs/screenshots/dark-actions.png) | ![浅色服务器配置](docs/screenshots/light-actions.png) | ![选择主题和强调色](docs/screenshots/light.png) |

## 日常使用

- **服务器**　点卡片查看详情或直接连接，长按打开管理菜单。支持按「全部」「已收藏」与分组筛选，搜索支持名称、分组、地址和用户名。
- **会话**　点已连接的会话进入终端。服务运行期间会保留最近断开的连接记录，点「重连」即可重新登录。如果服务器已安装 tmux，可在编辑服务器时勾选「断线恢复」，重新连接后继续上次的终端会话。
- **终端**　支持双指调整字号、搜索历史输出、一键回到最新输出和发送组合键。内置六套含 16 色 ANSI 调色板的终端配色。隐藏标题栏后，按系统返回键即可恢复。要向远端发送 Esc，请使用快捷键栏或外接键盘。
- **文件**　支持路径面包屑跳转、目录内搜索、按名称或大小排序、显示隐藏文件和批量传输。返回键会依次退出多选、清除搜索、返回上级目录。
- **外观**　在「设置 → 界面主题」中选择主题和强调色，也可以关闭双列卡片。屏幕较窄或系统字号较大时，首页自动改用单列。终端配色和字号可以单独设置。

## 连接协议

| 协议 | 默认端口 | 用途 |
| --- | ---: | --- |
| SSH | 22 | 交互式终端 |
| SFTP | 22 | 通过 SSH 传输文件 |
| FTP | 21 | 明文传输登录凭据和文件 |
| 显式 FTPS | 21 | 建立连接后协商 TLS |
| 隐式 FTPS | 990 | 建立连接时使用 TLS |

SSH 和 SFTP 首次连接时需核对主机指纹。FTPS 校验服务器证书及主机名。FTP 不加密凭据和文件内容。

## 迁移配置

「安全与数据」导出的 JSON 包含服务器地址、用户名、分组、收藏和连接参数。文件为明文，不包含密码、私钥或主机指纹。单个文件上限为 500 条、1 MiB。导入前可查看新增、重复与无效记录数量。重复项支持跳过、保留副本或更新连接参数，新增连接需要重新认证。

## 安装与更新

从 [GitHub Releases](https://github.com/nailao11/qizhou/releases/latest) 下载 APK。已安装正式版的用户可在「设置 → 关于栖舟 → 检查更新」手动检查。开启启动检查后，两次成功检查至少间隔 24 小时，手动检查不受此限制。若应用显示的版本与发布页不一致，可从对应正式版下载 APK 覆盖安装，无需卸载。

应用通过 GitHub Releases 获取版本信息，下载完成后校验 SHA-256、包名、版本和签名。安装会中断当前连接，建议先保存工作。GitHub Actions 里的调试包使用不同的签名，无法直接覆盖正式版。

## 构建

JDK 17 · Android SDK 35 · Build Tools 35.0.0

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

[贡献指南](CONTRIBUTING.md) · [GPL v3](LICENSE) · [第三方许可](licenses/)
