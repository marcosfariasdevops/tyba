<div align="center">
  <img src="desktopApp/src/main/resources/tyba.svg" alt="tyba" width="96" height="96" />
  <h1>tyba</h1>
  <p>
    Um app de código aberto para vídeos, lives, podcasts, quadrinhos, livros e audiolivros.<br />
    Sem fontes embutidas, sem algoritmo de recomendação, sem servidor obrigatório — feito em Kotlin com Compose Multiplatform para Android, Linux, Windows e macOS.
  </p>
  <p>
    <a href="https://github.com/marcosfariasdevops/tyba/releases"><img src="https://img.shields.io/github/v/release/marcosfariasdevops/tyba?include_prereleases&label=release" alt="Release" /></a>
    <img src="https://img.shields.io/badge/platforms-Android%20%7C%20Linux%20%7C%20Windows%20%7C%20macOS-5B3FD9" alt="Plataformas" />
    <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0%20%2F%20API%20Apache--2.0-blue" alt="Licença" /></a>
  </p>
  <p>
    <a href="README.md">English</a> · Português (Brasil) · <a href="README.zh-CN.md">简体中文</a>
  </p>
  <p>
    <a href="#install">Instalação</a> ·
    <a href="#features">Recursos</a> ·
    <a href="#extensions">Extensões</a> ·
    <a href="#build-from-source">Compilar a partir do código-fonte</a> ·
    <a href="#documentation">Documentação</a>
  </p>
</div>

<a id="install"></a>

## Instalação

Os pacotes prontos para todas as plataformas suportadas ficam disponíveis nas [GitHub Releases](https://github.com/marcosfariasdevops/tyba/releases).

### Android 10+

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/marcosfariasdevops/tyba">
  <img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Disponível no Obtainium" height="54" />
</a>

> [!TIP]
> O Obtainium acompanha as GitHub Releases e instala atualizações automaticamente. Enquanto o `tyba` estiver em alpha/beta, ative **Incluir pré-lançamentos** (Include prereleases) nas opções do app dentro do Obtainium para receber a versão mais recente.

Você também pode baixar o APK direto nas [GitHub Releases](https://github.com/marcosfariasdevops/tyba/releases): escolha o universal `tyba-<versão>-android.apk` ou o APK menor específico para a ABI do seu aparelho (`arm64-v8a`, `armeabi-v7a`, `x86_64` ou `x86`).

### Desktop

| Plataforma | Pacote e instalação |
|---|---|
| Linux | `tyba-<versão>-linux-x64.flatpak` — instale com `flatpak install --user tyba-*.flatpak` |
| Windows 10+ (x64) | instalador `.msi` ou `.zip` portátil |
| macOS 11+ | `.tar.gz` com o `Tyba.app` (`macos-arm64` para Apple Silicon ou `macos-x64` para Intel). A reprodução precisa do mpv do Homebrew: `brew install mpv` |

> [!NOTE]
> Os pacotes de Windows e macOS ainda não são assinados, então o sistema exibe um aviso de segurança na primeira vez que você os abre.

<a id="features"></a>

## Recursos

- **Feed cronológico, sem algoritmo**: feed unificado de inscrições para vídeos, lives, podcasts (RSS e OPML nativos), quadrinhos, livros e audiolivros, com grupos personalizados, regras e filtros.
- **Player e leitores**: player baseado em Media3 (Android) e libmpv (desktop) com capítulos, pré-visualização na barra de progresso, pulo de segmentos via SponsorBlock e AniSkip, DeArrow, Return YouTube Dislike, fila persistente, áudio em segundo plano e picture-in-picture, além de leitores integrados de quadrinhos e livros EPUB/HTML.
- **Downloads e arquivo**: downloads offline integrados (incluindo capítulos de quadrinhos, livros e audiolivros) e arquivo automático opcional do que você assiste, com limite de espaço e regras.
- **Sincronização direta entre dispositivos**: sincronize inscrições, histórico, progresso, playlists, fila e extensões direto entre seus aparelhos (rede local/mDNS, pareamento por QR ou VPN), sem servidor central, sem conta obrigatória e sem telemetria.
- **Privacidade e rede**: bloqueio opcional do app, proxy HTTP/SOCKS5, DNS-over-HTTPS e túnel WireGuard integrado.
- **Idiomas**: interface em inglês, português do Brasil e chinês simplificado; segue o idioma do sistema ou pode ser escolhida em **Configurações › Aparência e acessibilidade › Idioma do app**.

<a id="extensions"></a>

## Extensões

O `tyba` não traz código de scraping nem fontes embutidas; todas as fontes vêm de extensões assinadas.

O repositório oficial (seus próprios servidores e mídia em domínio público) já vem adicionado em **Configurações › Fontes › Repositórios**, onde você também pode adicionar outros repositórios. Também é possível instalar uma extensão manualmente em **Instalar manualmente** com um arquivo `.zip`, `.jar`, `.tar` ou `.tar.gz` contendo `manifest.json` e o bundle `.js`, ou colando os dois diretamente.

> [!IMPORTANT]
> Extensões instaladas manualmente não são assinadas e não atualizam automaticamente ([ADR 0009](docs/adr/0009-manual-install.md)).

<a id="build-from-source"></a>

## Compilar a partir do código-fonte

Precisa do JDK 25 e do Android SDK (`local.properties` com `sdk.dir`).

```sh
./gradlew :desktopApp:run             # app desktop
./gradlew :androidApp:assembleDebug   # APK em androidApp/build/outputs/apk/debug
sh scripts/package/flatpak.sh         # gera, instala e roda o Flatpak (--bundle grava build/tyba.flatpak)
sh scripts/package/portable.sh        # pacotes de Windows e macOS em build/portable
```

O build do Flatpak precisa do `org.flatpak.Builder` e dos runtimes `org.freedesktop.Platform//26.08` e `Sdk//26.08`. O MSI de Windows precisa do `msitools` (`wixl`) e do ImageMagick.

`./gradlew :harness:installDist` gera o `tyba-harness`, que grava e reproduz o tráfego HTTP de uma extensão e assina o `index.json` de um repositório.

<a id="documentation"></a>

## Documentação

Os documentos técnicos estão em inglês:

- [PRD](docs/PRD.md): o que o app faz e o que fica de fora.
- [ADRs](docs/adr/README.md): cada decisão de arquitetura e o porquê dela.
- [Arquitetura](ARCHITECTURE.md): os módulos e como os dados passam entre eles.
- [Estado](STATE.md): o que falta e os limites conhecidos.
- [Glossário](GLOSSARY.md): os termos que o código e os documentos usam.
- [AGENTS.md](AGENTS.md): como trabalhar no repositório (branches, verificações, releases).
- [Como contribuir](CONTRIBUTING.md), [Código de Conduta](CODE_OF_CONDUCT.md) e [Política de Segurança](SECURITY.md): relate vulnerabilidades em privado, nunca em uma issue pública.

Licença: [GPL-3.0](LICENSE). A API de extensões é Apache-2.0.
