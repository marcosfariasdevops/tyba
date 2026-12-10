<div align="center">
  <img src="desktopApp/src/main/resources/tyba.svg" alt="tyba" width="96" height="96" />
  <h1>tyba</h1>
  <p>
    集视频、直播、播客、漫画、图书与有声书于一体的开源应用。<br />
    无内置内容源、无推荐算法、无需服务器——使用 Kotlin 和 Compose Multiplatform 构建，支持 Android、Linux、Windows 与 macOS。
  </p>
  <p>
    <a href="https://github.com/marcosfariasdevops/tyba/releases"><img src="https://img.shields.io/github/v/release/marcosfariasdevops/tyba?include_prereleases&label=release" alt="Release" /></a>
    <img src="https://img.shields.io/badge/platforms-Android%20%7C%20Linux%20%7C%20Windows%20%7C%20macOS-5B3FD9" alt="支持平台" />
    <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0%20%2F%20API%20Apache--2.0-blue" alt="许可证" /></a>
  </p>
  <p>
    <a href="README.md">English</a> · <a href="README.pt-BR.md">Português (Brasil)</a> · 简体中文
  </p>
  <p>
    <a href="#install">安装</a> ·
    <a href="#features">功能</a> ·
    <a href="#extensions">扩展</a> ·
    <a href="#build-from-source">从源码构建</a> ·
    <a href="#documentation">文档</a>
  </p>
</div>

<a id="install"></a>

## 安装

所有支持平台的预构建安装包均发布在 [GitHub Releases](https://github.com/marcosfariasdevops/tyba/releases)。

### Android 10+

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/marcosfariasdevops/tyba">
  <img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="通过 Obtainium 获取" height="54" />
</a>

> [!TIP]
> Obtainium 会跟踪 GitHub Releases 并自动安装更新。在 `tyba` 处于 alpha/beta 阶段期间，请在 Obtainium 中为本应用开启 **包含预发布版本**（Include prereleases），以便获取最新版本。

你也可以直接从 [GitHub Releases](https://github.com/marcosfariasdevops/tyba/releases) 下载通用版 `tyba-<版本>-android.apk`，或体积更小的设备对应 ABI 版本（`arm64-v8a`、`armeabi-v7a`、`x86_64` 或 `x86`）。

### 桌面端

| 平台 | 安装包与说明 |
|---|---|
| Linux | `tyba-<版本>-linux-x64.flatpak` — 使用 `flatpak install --user tyba-*.flatpak` 安装 |
| Windows 10+（x64） | `.msi` 安装程序或便携版 `.zip` |
| macOS 11+ | 包含 `Tyba.app` 的 `.tar.gz`（Apple 芯片选 `macos-arm64`，Intel 选 `macos-x64`）。播放需要 Homebrew 的 mpv：`brew install mpv` |

> [!NOTE]
> Windows 和 macOS 安装包目前尚未签名，首次打开时系统会弹出安全警告。

<a id="features"></a>

## 功能

- **按时间排序的动态，没有推荐算法**：统一订阅动态覆盖视频、直播、播客（原生 RSS 与 OPML）、漫画、图书与有声书，支持自定义分组、规则与筛选。
- **播放器与阅读器**：基于 Media3（Android）和 libmpv（桌面端）的播放器，支持章节、进度条缩略图预览、SponsorBlock 与 AniSkip 片段跳过、DeArrow、Return YouTube Dislike、持久化播放队列、后台音频与画中画，并内置漫画和 EPUB/HTML 图书阅读器。
- **下载与存档**：内置离线下载（包括漫画章节、图书与有声书），并可选择边看边存档，支持容量上限与规则设置。
- **设备间直接同步**：在你的设备之间直接同步订阅、历史记录、进度、播放列表、队列与扩展（支持局域网/mDNS、二维码配对或 VPN），无需中心服务器、无需账号、没有遥测。
- **隐私与网络**：可选应用锁、HTTP/SOCKS5 代理、DNS-over-HTTPS 以及内置 WireGuard 隧道。
- **多语言界面**：支持英语、巴西葡萄牙语与简体中文；默认跟随系统语言，也可以在 **设置 › 外观与无障碍 › 应用语言** 中选择。

<a id="extensions"></a>

## 扩展

`tyba` 本身不包含任何爬虫代码或内置内容源；所有内容源均由签名扩展提供。

官方仓库（你自己的服务器和公有领域媒体）已预先添加在 **设置 › 来源 › 仓库** 中，你也可以在那里添加其他仓库。或者在 **手动安装** 中自行安装：选择包含 `manifest.json` 和 `.js` 包的 `.zip`、`.jar`、`.tar` 或 `.tar.gz` 压缩包，或直接粘贴两者。

> [!IMPORTANT]
> 手动安装的扩展没有签名，也不会自动更新（[ADR 0009](docs/adr/0009-manual-install.md)）。

<a id="build-from-source"></a>

## 从源码构建

需要 JDK 25 和 Android SDK（在 `local.properties` 中设置 `sdk.dir`）。

```sh
./gradlew :desktopApp:run             # 桌面应用
./gradlew :androidApp:assembleDebug   # APK 位于 androidApp/build/outputs/apk/debug
sh scripts/package/flatpak.sh         # 构建、安装并运行 Flatpak（--bundle 输出 build/tyba.flatpak）
sh scripts/package/portable.sh        # Windows 和 macOS 安装包，输出到 build/portable
```

构建 Flatpak 需要 `org.flatpak.Builder` 以及 `org.freedesktop.Platform//26.08` 和 `Sdk//26.08` 运行时。构建 Windows MSI 需要 `msitools`（`wixl`）和 ImageMagick。

`./gradlew :harness:installDist` 会构建 `tyba-harness`，用于录制和回放扩展的 HTTP 流量，并为存储库的 `index.json` 签名。

<a id="documentation"></a>

## 文档

技术文档为英文：

- [PRD](docs/PRD.md)：应用的功能与不包含的内容。
- [ADR](docs/adr/README.md)：每项架构决策及其理由。
- [架构](ARCHITECTURE.md)：各模块以及数据在模块间的流动。
- [状态](STATE.md)：尚未完成的功能和已知限制。
- [术语表](GLOSSARY.md)：代码和文档中使用的术语。
- [AGENTS.md](AGENTS.md)：如何参与本仓库的开发（分支、检查、发布）。
- [贡献指南](CONTRIBUTING.md)、[行为准则](CODE_OF_CONDUCT.md) 与 [安全策略](SECURITY.md)：请私下报告安全漏洞，切勿在公开 issue 中提交。

许可证：[GPL-3.0](LICENSE)。扩展 API 为 Apache-2.0。
