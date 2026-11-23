# tyba

[English](README.md) · Português (Brasil) · [简体中文](README.zh-CN.md)

Um agregador de conteúdo para vídeos, lives e podcasts. As fontes vêm de extensões externas e assinadas. Android e Linux (Flatpak), em Kotlin com Compose Multiplatform.

A interface está em inglês, português do Brasil e chinês simplificado: segue o idioma do sistema, ou escolha um em Configurações › Idioma.

As extensões vêm de um repositório que você adiciona em Configurações › Extensões, ou à mão em Instalar manualmente: um `.zip`, `.jar`, `.tar` ou `.tar.gz` com `manifest.json` e o bundle `.js`, ou os dois colados. Instalações manuais não são assinadas e não atualizam ([ADR 0009](docs/adr/0009-manual-install.md)).

Projeto: [docs/PRD.md](docs/PRD.md), decisões em [docs/adr/](docs/adr/) (em inglês). Licença: GPL-3.0 (a API de extensões é Apache-2.0).

## Build

Pré-requisitos: JDK 25, o Android SDK (`local.properties` com `sdk.dir`, plataforma 37 e build-tools 36) e, para o Flatpak, `org.flatpak.Builder` mais os runtimes `org.freedesktop.Platform//26.08` e `Sdk//26.08`.

```sh
./gradlew :androidApp:assembleDebug   # APK em androidApp/build/outputs/apk/debug
./gradlew :desktopApp:run             # app desktop
sh scripts/flatpak.sh              # gera, instala e roda o Flatpak (--bundle grava build/tyba.flatpak)
```

`sh scripts/check.sh` roda os testes unitários e o lint.

`./gradlew :harness:installDist` gera `harness/build/install/tyba-harness/bin/tyba-harness`, que grava e reproduz o tráfego HTTP das extensões e assina o `index.json` de um repositório (`tyba-harness` sem argumentos mostra o uso).
