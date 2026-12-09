# tyba

[English](README.md) · Português (Brasil) · [简体中文](README.zh-CN.md)

Um app para vídeos, lives, podcasts, quadrinhos e livros. Ele não tem fontes próprias: elas vêm de extensões assinadas: o repositório oficial (seus próprios servidores e mídia em domínio público) já vem adicionado, e você pode adicionar outros. Para Android, Linux, Windows e macOS, em Kotlin com Compose Multiplatform.

- Um feed cronológico das suas inscrições, com grupos e filtros, e sem algoritmo de recomendação.
- Um player com capítulos, pulo de segmentos, fila, áudio em segundo plano e picture-in-picture, e um leitor de quadrinhos e de livros.
- Downloads, e um arquivo opcional do que você assiste.
- Seus dispositivos sincronizam direto entre si, sem servidor. Sem conta e sem telemetria.
- A interface está em inglês, português do Brasil e chinês simplificado: segue o idioma do sistema, ou escolha um em Configurações › Idioma.

## Instalação

Cada release tem um pacote para cada plataforma:

| Plataforma | Pacote |
|---|---|
| Android 10+ | `tyba-<versão>-android.apk`, ou o APK da ABI do seu aparelho |
| Linux | `tyba-<versão>-linux-x64.flatpak` (`flatpak install --user tyba-*.flatpak`) |
| Windows 10+ (x64) | um instalador `.msi`, ou um `.zip` portátil |
| macOS 11+ | um `.tar.gz` com o `Tyba.app`, para Apple silicon ou Intel. A reprodução precisa do mpv do Homebrew: `brew install mpv` |

Os pacotes de Windows e macOS não são assinados, então o sistema avisa na primeira vez que você os abre.

## Extensões

O repositório oficial já está em Configurações › Extensões › Repositórios; adicione outros ali. Ou instale uma à mão em Instalar manualmente: um `.zip`, `.jar`, `.tar` ou `.tar.gz` com `manifest.json` e o bundle `.js`, ou os dois colados. Instalações manuais não são assinadas e não atualizam ([ADR 0009](docs/adr/0009-manual-install.md)).

## Build

Precisa do JDK 25 e do Android SDK (`local.properties` com `sdk.dir`).

```sh
./gradlew :desktopApp:run             # app desktop
./gradlew :androidApp:assembleDebug   # APK em androidApp/build/outputs/apk/debug
sh scripts/package/flatpak.sh                 # gera, instala e roda o Flatpak (--bundle grava build/tyba.flatpak)
sh scripts/package/portable.sh                # pacotes de Windows e macOS em build/portable
```

O Flatpak precisa do `org.flatpak.Builder` e dos runtimes `org.freedesktop.Platform//26.08` e `Sdk//26.08`. O MSI de Windows precisa do `msitools` (`wixl`) e do ImageMagick.

`./gradlew :harness:installDist` gera o `tyba-harness`, que grava e reproduz o tráfego HTTP de uma extensão e assina o `index.json` de um repositório.

## Documentação

Os documentos estão em inglês.

- [PRD](docs/PRD.md): o que o app faz e o que fica de fora.
- [ADRs](docs/adr/README.md): cada decisão e o porquê dela.
- [Arquitetura](ARCHITECTURE.md): os módulos e como os dados passam entre eles.
- [Estado](STATE.md): o que falta e os limites conhecidos.
- [Glossário](GLOSSARY.md): as palavras que o código e os documentos usam.
- [AGENTS.md](AGENTS.md): como trabalhar no repositório (branches, checks, releases).
- [Como contribuir](CONTRIBUTING.md), o [Código de Conduta](CODE_OF_CONDUCT.md) e a [política de segurança](SECURITY.md): relate uma vulnerabilidade em privado, nunca numa issue pública.

Licença: GPL-3.0. A API de extensões é Apache-2.0.
