<div align="center">
  <img src="app/desktopApp/src/main/resources/tyba.svg" alt="tyba" width="96" height="96" />
  <h1>tyba</h1>
  <p>
    Um app de código aberto para vídeos, lives, podcasts, quadrinhos, livros e audiolivros.<br />
    As fontes vêm de extensões assinadas, a começar por um repositório oficial de acervos em domínio público e dos seus próprios servidores de mídia.<br />
    Sem algoritmo de recomendação, sem conta, sem servidor obrigatório — feito em Kotlin com Compose Multiplatform para Android, iOS, Linux, Windows e macOS.
  </p>
  <p>
    <a href="https://github.com/marcosfariasdevops/tyba/releases"><img src="https://img.shields.io/github/v/release/marcosfariasdevops/tyba?label=release" alt="Release" /></a>
    <img src="https://img.shields.io/badge/platforms-Android%20%7C%20iOS%20%7C%20Linux%20%7C%20Windows%20%7C%20macOS-7B2FF7" alt="Plataformas" />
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

<p align="center">
  <img src="https://marcosfariasdevops.github.io/tyba/captures/feed-pt.png" alt="O feed cronológico no desktop" width="100%" />
</p>
<p align="center">
  <img src="https://marcosfariasdevops.github.io/tyba/captures/work-pt.png" alt="Um quadrinho com volumes e capítulos no desktop" height="220" />
  <img src="https://marcosfariasdevops.github.io/tyba/captures/feed-phone-pt.png" alt="O feed no celular" height="220" />
  <img src="https://marcosfariasdevops.github.io/tyba/captures/phone-pt.png" alt="Uma série com suas temporadas no celular" height="220" />
</p>
<p align="center"><sub>Telas da versão mais recente. Todas as obras são de domínio público; as capas foram desenhadas para este projeto.</sub></p>

<a id="install"></a>

## Instalação

Os pacotes prontos para todas as plataformas suportadas ficam disponíveis nas [GitHub Releases](https://github.com/marcosfariasdevops/tyba/releases).

| Plataforma | Requisitos | Arquiteturas | Interface |
|---|---|---|---|
| Android | 10 ou superior | arm64-v8a, armeabi-v7a, x86_64, x86 | Material 3 |
| iOS | 17 ou superior | iPhone, iPad (arm64) | Material 3 |
| Linux | Flatpak | x64, arm64 | Material 3 |
| Linux, sem Flatpak | glibc 2.39 ou superior (Ubuntu 24.04, Fedora 40, Debian 13) | x64, arm64 | Material 3 |
| Windows | 10 ou superior | x64 | Material 3 |
| macOS | 11 ou superior | Apple silicon, Intel | Material 3 |

Builds, assinatura e como a interface muda entre as plataformas: [Plataformas](docs/platforms.md).

### Android 10+

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/marcosfariasdevops/tyba">
  <img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Disponível no Obtainium" height="54" />
</a>

Você também pode baixar o APK direto nas [GitHub Releases](https://github.com/marcosfariasdevops/tyba/releases): escolha o universal `tyba-<versão>-android.apk` ou o APK menor específico para a ABI do seu aparelho (`arm64-v8a`, `armeabi-v7a`, `x86_64` ou `x86`).

Um cliente F-Droid também instala e atualiza o app, pelo repositório do próprio Tyba: adicione `https://marcosfariasdevops.github.io/tyba/fdroid/repo` ou use o botão da [página do projeto](https://marcosfariasdevops.github.io/tyba/pt-br/#android).

### iPhone e iPad (iOS 17+)

Baixe `tyba-<versão>-ios.ipa` nas [GitHub Releases](https://github.com/marcosfariasdevops/tyba/releases) e instale pelo computador. O arquivo não é assinado, então use uma ferramenta que o assine com a sua própria conta Apple, como o [iloader](https://github.com/nab138/iloader). O Tyba não está na App Store. Com uma conta Apple gratuita a assinatura dura 7 dias, e instalar de novo a renova.

O [AltStore Classic](https://altstore.io) e o [SideStore](https://sidestore.io) também instalam e atualizam o app: adicione a fonte `https://marcosfariasdevops.github.io/tyba/altstore.json` ou use os botões da [página do projeto](https://marcosfariasdevops.github.io/tyba/pt-br/#ios).

Alguns recursos ainda não existem no iOS: a lista está em [Plataformas](docs/platforms.md).

### Desktop

| Plataforma | Pacote e instalação |
|---|---|
| Linux | `tyba-<versão>-linux-x64.flatpak` ou `tyba-<versão>-linux-arm64.flatpak` — instale com `flatpak install --user tyba-*.flatpak` |
| Linux, sem Flatpak | `tyba-<versão>-linux-x64.AppImage` ou `tyba-<versão>-linux-arm64.AppImage` — torne-o executável (`chmod +x`) e abra. Ele roda sem sandbox e guarda a biblioteca separada da do Flatpak |
| Windows 10+ (x64) | instalador `.msi` |
| macOS 11+ | `.dmg` com o `Tyba.app` (`macos-arm64` para Apple Silicon ou `macos-x64` para Intel). A reprodução precisa do mpv do Homebrew: `brew install mpv` |

> [!NOTE]
> Os pacotes de Windows e macOS ainda não são assinados, então o sistema exibe um aviso de segurança na primeira vez que você os abre.

<a id="features"></a>

## Recursos

### Tipos de mídia

| Tipo | O que você tem |
|---|---|
| Vídeo | Inscrições, busca, páginas de canal e de série (temporadas, continuar assistindo), comentários, seletor de qualidade e de faixa de áudio, legendas |
| Live | Transmissões ao vivo com chat ao vivo somente leitura |
| Podcasts | RSS e OPML nativos, sem precisar de extensão; áudio em segundo plano |
| Quadrinhos, mangás, webtoons | Capítulos como imagens de página; leitura vertical, da esquerda para a direita e da direita para a esquerda, uma página ou página dupla, seis layouts de zonas de toque |
| Livros | Arquivos EPUB e capítulos em HTML em um leitor paginado ou com rolagem, com fontes, espaçamento e sete temas; abra seu próprio EPUB sem DRM, FB2, Markdown ou texto do aparelho |
| Audiolivros | Os capítulos tocam como uma única obra, com narradores, tempo restante do livro e o ponto retomado por livro |

### Por área

| Área | Funcionalidade | O que faz |
|---|---|---|
| Biblioteca | Feed cronológico | Um feed único de tudo o que você segue, filtrado por tipo e fonte, sem algoritmo de recomendação |
| | Grupos | Canais escolhidos à mão ou regras (termos ou regex sobre nomes, tags e categorias) que incluem sozinhas as novas inscrições que combinam |
| | Playlists inteligentes | Reúnem itens do seu feed por canal, tipo, título e duração; as pastas de playlist funcionam como tags |
| | Links de mídia | Juntam canais e séries de qualquer fonte em uma página, como os canais de um criador ou uma série e sua adaptação em quadrinhos; um duplicado conta como assistido uma vez |
| | Listas de acompanhamento | Em andamento, Planejado, Concluído e mais, com nota e progresso; enviadas ao AniList e ao MyAnimeList quando você entra na conta |
| | Importação e backup | Importe OPML, YouTube Takeout, FreeTube, NewPipe, LibreTube, AntennaPod, Mihon, Aniyomi e Kotatsu, e suas listas de animes e mangás de um arquivo do MyAnimeList ou de uma conta do AniList ou do MyAnimeList; exporte inscrições como OPML, CSV do YouTube ou JSON do NewPipe, quadrinhos para o Mihon e listas de animes e mangás como XML do MyAnimeList; backup por seção, com criptografia opcional e backup automático opcional |
| Player | Pular trechos | SponsorBlock e AniSkip, além de trechos vindos de extensões |
| | Títulos e avaliações | Títulos e miniaturas do DeArrow, contagens do Return YouTube Dislike |
| | Controles | Capítulos, pré-visualização de quadros na barra de progresso, velocidade de 0,25× a 3×, repetição A–B, aumento de volume até 200%, gestos de toque, atalhos de teclado |
| | Fila e segundo plano | Fila persistente, áudio em segundo plano, picture-in-picture no Android e no iOS; o player é o Media3 no Android e o libmpv no desktop |
| Downloads | Downloads offline | Vídeos, capítulos de quadrinhos, livros e audiolivros, com o downloader integrado |
| | Arquivo automático | Opcional: guarda o que você assiste, com limite de espaço, regras por fonte e tipo, e nunca remove itens fixados |
| Sincronização | Sincronização direta | Inscrições, histórico, progresso, playlists, fila e extensões entre seus aparelhos por rede local, pareamento por QR ou VPN, sem servidor, sem conta e sem telemetria |
| | Continuar em outro aparelho e retransmissão | Retome em um aparelho o que outro tocou; carregue uma fonte bloqueada por outro aparelho pareado |
| Privacidade | Proxy e DNS-over-HTTPS | Proxy HTTP ou SOCKS5 para todas as requisições; presets de DNS-over-HTTPS (Cloudflare, Google, Quad9, AdGuard para anúncios e rastreadores, CleanBrowsing, OpenDNS) ou o seu próprio |
| | WireGuard | Túnel integrado para o tráfego do próprio app, a partir de arquivos de configuração ou de uma conta Mullvad ou Windscribe; bloqueia o tráfego se cair |
| | Bloqueio do app | Bloqueio opcional de toda a interface, com a credencial do aparelho no Android e no iOS e PIN ou senha no desktop |
| Telegram | Seus próprios canais | Conecte sua conta com a sua própria chave de API e escolha os canais que o Tyba pode ler; ele não envia mensagens nem marca nada como lido. Os canais terminam com os anúncios que o Telegram pede que todo aplicativo mostre, e o Telegram fica sabendo quando você vê, abre ou denuncia um. O Tyba usa a API do Telegram e faz parte do ecossistema do Telegram; não é um aplicativo oficial do Telegram |
| Em todo lugar | Idiomas | Inglês, português do Brasil e chinês simplificado; segue o sistema ou pode ser escolhido em **Configurações › Aparência e acessibilidade › Idioma do app** |

<a id="extensions"></a>

## Extensões

Cada fonte é uma extensão assinada, isolada em sandbox; o app em si não traz código de scraping. O [repositório oficial](https://github.com/marcosfariasdevops/tyba-official-extensions) já vem adicionado em **Configurações › Fontes e extensões › Repositórios**, então as extensões dele estão a um toque (nada é instalado até você escolher):

| Tipo | Extensões |
|---|---|
| Seus próprios servidores | Jellyfin, Plex, OpenSubsonic (Navidrome, gonic, Ampache, LMS), catálogos OPDS (Calibre-Web, Komga, Kavita) |
| Instâncias que você escolhe | Uma instância PeerTube (só vídeos com licença aberta), um servidor Owncast que transmite abertamente |
| Mídia em domínio público ou com licença aberta | Project Gutenberg, Standard Ebooks, Wikisource, Open Library, Internet Archive (LibriVox, Prelinger, Old Time Radio), NASA Image and Video Library, Wikimedia Commons, Pepper&Carrot |
| Feeds que você adiciona | Feeds de podcast pelo endereço, com capítulos e transcrições |

O repositório oficial não tem scrapers: nada que contorne paywall, DRM ou login. Em **Configurações › Fontes e extensões › Repositórios** você também pode adicionar outros repositórios; a impressão digital da chave aparece e é confirmada uma única vez. Também é possível instalar uma extensão manualmente em **Instalar manualmente** com um arquivo `.zip`, `.jar`, `.tar` ou `.tar.gz` contendo `manifest.json` e o bundle `.js`, ou colando os dois diretamente.

> [!IMPORTANT]
> Extensões instaladas manualmente não são assinadas e não atualizam automaticamente ([ADR 0004](docs/adr/0004-extension-trust.md)).

<a id="build-from-source"></a>

## Compilar a partir do código-fonte

Precisa do JDK 25, do Android SDK (`local.properties` com `sdk.dir`), com o NDK para o APK, e do [Rust](https://rustup.rs).

```sh
./gradlew :app:desktopApp:run             # app desktop
./gradlew :app:androidApp:assembleDebug   # APK em app/androidApp/build/outputs/apk/debug
sh scripts/package/flatpak.sh         # gera, instala e roda o Flatpak (--bundle grava build/tyba.flatpak)
TYBA_APPIMAGE_DEPS=1 sh scripts/package/appimage.sh tyba.AppImage   # no Ubuntu 24.04: o AppImage
./gradlew :app:desktopApp:packageReleaseDistributionForCurrentOS   # no Windows ou no macOS: o MSI ou o DMG desse sistema
```

O build do Flatpak precisa do `org.flatpak.Builder`; ele instala do Flathub o runtime `org.gnome.Platform//51` e o `org.gnome.Sdk//51`. O MSI de Windows e o DMG de macOS são gerados no próprio sistema; o Gradle baixa o WiX de que o MSI precisa.

`./gradlew :harness:installDist` gera o `tyba-harness`, que grava e reproduz o tráfego HTTP e as páginas WebView de uma extensão e assina o `index.json` de um repositório.

<a id="documentation"></a>

## Documentação

Os documentos técnicos estão em inglês:

- [PRD](docs/PRD.md): o que o app faz e o que fica de fora.
- [ADRs](docs/adr/README.md): cada decisão de arquitetura e o porquê dela.
- [Arquitetura](ARCHITECTURE.md): os módulos e como os dados passam entre eles.
- [Plataformas](docs/platforms.md): builds, requisitos e como a interface muda entre as plataformas.
- [Estado](STATE.md): o que falta e os limites conhecidos.
- [Glossário](GLOSSARY.md): os termos que o código e os documentos usam.
- [AGENTS.md](AGENTS.md): como trabalhar no repositório (branches, verificações, releases).
- [Como contribuir](CONTRIBUTING.md), [Código de Conduta](CODE_OF_CONDUCT.md) e [Política de Segurança](SECURITY.md): relate vulnerabilidades em privado, nunca em uma issue pública.

Licença: [GPL-3.0](LICENSE). A API de extensões é Apache-2.0.
