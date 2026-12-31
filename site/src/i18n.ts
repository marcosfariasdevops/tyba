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
  features: { title: string; previous: string; next: string; tag: string; iosLater: string; cards: [art: Art, title: string, text: string, isNew: boolean][] };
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
    title: "Tyba: everything you follow, in one feed",
    description: "A free, open-source app for videos, live streams, podcasts, comics, books and audiobooks. For Android, iOS, Linux, Windows and macOS, with no account.",
    nav: { features: "Features", sources: "Sources", download: "Download" },
    language: "Language",
    headline: "Everything you follow, in one feed",
    lead: "Tyba brings together videos, live streams, podcasts, comics, books and audiobooks, newest first. It has no account and no recommendation algorithm.",
    downloadFor: "Download for {system}",
    download: "Download Tyba",
    otherSystems: "Other systems",
    free: "Free and open source. Version {version}",
    shots: {
      feed: "Tyba on a computer: a feed that mixes films, comics, books, music and podcasts",
      phone: "Tyba on a phone: a series with its seasons and a button to continue",
      work: "A comic in Tyba, with its volumes, chapters and the page where reading stopped",
      network: "The network settings, with proxy, DNS-over-HTTPS and WireGuard",
    },
    kinds: "For watching, listening and reading",
    tiles: {
      video: ["Videos", "Channels and series with seasons, subtitles and skipped sponsor segments.", "12 min left"],
      podcast: ["Podcasts", "Add a feed by its address and keep listening in the background.", "41 min left"],
      book: ["Books", "EPUB files, by page or by scroll, in seven themes.", "27% read"],
      comic: ["Comics", "Page by page, two-page spreads or webtoon scroll.", "Page 7 of 24"],
      live: ["Live streams", "Watch and follow the live chat at the same time.", "Live now"],
      audio: ["Audiobooks", "All the chapters play as one book, with the time left in it.", "Chapter 3 of 8"],
    },
    features: {
      title: "What sets it apart",
      previous: "Previous",
      next: "Next",
      tag: "New version",
      iosLater: "What is tagged “New version” is not on iPhone and iPad yet.",
      cards: [
        ["translate", "On-device translation", "Titles, descriptions and subtitles, without the text leaving your device.", true],
        ["together", "Watch together", "On the same network or VPN, with no server in between.", false],
        ["sources", "One work, many sources", "The same series from different sources becomes one.", false],
        ["calendar", "Release calendar", "What you follow, on the day it usually comes out.", true],
        ["torrents", "Torrents", "Plays while it downloads. Not available on iPhone or iPad.", false],
        ["voice", "Voice typing", "Speak to fill in text boxes, recognised on your device.", true],
        ["uses", "What each extension uses", "The addresses it reaches and what it used.", true],
      ],
    },
    library: {
      title: "It remembers where you stopped",
      text: "Continue opens the exact page, episode or minute. Works sit in lists such as In progress, Planned and Completed, or in lists you make, by rules or by describing them to the AI.",
      facts: [
        ["One page per story", "Link a series to its comic, or join all the channels of one creator."],
        ["Your lists elsewhere", "Sign in to AniList or MyAnimeList and your progress goes there too."],
        ["Ready for a trip", "Download videos, chapters, books and audiobooks to use offline."],
      ],
    },
    sources: {
      title: "You choose the sources",
      text: "Tyba comes with no content of its own. Podcasts need only an address. Every other source is an extension that runs in a sandbox, and nothing is installed until you pick it.",
      rows: [
        ["Your own servers", "Jellyfin, Plex, Navidrome, Komga, Kavita, Calibre-Web"],
        ["Open collections", "Project Gutenberg, Standard Ebooks, Internet Archive, LibriVox, Wikimedia Commons, NASA"],
        ["Channels and feeds", "Podcasts by address, PeerTube, Owncast, Telegram channels (with your own API key; not on iPhone or iPad)"],
        ["Links you already have", "Torrents and magnet links (not on iPhone or iPad)"],
        ["What you already follow", "Import from YouTube Takeout, NewPipe, FreeTube, Mihon or an OPML file"],
      ],
    },
    privacy: {
      title: "Your devices talk to each other, not to us",
      text: "There is no Tyba server and no telemetry.",
      facts: [
        ["Direct sync", "Pair two devices with a QR code. Subscriptions, history, progress and playlists go straight from one to the other."],
        ["Your network rules", "Send feeds, extensions, images, playback and downloads through a proxy, encrypted DNS or a built-in WireGuard tunnel. If the tunnel drops, they stop. Sync between your devices stays direct."],
        ["App lock", "Protect the whole app with your phone's lock on Android and iOS, or with a PIN or password on the other systems."],
        ["SFW mode", "A filter hides or blurs adult content on screen."],
      ],
    },
    get: {
      title: "Download Tyba {version}",
      text: "Every file comes from the project's GitHub releases.",
      needs: { android: "Android 10 or later", ios: "iPhone or iPad with iOS 17 or later", linux: "Flatpak, or AppImage on Ubuntu 24.04, Fedora 40, Debian 13 or later", windows: "Windows 10 or later, 64-bit", macos: "macOS 11 or later" },
      installer: "Installer",
      appleSilicon: "Apple silicon",
      obtainium: "keeps it updated",
      unsignedWindows: "Not signed yet, so Windows shows a warning the first time.",
      unsignedMac: "Not signed yet, so macOS shows a warning the first time.",
      iosNote: "Not on the App Store. You install it from a computer and sign it with your own Apple account; with a free account, you repeat that every 7 days. Your own servers need HTTPS.",
      addSource: "add the source",
      iosSteps: "How to install",
      iosComputer: "from a computer",
      iosGuide: "README.md#iphone-and-ipad-ios-17",
      mpv: "To play media, first install mpv with Homebrew:",
    },
    footer: { license: "Tyba is free software under the GPL-3.0 license.", source: "Source code", docs: "Documentation", extensions: "Extensions", notes: "Release notes", security: "Report a security problem" },
  },
  pt: {
    title: "Tyba: tudo o que você segue, num só feed",
    description: "Um app gratuito e de código aberto para vídeos, lives, podcasts, quadrinhos, livros e audiolivros. Para Android, iOS, Linux, Windows e macOS, sem conta.",
    nav: { features: "Recursos", sources: "Fontes", download: "Baixar" },
    language: "Idioma",
    headline: "Tudo o que você segue, num só feed",
    lead: "O Tyba reúne vídeos, lives, podcasts, quadrinhos, livros e audiolivros, do mais novo ao mais antigo. Sem conta e sem algoritmo de recomendação.",
    downloadFor: "Baixar para {system}",
    download: "Baixar o Tyba",
    otherSystems: "Outros sistemas",
    free: "Gratuito e de código aberto. Versão {version}",
    shots: {
      feed: "O Tyba no computador: um feed que mistura filmes, quadrinhos, livros, músicas e podcasts",
      phone: "O Tyba no celular: uma série com as temporadas e um botão para continuar",
      work: "Um quadrinho no Tyba, com os volumes, os capítulos e a página onde a leitura parou",
      network: "As configurações de rede, com proxy, DNS-over-HTTPS e WireGuard",
    },
    kinds: "Para assistir, ouvir e ler",
    tiles: {
      video: ["Vídeos", "Canais e séries com temporadas, legendas e patrocínios pulados.", "Faltam 12 min"],
      podcast: ["Podcasts", "Adicione um feed pelo endereço e ouça em segundo plano.", "Faltam 41 min"],
      book: ["Livros", "Arquivos EPUB, por página ou com rolagem, em sete temas.", "27% lido"],
      comic: ["Quadrinhos", "Uma página, página dupla ou rolagem de webtoon.", "Página 7 de 24"],
      live: ["Lives", "Assista e acompanhe o chat ao mesmo tempo.", "Ao vivo agora"],
      audio: ["Audiolivros", "Os capítulos tocam como um livro só, com o tempo que falta.", "Capítulo 3 de 8"],
    },
    features: {
      title: "O que ele faz de diferente",
      previous: "Anterior",
      next: "Próximo",
      tag: "Nova versão",
      iosLater: "O que tem a etiqueta “Nova versão” ainda não chegou ao iPhone e ao iPad.",
      cards: [
        ["translate", "Tradução no aparelho", "Títulos, descrições e legendas, sem o texto sair dele.", true],
        ["together", "Assistir junto", "Na mesma rede ou VPN, sem servidor no meio.", false],
        ["sources", "Uma obra, várias fontes", "A mesma série de fontes diferentes vira uma só.", false],
        ["calendar", "Calendário de lançamentos", "O que você segue, no dia em que costuma sair.", true],
        ["torrents", "Torrents", "Toca enquanto baixa. Não disponível no iPhone nem no iPad.", false],
        ["voice", "Ditado por voz", "Fale para preencher caixas de texto, com a voz reconhecida no aparelho.", true],
        ["uses", "O que cada extensão usa", "Os endereços que ela acessa e o que usou.", true],
      ],
    },
    library: {
      title: "Ele lembra onde você parou",
      text: "Continuar abre a página, o episódio ou o minuto exato. As obras ficam em listas como Em andamento, Planejado e Concluído, ou nas listas que você criar, por regras ou descrevendo o que quer para a IA.",
      facts: [
        ["Uma página por história", "Ligue uma série ao quadrinho dela, ou junte todos os canais de um criador."],
        ["Suas listas em outros sites", "Entre no AniList ou no MyAnimeList e seu progresso também vai para lá."],
        ["Pronto para a viagem", "Baixe vídeos, capítulos, livros e audiolivros para usar sem internet."],
      ],
    },
    sources: {
      title: "Você escolhe as fontes",
      text: "O Tyba não traz conteúdo próprio. Podcasts só precisam do endereço. Toda outra fonte é uma extensão que roda isolada, e nada é instalado até você escolher.",
      rows: [
        ["Seus próprios servidores", "Jellyfin, Plex, Navidrome, Komga, Kavita, Calibre-Web"],
        ["Acervos abertos", "Project Gutenberg, Standard Ebooks, Internet Archive, LibriVox, Wikimedia Commons, NASA"],
        ["Canais e feeds", "Podcasts pelo endereço, PeerTube, Owncast, canais do Telegram (com a sua própria chave de API; exceto no iPhone e no iPad)"],
        ["Links que você já tem", "Torrents e links magnet (exceto no iPhone e no iPad)"],
        ["O que você já segue", "Importe do YouTube Takeout, NewPipe, FreeTube, Mihon ou de um arquivo OPML"],
      ],
    },
    privacy: {
      title: "Seus aparelhos falam entre si, não com a gente",
      text: "Não existe servidor do Tyba nem telemetria.",
      facts: [
        ["Sincronização direta", "Pareie dois aparelhos com um QR code. Inscrições, histórico, progresso e playlists vão direto de um para o outro."],
        ["Suas regras de rede", "Passe feeds, extensões, imagens, reprodução e downloads por um proxy, DNS criptografado ou túnel WireGuard integrado. Se o túnel cair, eles param. A sincronização entre seus aparelhos continua direta."],
        ["Bloqueio do app", "Proteja o app inteiro com o bloqueio do celular no Android e no iOS, ou com PIN ou senha nos outros sistemas."],
        ["Modo SFW", "Um filtro esconde ou borra o que é adulto nas telas."],
      ],
    },
    get: {
      title: "Baixe o Tyba {version}",
      text: "Todos os arquivos vêm das versões publicadas no GitHub do projeto.",
      needs: { android: "Android 10 ou mais novo", ios: "iPhone ou iPad com iOS 17 ou mais novo", linux: "Flatpak, ou AppImage no Ubuntu 24.04, Fedora 40, Debian 13 ou mais novo", windows: "Windows 10 ou mais novo, 64 bits", macos: "macOS 11 ou mais novo" },
      installer: "Instalador",
      appleSilicon: "Apple Silicon",
      obtainium: "mantém atualizado",
      unsignedWindows: "Ainda não é assinado, então o Windows mostra um aviso na primeira vez.",
      unsignedMac: "Ainda não é assinado, então o macOS mostra um aviso na primeira vez.",
      iosNote: "Não está na App Store. Você instala pelo computador e assina com a sua própria conta Apple; com uma conta gratuita, repete isso a cada 7 dias. Seus próprios servidores precisam de HTTPS.",
      addSource: "adicionar a fonte",
      iosSteps: "Como instalar",
      iosComputer: "pelo computador",
      iosGuide: "README.pt-BR.md#iphone-e-ipad-ios-17",
      mpv: "Para reproduzir mídia, instale antes o mpv pelo Homebrew:",
    },
    footer: { license: "O Tyba é software livre, com licença GPL-3.0.", source: "Código-fonte", docs: "Documentação", extensions: "Extensões", notes: "Notas de versão", security: "Relatar um problema de segurança" },
  },
  zh: {
    title: "Tyba：你关注的一切，汇成一个动态",
    description: "免费开源应用，汇集视频、直播、播客、漫画、图书和有声书。支持 Android、iOS、Linux、Windows 和 macOS，无需账号。",
    nav: { features: "功能", sources: "来源", download: "下载" },
    language: "语言",
    headline: "你关注的一切，汇成一个动态",
    lead: "Tyba 把视频、直播、播客、漫画、图书和有声书汇集在一起，最新的排在最前。无需账号，也没有推荐算法。",
    downloadFor: "下载 {system} 版",
    download: "下载 Tyba",
    otherSystems: "其他系统",
    free: "免费开源，版本 {version}",
    shots: {
      feed: "电脑上的 Tyba：电影、漫画、图书、音乐和播客汇集在同一个动态中",
      phone: "手机上的 Tyba：一部剧集的各季和继续观看按钮",
      work: "Tyba 中的一部漫画：分卷、章节和上次读到的页码",
      network: "网络设置：代理、DNS-over-HTTPS 和 WireGuard",
    },
    kinds: "观看、收听、阅读",
    tiles: {
      video: ["视频", "频道与分季剧集，支持字幕，并可跳过赞助片段。", "剩余 12 分钟"],
      podcast: ["播客", "按地址添加订阅源，可在后台继续收听。", "剩余 41 分钟"],
      book: ["图书", "EPUB 文件，分页或滚动阅读，七种主题。", "已读 27%"],
      comic: ["漫画", "单页、双页展开或条漫滚动。", "第 7 / 24 页"],
      live: ["直播", "边看直播，边看实时聊天。", "正在直播"],
      audio: ["有声书", "所有章节作为一本书连续播放，并显示剩余时间。", "第 3 / 8 章"],
    },
    features: {
      title: "与众不同之处",
      previous: "上一个",
      next: "下一个",
      tag: "新版本",
      iosLater: "标有“新版本”的功能尚未在 iPhone 和 iPad 上提供。",
      cards: [
        ["translate", "设备端翻译", "翻译标题、简介和字幕，文字不会离开你的设备。", true],
        ["together", "一起观看", "在同一网络或 VPN 内，中间没有服务器。", false],
        ["sources", "一部作品，多个来源", "不同来源的同一部剧集合并为一部。", false],
        ["calendar", "发布日历", "你关注的内容，按通常的发布日排列。", true],
        ["torrents", "种子下载", "边下边播。iPhone 和 iPad 上不可用。", false],
        ["voice", "语音输入", "说话即可填写文本框，语音在设备上识别。", true],
        ["uses", "扩展用了什么", "查看扩展访问的地址以及用过什么。", true],
      ],
    },
    library: {
      title: "记得你停在哪里",
      text: "点按“继续”，直接回到上次的页、集或分钟。作品按“进行中”“计划中”“已完成”等列表整理，也可以按规则或向 AI 描述来创建自己的列表。",
      facts: [
        ["一个故事，一个页面", "把剧集与它的漫画关联起来，或合并同一创作者的所有频道。"],
        ["同步到其他网站的列表", "登录 AniList 或 MyAnimeList，进度也会推送过去。"],
        ["出门前先下载", "下载视频、漫画章节、图书和有声书，离线也能使用。"],
      ],
    },
    sources: {
      title: "来源由你选择",
      text: "Tyba 本身不附带任何内容。播客只需填写地址，其他来源都是在沙箱中运行的扩展，在你选择之前不会安装任何扩展。",
      rows: [
        ["你自己的服务器", "Jellyfin、Plex、Navidrome、Komga、Kavita、Calibre-Web"],
        ["开放馆藏", "Project Gutenberg、Standard Ebooks、Internet Archive、LibriVox、Wikimedia Commons、NASA"],
        ["频道与订阅源", "按地址添加的播客、PeerTube、Owncast、Telegram 频道（使用你自己的 API 密钥；不支持 iPhone 和 iPad）"],
        ["你手头的链接", "种子文件和磁力链接（不支持 iPhone 和 iPad）"],
        ["你已经关注的内容", "从 YouTube Takeout、NewPipe、FreeTube、Mihon 或 OPML 文件导入"],
      ],
    },
    privacy: {
      title: "你的设备彼此直连，不经过我们",
      text: "没有 Tyba 服务器，也没有遥测。",
      facts: [
        ["直接同步", "用二维码配对两台设备，订阅、历史、进度和播放列表直接在设备之间传输。"],
        ["网络由你决定", "让订阅源、扩展、图片、播放和下载经过代理、加密 DNS 或内置的 WireGuard 隧道。隧道断开时，它们随即停止。设备之间的同步仍为直连。"],
        ["应用锁", "Android 和 iOS 上使用设备锁，其他系统上使用 PIN 或密码，保护整个应用。"],
        ["SFW 模式", "一个筛选项即可隐藏或模糊成人内容。"],
      ],
    },
    get: {
      title: "下载 Tyba {version}",
      text: "所有文件均来自本项目的 GitHub Releases。",
      needs: { android: "Android 10 或更高版本", ios: "iPhone 或 iPad，iOS 17 或更高版本", linux: "Flatpak，或 AppImage（Ubuntu 24.04、Fedora 40、Debian 13 或更高版本）", windows: "Windows 10 或更高版本，64 位", macos: "macOS 11 或更高版本" },
      installer: "安装程序",
      appleSilicon: "Apple 芯片",
      obtainium: "自动保持更新",
      unsignedWindows: "安装包尚未签名，首次打开时 Windows 会显示警告。",
      unsignedMac: "安装包尚未签名，首次打开时 macOS 会显示警告。",
      iosNote: "未在 App Store 上架。需要在电脑上安装，并用你自己的 Apple 账户签名；使用免费账户时，每 7 天需重新安装一次。你自己的服务器需使用 HTTPS。",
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
