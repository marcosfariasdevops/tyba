<div align="center">
  <img src="app/desktopApp/src/main/resources/tyba.svg" alt="tyba" width="96" height="96" />
  <h1>tyba</h1>
  <p>
    集视频、直播、播客、漫画、图书与有声书于一体的开源应用。<br />
    内容源来自签名扩展，官方仓库提供公有领域资源库，以及你自己的媒体服务器。<br />
    无推荐算法、无需账号、无需服务器——使用 Kotlin 和 Compose Multiplatform 构建，支持 Android、iOS、Linux、Windows 与 macOS。
  </p>
  <p>
    <a href="https://github.com/marcosfariasdevops/tyba/releases"><img src="https://img.shields.io/github/v/release/marcosfariasdevops/tyba?label=release" alt="Release" /></a>
    <img src="https://img.shields.io/badge/platforms-Android%20%7C%20iOS%20%7C%20Linux%20%7C%20Windows%20%7C%20macOS-7B2FF7" alt="支持平台" />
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

<p align="center">
  <img src="https://marcosfariasdevops.github.io/tyba/captures/feed-zh.png" alt="桌面端的时间线订阅流" width="100%" />
</p>
<p align="center">
  <img src="https://marcosfariasdevops.github.io/tyba/captures/work-zh.png" alt="桌面端的漫画，含卷与章节" height="220" />
  <img src="https://marcosfariasdevops.github.io/tyba/captures/feed-phone-zh.png" alt="手机上的订阅流" height="220" />
  <img src="https://marcosfariasdevops.github.io/tyba/captures/phone-zh.png" alt="手机上的剧集，含各季" height="220" />
</p>
<p align="center"><sub>最新版本的界面。其中的作品均属公有领域，封面为本项目绘制。</sub></p>

<a id="install"></a>

## 安装

所有支持平台的预构建安装包均发布在 [GitHub Releases](https://github.com/marcosfariasdevops/tyba/releases)。

| 平台 | 要求 | 架构 | 界面 |
|---|---|---|---|
| Android | 10 或更高 | arm64-v8a、armeabi-v7a、x86_64、x86 | Material 3 |
| iOS | 17 或更高 | iPhone、iPad（arm64） | Material 3 |
| Linux | Flatpak | x64, arm64 | Material 3 |
| Linux（无 Flatpak） | glibc 2.39 或更高（Ubuntu 24.04、Fedora 40、Debian 13） | x64、arm64 | Material 3 |
| Windows | 10 或更高 | x64 | Material 3 |
| macOS | 11 或更高 | Apple 芯片、Intel | Material 3 |

构建、签名以及各平台界面的差异：[平台](docs/platforms.md)。

### Android 10+

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/marcosfariasdevops/tyba">
  <img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="通过 Obtainium 获取" height="54" />
</a>

你也可以直接从 [GitHub Releases](https://github.com/marcosfariasdevops/tyba/releases) 下载通用版 `tyba-<版本>-android.apk`，或体积更小的设备对应 ABI 版本（`arm64-v8a`、`armeabi-v7a`、`x86_64` 或 `x86`）。

F-Droid 客户端也可以从 Tyba 自己的软件源安装并更新它：添加 `https://marcosfariasdevops.github.io/tyba/fdroid/repo`，或使用[项目主页](https://marcosfariasdevops.github.io/tyba/zh-cn/#android)上的按钮。

### iPhone 与 iPad（iOS 17+）

从 [GitHub Releases](https://github.com/marcosfariasdevops/tyba/releases) 下载 `tyba-<版本>-ios.ipa`，在电脑上安装。该文件未签名，请使用能以你自己的 Apple 账户签名的工具，例如 [iloader](https://github.com/nab138/iloader)。Tyba 不在 App Store 上架。使用免费 Apple 账户时，签名有效期为 7 天，重新安装即可续期。

[AltStore Classic](https://altstore.io) 和 [SideStore](https://sidestore.io) 也可以安装并更新它：添加软件源 `https://marcosfariasdevops.github.io/tyba/altstore.json`，或使用[项目主页](https://marcosfariasdevops.github.io/tyba/zh-cn/#ios)上的按钮。

部分功能在 iOS 上尚不可用：详见[平台](docs/platforms.md)。

### 桌面端

| 平台 | 安装包与说明 |
|---|---|
| Linux | `tyba-<版本>-linux-x64.flatpak` 或 `tyba-<版本>-linux-arm64.flatpak` — 使用 `flatpak install --user tyba-*.flatpak` 安装 |
| Linux（无 Flatpak） | `tyba-<版本>-linux-x64.AppImage` 或 `tyba-<版本>-linux-arm64.AppImage` — 赋予执行权限（`chmod +x`）后打开。它不在沙盒中运行，媒体库与 Flatpak 版分开保存 |
| Windows 10+（x64） | `.msi` 安装程序 |
| macOS 11+ | 包含 `Tyba.app` 的 `.dmg`（Apple 芯片选 `macos-arm64`，Intel 选 `macos-x64`）。播放需要 Homebrew 的 mpv：`brew install mpv` |

> [!NOTE]
> Windows 和 macOS 安装包目前尚未签名，首次打开时系统会弹出安全警告。

<a id="features"></a>

## 功能

### 媒体类型

| 类型 | 你能得到什么 |
|---|---|
| 视频 | 订阅、搜索、频道页与系列页（多季、继续观看）、评论、画质与音轨选择、字幕 |
| 直播 | 直播流，附只读直播聊天 |
| 播客 | 原生 RSS 与 OPML，无需扩展；支持后台音频 |
| 漫画、日漫、条漫 | 章节以页面图片呈现；支持纵向、从左到右、从右到左阅读，单页或双页展开，六种点按区域布局 |
| 图书 | EPUB 文件与 HTML 章节，在分页或滚动阅读器中阅读，支持字体、间距和七种主题；可打开设备上无 DRM 的 EPUB、FB2、Markdown 或文本文件 |
| 有声书 | 各章作为一部作品连续播放，显示朗读者、全书剩余时间，并按书记住进度 |

### 按领域

| 领域 | 功能 | 说明 |
|---|---|---|
| 资料库 | 按时间排序的动态 | 把你关注的一切合并成一个动态，可按类型和来源筛选，没有推荐算法 |
| | 分组 | 手动挑选的频道或规则（对名称、标签、分类的关键词或正则），符合条件的新订阅会自动加入 |
| | 智能播放列表 | 按频道、类型、标题和时长从动态中收集匹配条目；播放列表文件夹可当作标签 |
| | 媒体链接 | 把任意来源的频道和系列合并到同一页，例如创作者的多个频道，或系列及其漫画改编；重复内容只算看过一次 |
| | 追踪列表 | 进行中、计划中、已完成等状态，含评分与进度；登录后推送到 AniList 和 MyAnimeList |
| | 导入与备份 | 导入 OPML、YouTube Takeout、FreeTube、NewPipe、LibreTube、AntennaPod、Mihon、Aniyomi 和 Kotatsu，以及来自 MyAnimeList 文件、AniList 账号或 MyAnimeList 账号的动画和漫画列表；将订阅导出为 OPML、YouTube CSV 或 NewPipe JSON，将漫画导出到 Mihon，将动画和漫画列表导出为 MyAnimeList XML；按部分备份，可选加密，可选自动备份 |
| 播放器 | 跳过片段 | SponsorBlock 和 AniSkip，以及来自扩展的片段 |
| | 标题与评分 | DeArrow 标题与缩略图、Return YouTube Dislike 计数 |
| | 控制 | 章节、进度条画面预览、0.25× 到 3× 变速、A–B 循环、最高 200% 音量增强、触控手势、键盘快捷键 |
| | 队列与后台 | 持久化队列、后台音频、Android 与 iOS 画中画；播放器在 Android 上是 Media3，桌面端是 libmpv |
| 下载 | 离线下载 | 视频、漫画章节、图书和有声书，内置下载器 |
| | 边看边存档 | 可选：保存你看过的内容，带容量上限、按来源与类型的规则，且不会清除已固定的条目 |
| 同步 | 设备间直接同步 | 通过局域网、二维码配对或 VPN 在你的设备间同步订阅、历史、进度、播放列表、队列与扩展，无服务器、无账号、无遥测 |
| | 接力与中继 | 在一台设备上接着另一台播放的内容；通过另一台已配对设备加载被屏蔽的来源 |
| 隐私 | 代理与 DNS-over-HTTPS | 为所有请求使用 HTTP 或 SOCKS5 代理；提供 DNS-over-HTTPS 预设（Cloudflare、Google、Quad9、过滤广告与追踪器的 AdGuard、CleanBrowsing、OpenDNS），也可自定义 |
| | WireGuard | 内置隧道，承载应用自身的流量，配置来自配置文件或 Mullvad、Windscribe 账号；断开时阻断流量 |
| | 应用锁 | 可选的整个界面锁定，Android 和 iOS 使用设备凭据，桌面端使用 PIN 或密码 |
| Telegram | 你自己的频道 | 用你自己的 API 密钥连接账号，并选择 Tyba 可以读取的频道；它不发送消息，也不会将任何内容标为已读。频道末尾会显示 Telegram 要求所有应用展示的广告；当你看到、打开或举报广告时，Telegram 会得知。Tyba 使用 Telegram API，是 Telegram 生态系统的一部分，但不是 Telegram 官方应用 |
| 通用 | 语言 | 英语、巴西葡萄牙语与简体中文；默认跟随系统，也可在 **设置 › 外观与无障碍 › 应用语言** 中选择 |

<a id="extensions"></a>

## 扩展

每个内容源都是运行在沙箱中的签名扩展；应用本身不包含任何爬虫代码。[官方仓库](https://github.com/marcosfariasdevops/tyba-official-extensions)已预先添加在 **设置 › 来源与扩展 › 仓库** 中，其中的扩展一键即可安装（在你选择之前不会安装任何扩展）：

| 类别 | 扩展 |
|---|---|
| 你自己的服务器 | Jellyfin、Plex、OpenSubsonic（Navidrome、gonic、Ampache、LMS）、OPDS 书库（Calibre-Web、Komga、Kavita） |
| 你选择的实例 | 一个 PeerTube 实例（仅限开放许可视频）、一个公开直播的 Owncast 服务器 |
| 公有领域与开放许可媒体 | Project Gutenberg、Standard Ebooks、Wikisource、Open Library、Internet Archive（LibriVox、Prelinger、Old Time Radio）、NASA Image and Video Library、Wikimedia Commons、Pepper&Carrot |
| 你添加的订阅源 | 按地址添加的播客订阅源，支持章节与文字稿 |

官方仓库不含爬虫：不绕过付费墙、DRM 或登录。你也可以在 **设置 › 来源与扩展 › 仓库** 中添加其他仓库；首次添加时会显示其密钥指纹并只需确认一次。或者在 **手动安装** 中自行安装：选择包含 `manifest.json` 和 `.js` 包的 `.zip`、`.jar`、`.tar` 或 `.tar.gz` 压缩包，或直接粘贴两者。

> [!IMPORTANT]
> 手动安装的扩展没有签名，也不会自动更新（[ADR 0004](docs/adr/0004-extension-trust.md)）。

<a id="build-from-source"></a>

## 从源码构建

需要 JDK 25、Android SDK（在 `local.properties` 中设置 `sdk.dir`；构建 APK 还需要其中的 NDK）和 [Rust](https://rustup.rs)。

```sh
./gradlew :app:desktopApp:run             # 桌面应用
./gradlew :app:androidApp:assembleDebug   # APK 位于 app/androidApp/build/outputs/apk/debug
sh scripts/package/flatpak.sh         # 构建、安装并运行 Flatpak（--bundle 输出 build/tyba.flatpak）
TYBA_APPIMAGE_DEPS=1 sh scripts/package/appimage.sh tyba.AppImage   # 在 Ubuntu 24.04 上：AppImage
./gradlew :app:desktopApp:packageReleaseDistributionForCurrentOS   # 在 Windows 或 macOS 上：生成该系统的 MSI 或 DMG
```

构建 Flatpak 需要 `org.flatpak.Builder`；它会从 Flathub 安装 `org.gnome.Platform//51` 运行时和 `org.gnome.Sdk//51`。Windows MSI 和 macOS DMG 需在各自系统上构建；MSI 所需的 WiX 工具集由 Gradle 自动下载。

`./gradlew :harness:installDist` 会构建 `tyba-harness`，用于录制和回放扩展的 HTTP 流量和 WebView 页面，并为存储库的 `index.json` 签名。

<a id="documentation"></a>

## 文档

技术文档为英文：

- [PRD](docs/PRD.md)：应用的功能与不包含的内容。
- [ADR](docs/adr/README.md)：每项架构决策及其理由。
- [架构](ARCHITECTURE.md)：各模块以及数据在模块间的流动。
- [平台](docs/platforms.md)：构建、系统要求以及各平台界面的差异。
- [状态](STATE.md)：尚未完成的功能和已知限制。
- [术语表](GLOSSARY.md)：代码和文档中使用的术语。
- [AGENTS.md](AGENTS.md)：如何参与本仓库的开发（分支、检查、发布）。
- [贡献指南](CONTRIBUTING.md)、[行为准则](CODE_OF_CONDUCT.md) 与 [安全策略](SECURITY.md)：请私下报告安全漏洞，切勿在公开 issue 中提交。

许可证：[GPL-3.0](LICENSE)。扩展 API 为 Apache-2.0。
