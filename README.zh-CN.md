# tyba

[English](README.md) · [Português (Brasil)](README.pt-BR.md) · 简体中文

一个视频、直播和播客的内容聚合应用。内容来源由外部的签名扩展提供。支持 Android 和 Linux（Flatpak），使用 Kotlin 和 Compose Multiplatform 开发。

界面支持英语、巴西葡萄牙语和简体中文：默认跟随系统语言，也可以在 设置 › 语言 中选择。

扩展来自你在 设置 › 扩展 中添加的仓库，也可以在“手动安装”中自行安装：选择包含 `manifest.json` 和 `.js` 包的 `.zip`、`.jar`、`.tar` 或 `.tar.gz` 文件，或直接粘贴两者。手动安装的扩展没有签名，也不会自动更新（[ADR 0009](docs/adr/0009-manual-install.md)）。

设计文档：[docs/PRD.md](docs/PRD.md)，决策记录见 [docs/adr/](docs/adr/)（英文）。许可证：GPL-3.0（扩展 API 为 Apache-2.0）。

## 构建

前置条件：JDK 25、Android SDK（`local.properties` 中设置 `sdk.dir`，平台 37，build-tools 36）；构建 Flatpak 还需要 `org.flatpak.Builder` 以及 `org.freedesktop.Platform//26.08` 和 `Sdk//26.08` 运行时。

```sh
./gradlew :androidApp:assembleDebug   # APK 位于 androidApp/build/outputs/apk/debug
./gradlew :desktopApp:run             # 桌面应用
sh scripts/flatpak.sh              # 构建、安装并运行 Flatpak（--bundle 输出 build/tyba.flatpak）
```

`sh scripts/check.sh` 运行单元测试和 lint。

`./gradlew :harness:installDist` 会构建 `harness/build/install/tyba-harness/bin/tyba-harness`，用于录制和回放扩展的 HTTP 流量，并为仓库的 `index.json` 签名（不带参数运行 `tyba-harness` 会显示用法）。
