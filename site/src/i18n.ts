// Every text of the page, by language. Names of the app's screens and lists are the app's own (composeResources/values*).
export const languages = {
  en: { name: "English", tag: "en", flag: "US", path: "" },
  pt: { name: "Português", tag: "pt-BR", flag: "BR", path: "pt-br/" },
  zh: { name: "简体中文", tag: "zh-Hans", flag: "CN", path: "zh-cn/" },
} as const;
export type Lang = keyof typeof languages;

export type Art = "translate" | "together" | "sources" | "calendar" | "torrents" | "voice" | "uses";
type Fact = [title: string, text: string];
interface Texts {
  title: string;
  description: string;
  nav: { features: string; sources: string; download: string };
  language: string;
  headline: string;
  lead: string;
  downloadFor: string;
  download: string;
  otherSystems: string;
  free: string;
  shots: { feed: string; phone: string; work: string; network: string };
  kinds: string;
  tiles: Record<"video" | "podcast" | "book" | "comic" | "live" | "audio", [title: string, text: string, progress: string]>;
  features: { title: string; previous: string; next: string; cards: [art: Art, title: string, text: string][] };
  library: { title: string; text: string; facts: Fact[] };
  sources: { title: string; text: string; rows: Fact[] };
  privacy: { title: string; text: string; facts: Fact[] };
  get: {
    title: string;
    text: string;
    needs: Record<"android" | "ios" | "linux" | "windows" | "macos", string>;
    installer: string;
    appleSilicon: string;
    obtainium: string;
    unsignedWindows: string;
    unsignedMac: string;
    iosNote: string;
    addSource: string;
    iosSteps: string;
    iosComputer: string;
    /** The README's installation steps in this language, from the repository's root. */
    iosGuide: string;
    mpv: string;
  };
  footer: { license: string; source: string; docs: string; extensions: string; notes: string; security: string };
}

export const texts: Record<Lang, Texts> = {
  en: {
    title: "Tyba: videos, podcasts, comics and books in one feed",
    description: "Open-source app for videos, live streams, podcasts, comics, books and audiobooks. Android, iOS, Linux, Windows and macOS. No account.",
    nav: { features: "Features", sources: "Sources", download: "Download" },
    language: "Language",
    headline: "Videos, podcasts, comics and books in one feed",
    lead: "Tyba puts what you follow in one list, newest first. No account, and no recommendation algorithm.",
    downloadFor: "Download for {system}",
    download: "Download Tyba",
    otherSystems: "Other systems",
    free: "Free and open source. Version {version}",
    shots: {
      feed: "Tyba on a computer: a feed with films, comics, books, music and podcasts",
      phone: "Tyba on a phone: a series with its seasons and a Continue button",
      work: "A comic in Tyba, with volumes, chapters and the page where reading stopped",
      network: "Network settings: proxy, DNS-over-HTTPS and WireGuard",
    },
    kinds: "Watch, listen and read",
    tiles: {
      video: ["Videos", "Channels and series with seasons. It shows subtitles and skips sponsor segments.", "12 min left"],
      podcast: ["Podcasts", "Paste a feed address. Playback keeps going in the background.", "41 min left"],
      book: ["Books", "EPUB files, page by page or scrolling, with seven themes.", "27% read"],
      comic: ["Comics", "One page, two-page spreads, or webtoon scroll.", "Page 7 of 24"],
      live: ["Live streams", "The stream and the live chat on the same screen.", "Live now"],
      audio: ["Audiobooks", "Chapters play as one book. Shows the time left.", "Chapter 3 of 8"],
    },
    features: {
      title: "Also in the app",
      previous: "Previous",
      next: "Next",
      cards: [
        ["translate", "On-device translation", "Titles, descriptions and subtitles. The text stays on the device."],
        ["together", "Watch together", "Same network or VPN. Everyone opens it on their own device."],
        ["sources", "One work, several sources", "You can join the same series from two sources into one work."],
        ["calendar", "Release calendar", "Past and expected releases of what you follow, by day."],
        ["torrents", "Torrents", "Starts playing while the file is still downloading. Not on iPhone or iPad."],
        ["voice", "Voice typing", "Speak into a text box. Speech is recognised on the device."],
        ["uses", "What an extension used", "The addresses it may reach, and what it asked the app to do."],
      ],
    },
    library: {
      title: "Keeps the place you stopped",
      text: "Continue opens the same page, episode or minute. Works go in lists such as In progress, Planned and Completed, or in lists you make with rules. With AI on, you can describe a list instead.",
      facts: [
        ["A series and its comic", "Link a series to its comic, or put one creator's channels on a single page."],
        ["AniList and MyAnimeList", "Sign in and Tyba sends your progress there too."],
        ["Offline", "Save videos, chapters, books and audiobooks to use without a connection."],
      ],
    },
    sources: {
      title: "Sources",
      text: "Tyba ships with no catalogue of its own. A podcast only needs its feed address. Everything else is an extension in a sandbox, and nothing installs until you pick it.",
      rows: [
        ["Your own servers", "Jellyfin, Plex, Navidrome, Komga, Kavita, Calibre-Web"],
        ["Open collections", "Project Gutenberg, Standard Ebooks, Internet Archive, LibriVox, Wikimedia Commons, NASA"],
        ["Channels and feeds", "Podcasts by address, PeerTube, Owncast, Telegram channels (your own API key; not on iPhone or iPad)"],
        ["Links you already have", "Torrents and magnet links (not on iPhone or iPad)"],
        ["What you already follow", "Import from YouTube Takeout, NewPipe, FreeTube, Mihon or an OPML file"],
      ],
    },
    privacy: {
      title: "Sync stays between your devices",
      text: "No Tyba server. No telemetry.",
      facts: [
        ["Direct sync", "Pair two devices with a QR code. Subscriptions, history, progress and playlists go from one device to the other."],
        ["Your network rules", "Feeds, extensions, images, playback and downloads can go through a proxy, encrypted DNS or the built-in WireGuard tunnel. If the tunnel drops, they stop. Sync between your devices stays direct."],
        ["App lock", "Lock the whole app with the phone lock on Android and iOS, or with a PIN or password on the other systems."],
        ["SFW mode", "Hides or blurs adult content on screen."],
      ],
    },
    get: {
      title: "Download Tyba {version}",
      text: "The files are the ones on the project's GitHub releases.",
      needs: { android: "Android 10 or later", ios: "iPhone or iPad with iOS 17 or later", linux: "Flatpak, or AppImage on Ubuntu 24.04, Fedora 40, Debian 13 or later", windows: "Windows 10 or later, 64-bit", macos: "macOS 11 or later" },
      installer: "Installer",
      appleSilicon: "Apple silicon",
      obtainium: "keeps it updated",
      unsignedWindows: "Not signed yet, so Windows shows a warning the first time.",
      unsignedMac: "Not signed yet, so macOS shows a warning the first time.",
      iosNote: "Not on the App Store. You install it from a computer and sign it with your own Apple account. With a free account, you do that again every 7 days. Your own servers need HTTPS.",
      addSource: "add the source",
      iosSteps: "How to install",
      iosComputer: "from a computer",
      iosGuide: "README.md#iphone-and-ipad-ios-17",
      mpv: "To play media, first install mpv with Homebrew:",
    },
    footer: { license: "Tyba is free software under the GPL-3.0 license.", source: "Source code", docs: "Documentation", extensions: "Extensions", notes: "Release notes", security: "Report a security problem" },
  },
  pt: {
    title: "Tyba: vídeos, podcasts, quadrinhos e livros num feed",
    description: "App de código aberto para vídeos, lives, podcasts, quadrinhos, livros e audiolivros. Android, iOS, Linux, Windows e macOS. Sem conta.",
    nav: { features: "Recursos", sources: "Fontes", download: "Baixar" },
    language: "Idioma",
    headline: "Vídeos, podcasts, quadrinhos e livros num feed",
    lead: "O Tyba junta o que você segue numa lista, do mais novo para o mais antigo. Sem conta e sem algoritmo de recomendação.",
    downloadFor: "Baixar para {system}",
    download: "Baixar o Tyba",
    otherSystems: "Outros sistemas",
    free: "Gratuito e de código aberto. Versão {version}",
    shots: {
      feed: "O Tyba no computador: um feed com filmes, quadrinhos, livros, músicas e podcasts",
      phone: "O Tyba no celular: uma série com as temporadas e o botão Continuar",
      work: "Um quadrinho no Tyba, com volumes, capítulos e a página onde a leitura parou",
      network: "Configurações de rede: proxy, DNS-over-HTTPS e WireGuard",
    },
    kinds: "Assistir, ouvir e ler",
    tiles: {
      video: ["Vídeos", "Canais e séries com temporadas. Tem legendas e pula os trechos patrocinados.", "Faltam 12 min"],
      podcast: ["Podcasts", "Cole o endereço do feed. Continua tocando em segundo plano.", "Faltam 41 min"],
      book: ["Livros", "Arquivos EPUB, página a página ou com rolagem, em sete temas.", "27% lido"],
      comic: ["Quadrinhos", "Uma página, página dupla ou rolagem de webtoon.", "Página 7 de 24"],
      live: ["Lives", "A live e o chat na mesma tela.", "Ao vivo agora"],
      audio: ["Audiolivros", "Os capítulos tocam como um livro só. Mostra o tempo que falta.", "Capítulo 3 de 8"],
    },
    features: {
      title: "Mais coisas do app",
      previous: "Anterior",
      next: "Próximo",
      cards: [
        ["translate", "Tradução no aparelho", "Títulos, descrições e legendas. O texto fica no aparelho."],
        ["together", "Assistir junto", "Na mesma rede ou VPN. Cada um abre no próprio aparelho."],
        ["sources", "Uma obra, várias fontes", "Dá para juntar a mesma série de duas fontes numa obra só."],
        ["calendar", "Calendário de lançamentos", "O que já saiu e o que deve sair do que você segue, por dia."],
        ["torrents", "Torrents", "Começa a tocar enquanto o arquivo ainda baixa. Não tem no iPhone nem no iPad."],
        ["voice", "Ditado por voz", "Fale numa caixa de texto. A voz é reconhecida no aparelho."],
        ["uses", "O que uma extensão usou", "Os endereços que ela pode acessar, e o que pediu para o app fazer."],
      ],
    },
    library: {
      title: "Guarda o ponto em que você parou",
      text: "Continuar abre a mesma página, o mesmo episódio ou o mesmo minuto. As obras ficam em listas como Em andamento, Planejado e Concluído, ou nas que você monta com regras. Com a IA ligada, dá para descrever a lista.",
      facts: [
        ["A série e o quadrinho", "Ligue uma série ao quadrinho dela, ou junte os canais de um criador numa página."],
        ["AniList e MyAnimeList", "Entre na conta e o Tyba manda o progresso para lá também."],
        ["Sem internet", "Baixe vídeos, capítulos, livros e audiolivros para usar offline."],
      ],
    },
    sources: {
      title: "Fontes",
      text: "O Tyba não vem com catálogo próprio. Podcast só precisa do endereço do feed. O resto é extensão, rodando isolada, e nada é instalado até você escolher.",
      rows: [
        ["Seus próprios servidores", "Jellyfin, Plex, Navidrome, Komga, Kavita, Calibre-Web"],
        ["Acervos abertos", "Project Gutenberg, Standard Ebooks, Internet Archive, LibriVox, Wikimedia Commons, NASA"],
        ["Canais e feeds", "Podcasts pelo endereço, PeerTube, Owncast, canais do Telegram (com a sua chave de API; não tem no iPhone nem no iPad)"],
        ["Links que você já tem", "Torrents e links magnet (não tem no iPhone nem no iPad)"],
        ["O que você já segue", "Importe do YouTube Takeout, NewPipe, FreeTube, Mihon ou de um arquivo OPML"],
      ],
    },
    privacy: {
      title: "A sincronização fica entre os seus aparelhos",
      text: "Sem servidor do Tyba. Sem telemetria.",
      facts: [
        ["Sincronização direta", "Pareie dois aparelhos com um QR code. Inscrições, histórico, progresso e playlists vão de um aparelho para o outro."],
        ["Suas regras de rede", "Feeds, extensões, imagens, reprodução e downloads podem passar por proxy, DNS criptografado ou o túnel WireGuard do app. Se o túnel cair, eles param. A sincronização entre os seus aparelhos continua direta."],
        ["Bloqueio do app", "Trave o app inteiro com o bloqueio do celular no Android e no iOS, ou com PIN ou senha nos outros sistemas."],
        ["Modo SFW", "Esconde ou borra o que é adulto nas telas."],
      ],
    },
    get: {
      title: "Baixe o Tyba {version}",
      text: "Os arquivos são os das versões publicadas no GitHub do projeto.",
      needs: { android: "Android 10 ou mais novo", ios: "iPhone ou iPad com iOS 17 ou mais novo", linux: "Flatpak, ou AppImage no Ubuntu 24.04, Fedora 40, Debian 13 ou mais novo", windows: "Windows 10 ou mais novo, 64 bits", macos: "macOS 11 ou mais novo" },
      installer: "Instalador",
      appleSilicon: "Apple Silicon",
      obtainium: "mantém atualizado",
      unsignedWindows: "Ainda não é assinado, então o Windows mostra um aviso na primeira vez.",
      unsignedMac: "Ainda não é assinado, então o macOS mostra um aviso na primeira vez.",
      iosNote: "Não está na App Store. Você instala pelo computador e assina com a sua conta Apple. Com uma conta gratuita, isso se repete a cada 7 dias. Seus próprios servidores precisam de HTTPS.",
      addSource: "adicionar a fonte",
      iosSteps: "Como instalar",
      iosComputer: "pelo computador",
      iosGuide: "README.pt-BR.md#iphone-e-ipad-ios-17",
      mpv: "Para reproduzir mídia, instale antes o mpv pelo Homebrew:",
    },
    footer: { license: "O Tyba é software livre, com licença GPL-3.0.", source: "Código-fonte", docs: "Documentação", extensions: "Extensões", notes: "Notas de versão", security: "Relatar um problema de segurança" },
  },
  zh: {
    title: "Tyba：视频、播客、漫画和图书，放在一个动态里",
    description: "开源应用，用来看、听、读视频、直播、播客、漫画、图书和有声书。支持 Android、iOS、Linux、Windows 和 macOS。不用账号。",
    nav: { features: "功能", sources: "来源", download: "下载" },
    language: "语言",
    headline: "视频、播客、漫画和图书，放在一个动态里",
    lead: "Tyba 把你关注的内容排成一列，新的在前。不用账号，也没有推荐算法。",
    downloadFor: "下载 {system} 版",
    download: "下载 Tyba",
    otherSystems: "其他系统",
    free: "免费开源，版本 {version}",
    shots: {
      feed: "电脑上的 Tyba：动态里有电影、漫画、图书、音乐和播客",
      phone: "手机上的 Tyba：一部剧集的各季，以及继续按钮",
      work: "Tyba 里的一部漫画：分卷、章节，以及上次读到的页",
      network: "网络设置：代理、DNS-over-HTTPS 和 WireGuard",
    },
    kinds: "看、听、读",
    tiles: {
      video: ["视频", "频道和分季剧集。有字幕，也能跳过赞助片段。", "剩余 12 分钟"],
      podcast: ["播客", "贴上订阅地址即可。可以在后台继续听。", "剩余 41 分钟"],
      book: ["图书", "EPUB 文件，分页或滚动，七种主题。", "已读 27%"],
      comic: ["漫画", "单页、双页，或条漫滚动。", "第 7 / 24 页"],
      live: ["直播", "直播和聊天在同一屏。", "正在直播"],
      audio: ["有声书", "各章连着播，并显示整本还剩多久。", "第 3 / 8 章"],
    },
    features: {
      title: "应用里还有这些",
      previous: "上一个",
      next: "下一个",
      cards: [
        ["translate", "在设备上翻译", "翻译标题、简介和字幕。文字留在设备上。"],
        ["together", "一起观看", "同一网络或 VPN。每个人在自己的设备上打开。"],
        ["sources", "一部作品，多个来源", "同一部剧集来自两个来源时，你可以合成一部作品。"],
        ["calendar", "发布日历", "你关注的内容，按天列出已发布和预计发布的。"],
        ["torrents", "种子", "文件还在下载时就能开始播放。iPhone 和 iPad 上没有。"],
        ["voice", "语音输入", "对着文本框说话。语音在设备上识别。"],
        ["uses", "扩展用过什么", "它可以访问的地址，以及它让应用做了什么。"],
      ],
    },
    library: {
      title: "记下你停在哪",
      text: "点“继续”会打开同一页、同一集或同一分钟。作品放在“进行中”“计划中”“已完成”等列表，也可以按规则自建列表。打开 AI 后，可以用一句话描述列表。",
      facts: [
        ["剧集和它的漫画", "把剧集和对应的漫画连起来，或把同一作者的频道放在一页。"],
        ["AniList 和 MyAnimeList", "登录后，进度也会写到那边。"],
        ["离线", "下载视频、章节、图书和有声书，没网也能用。"],
      ],
    },
    sources: {
      title: "来源",
      text: "Tyba 自己不带片库。播客只要订阅地址。其他来源都是在沙箱里跑的扩展，你选之前不会安装。",
      rows: [
        ["你自己的服务器", "Jellyfin、Plex、Navidrome、Komga、Kavita、Calibre-Web"],
        ["开放馆藏", "Project Gutenberg、Standard Ebooks、Internet Archive、LibriVox、Wikimedia Commons、NASA"],
        ["频道与订阅源", "按地址添加的播客、PeerTube、Owncast、Telegram 频道（用你自己的 API 密钥；iPhone 和 iPad 上没有）"],
        ["你手头的链接", "种子文件和磁力链接（iPhone 和 iPad 上没有）"],
        ["你已经关注的内容", "从 YouTube Takeout、NewPipe、FreeTube、Mihon 或 OPML 文件导入"],
      ],
    },
    privacy: {
      title: "设备之间，直接同步",
      text: "没有 Tyba 服务器，也没有遥测。",
      facts: [
        ["直接同步", "用二维码配对两台设备。订阅、历史、进度和播放列表从一台传到另一台。"],
        ["网络由你定", "订阅源、扩展、图片、播放和下载可以走代理、加密 DNS，或应用里的 WireGuard 隧道。隧道断了，它们就停。设备之间的同步仍是直连。"],
        ["应用锁", "Android 和 iOS 用手机锁锁住整个应用，其他系统用 PIN 或密码。"],
        ["SFW 模式", "在屏幕上隐藏或模糊成人内容。"],
      ],
    },
    get: {
      title: "下载 Tyba {version}",
      text: "文件来自本项目的 GitHub Releases。",
      needs: { android: "Android 10 或更高版本", ios: "iPhone 或 iPad，iOS 17 或更高版本", linux: "Flatpak，或 AppImage（Ubuntu 24.04、Fedora 40、Debian 13 或更高版本）", windows: "Windows 10 或更高版本，64 位", macos: "macOS 11 或更高版本" },
      installer: "安装程序",
      appleSilicon: "Apple 芯片",
      obtainium: "自动保持更新",
      unsignedWindows: "安装包尚未签名，首次打开时 Windows 会显示警告。",
      unsignedMac: "安装包尚未签名，首次打开时 macOS 会显示警告。",
      iosNote: "未在 App Store 上架。需要在电脑上安装，并用你自己的 Apple 账户签名。免费账户每 7 天要再装一次。你自己的服务器需使用 HTTPS。",
      addSource: "添加软件源",
      iosSteps: "安装方法",
      iosComputer: "需要电脑",
      iosGuide: "README.zh-CN.md#iphone-与-ipadios-17",
      mpv: "播放媒体前，请先用 Homebrew 安装 mpv：",
    },
    footer: { license: "Tyba 是自由软件，采用 GPL-3.0 许可证。", source: "源代码", docs: "文档", extensions: "扩展", notes: "版本说明", security: "报告安全问题" },
  },
};

export const fill = (text: string, values: Record<string, string>) => text.replace(/\{(\w+)\}/g, (_, key) => values[key]);
