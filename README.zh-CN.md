# tyba

[English](README.md) · [Português (Brasil)](README.pt-BR.md) · 简体中文

一个集视频、直播、播客、漫画和图书于一体的应用。它本身不带任何内容来源：来源由签名扩展提供：官方仓库（你自己的服务器和公有领域媒体）已预先添加，你也可以添加其他仓库。支持 Android、Linux、Windows 和 macOS，使用 Kotlin 和 Compose Multiplatform 开发。

- 按时间排序的订阅动态，支持分组和筛选，没有推荐算法。
- 播放器支持章节、片段跳过、播放队列、后台音频和画中画，另有漫画和图书阅读器。
- 支持下载，并可选择自动存档你看过的内容。
- 你的设备之间直接同步，无需服务器。无需账号，没有遥测。
- 界面支持英语、巴西葡萄牙语和简体中文：默认跟随系统语言，也可以在 设置 › 语言 中选择。

## 安装

每个版本都为各平台提供安装包：

| 平台 | 安装包 |
|---|---|
| Android 10+ | `tyba-<版本>-android.apk`，或与你设备 ABI 对应的 APK |
| Linux | `tyba-<版本>-linux-x64.flatpak`（`flatpak install --user tyba-*.flatpak`） |
| Windows 10+（x64） | `.msi` 安装程序，或便携版 `.zip` |
| macOS 11+ | 包含 `Tyba.app` 的 `.tar.gz`，有 Apple 芯片和 Intel 两个版本。播放需要 Homebrew 的 mpv：`brew install mpv` |

Windows 和 macOS 的安装包没有签名，首次打开时系统会弹出警告。

## 扩展

官方仓库已在 设置 › 扩展 › 仓库 中；可在那里添加其他仓库。也可以在“手动安装”中自行安装：选择包含 `manifest.json` 和 `.js` 包的 `.zip`、`.jar`、`.tar` 或 `.tar.gz` 文件，或直接粘贴两者。手动安装的扩展没有签名，也不会自动更新（[ADR 0009](docs/adr/0009-manual-install.md)）。

## 构建

需要 JDK 25 和 Android SDK（在 `local.properties` 中设置 `sdk.dir`）。

```sh
./gradlew :desktopApp:run             # 桌面应用
./gradlew :androidApp:assembleDebug   # APK 位于 androidApp/build/outputs/apk/debug
sh scripts/package/flatpak.sh                 # 构建、安装并运行 Flatpak（--bundle 输出 build/tyba.flatpak）
sh scripts/package/portable.sh                # Windows 和 macOS 安装包，输出到 build/portable
```

构建 Flatpak 需要 `org.flatpak.Builder` 以及 `org.freedesktop.Platform//26.08` 和 `Sdk//26.08` 运行时。构建 Windows MSI 需要 `msitools`（`wixl`）和 ImageMagick。

`./gradlew :harness:installDist` 会构建 `tyba-harness`，用于录制和回放扩展的 HTTP 流量，并为仓库的 `index.json` 签名。

## 文档

文档为英文。

- [PRD](docs/PRD.md)：应用的功能和不包含的内容。
- [ADR](docs/adr/README.md)：每项决策及其理由。
- [架构](ARCHITECTURE.md)：各模块以及数据在模块间的流动。
- [状态](STATE.md)：尚未完成的功能和已知限制。
- [术语表](GLOSSARY.md)：代码和文档中使用的术语。
- [AGENTS.md](AGENTS.md)：如何参与本仓库的开发（分支、检查、发布）。
- [贡献指南](CONTRIBUTING.md)、[行为准则](CODE_OF_CONDUCT.md)和[安全策略](SECURITY.md)：请私下报告安全漏洞，切勿在公开 issue 中提交。

许可证：GPL-3.0。扩展 API 为 Apache-2.0。
