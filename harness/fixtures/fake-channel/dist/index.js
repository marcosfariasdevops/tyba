// Deterministic fixture extension for tests and the :app:desktopApp:shots render: no network, fixed data, no clock or randomness.
// Load it in a dev build: `tyba-harness index <out> <key> harness/fixtures/fake-channel`, serve <out> on
// http://localhost:<port>/ and add http://localhost:<port>/index.json as a repo.
(() => {
  const BASE = "https://fake-channel.example.com/";
  const T0 = 1763300000000, HOUR = 3600000;
  const FC = { id: "fc-full", name: "Fake Channel" };
  const FCC = { id: "fc-clips", name: "Fake Channel Clips" };
  const MEMBERS = "Join this channel to get access to members-only content";

  const video = (id, title, i, extra) => Object.assign({
    id, type: "video", title, url: BASE + "watch/" + id, creator: FC,
    thumbnail: BASE + "thumb/" + id + ".jpg", durationSeconds: 300 + i * 61, publishedAtMillis: T0 - i * HOUR,
  }, extra || {});

  // why: a clips channel with its own uploads, so a media link can group it with another channel
  const clips = () => [1, 2, 3, 4].map((n) => video("ck" + n, "Clip " + n, n, { creator: FCC }));
  const uploads = (cursor) => cursor === "p2"
    ? { items: [7, 8, 9].map((n) => video("up" + n, "Upload " + n, n)) }
    : { items: [1, 2, 3, 4, 5, 6].map((n) => video("up" + n, "Upload " + n, n, n === 2 || n === 5 ? { membersOnly: true } : {})), nextCursor: "p2" };

  const post = (id, i, extra) => Object.assign({
    id, url: BASE + "post/" + id, creator: FC, publishedAtMillis: T0 - i * HOUR, likes: 100 * (i + 1), comments: 10 * (i + 1),
  }, extra);

  const posts = (cursor) => cursor === "p2"
    ? { items: [
        post("po5", 5, { text: "One more text post." }),
        post("po6", 6, { text: "Poll without results", poll: { choices: [{ text: "Yes" }, { text: "No" }] } }),
      ] }
    : { items: [
        post("po1", 1, { text: "A long post.\n\nIt has several paragraphs and lines.\nLine three of the first paragraph goes here, long enough to wrap in a narrow column.\n\nLast paragraph.", membersOnly: true }),
        post("po2", 2, { text: "Two pictures", images: [BASE + "img/1.jpg", BASE + "img/2.jpg"] }),
        post("po3", 3, { text: "Watch this", video: video("emb1", "Embedded video", 3) }),
        post("po4", 4, { text: "Pick one", poll: { choices: [{ text: "Cats", votePercent: 52.5 }, { text: "Dogs", votePercent: 30 }, { text: "Birds", votePercent: 17.5 }], totalVotes: 2048 } }),
      ], nextCursor: "p2" };

  const creators = {
    "fc-full": { id: "fc-full", name: "Fake Channel", url: BASE + "c/fc-full", avatar: BASE + "avatar.jpg", banner: BASE + "banner.jpg",
      description: "A fixture channel with every tab.", subscribers: 1250000, tabs: ["videos", "shorts", "live", "playlists", "community"],
      externalIds: { youtube: "UCfixture0000000000000001" } },
    "fc-plain": { id: "fc-plain", name: "Plain Channel", url: BASE + "c/fc-plain", avatar: BASE + "avatar.jpg", description: "No tabs reported.", subscribers: 1000 },
    "fc-clips": { id: "fc-clips", name: "Fake Channel Clips", url: BASE + "c/fc-clips", avatar: BASE + "avatar.jpg", description: "Short clips from Fake Channel.", subscribers: 2500 },
    "fc-shorts": { id: "fc-shorts", name: "Shorts Only", url: BASE + "c/fc-shorts", avatar: BASE + "avatar.jpg", subscribers: 5000, tabs: ["shorts"] },
  };

  // Video series: sr1 is the show; sr2 is titled exactly like the comic cm1 below, so media links can group a video series with a comic.
  const SHOWS = {
    sr1: { id: "sr1", title: "Fixture Show", description: "A fixture series with two seasons.", genres: ["Comedy", "Fixture"], banner: true,
      sections: [{ id: "s1", title: "Season 1", number: 1, entryCount: 4 }, { id: "s2", title: "Season 2", number: 2, entryCount: 3 }] },
    sr2: { id: "sr2", title: "Fixture Comic", description: "A fixture video series that shares its title with the comic.", genres: ["Fixture"],
      sections: [{ id: "s1", title: "Season 1", number: 1, entryCount: 3 }, { id: "s2", title: "Season 2", number: 2, entryCount: 2 }] },
  };
  const SHOW = SHOWS.sr1;
  const episode = (show, s, e) => video(show.id + "-s" + s + "e" + e, "Episode " + e, (2 - s) * 10 + (5 - e), {
    entry: { seriesId: show.id, seriesTitle: show.title, sectionId: "s" + s, section: s, number: e },
  });
  const sectionEntries = (show, sectionId) => {
    const section = show.sections.find((x) => x.id === sectionId);
    if (!section) throw new Error("fake-channel: no section " + sectionId);
    return Array.from({ length: section.entryCount }, (_, i) => episode(show, section.number, i + 1));
  };
  const showCard = (show) => ({ id: show.id, type: "video", kind: "series", title: show.title, url: BASE + "show/" + show.id, thumbnail: BASE + "thumb/" + show.id + ".jpg", creator: FC });

  // Comics: two works. cm1 is paged right to left with two volumes; cm2 sets no readingMode (the host default) and is one long strip.
  // COMIC is the one prefix the screenshot seed rewrites to the local page images it generates (testing/ComicPages.kt); keep it a literal.
  const COMIC = "https://fake-channel.example.com/comic/";
  const COMICS = {
    cm1: { id: "cm1", title: "Fixture Comic", readingMode: "paged-rtl", externalIds: { mal: "1" }, description: "A fixture comic: two volumes, a double-page spread, chapter 10.5.",
      sections: [{ id: "v1", title: "Volume 1", number: 1, entryCount: 3 }, { id: "v2", title: "Volume 2", number: 2, entryCount: 3 }],
      chapters: { v1: [1, 2, 3], v2: [10, 10.5, 11] } },
    cm2: { id: "cm2", title: "Fixture Webtoon", description: "A fixture webtoon: one section, one tall strip per chapter.",
      sections: [{ id: "w1", title: "Season 1", number: 1, entryCount: 2 }], chapters: { w1: [1, 2] } },
  };
  const comicChapter = (comic, sectionId, n) => {
    const section = comic.sections.find((x) => x.id === sectionId);
    return { id: comic.id + "-c" + n, type: "comic", title: "Chapter " + n, url: BASE + "comic/" + comic.id + "/" + n, creator: FC,
      thumbnail: COMIC + "page-1.png", publishedAtMillis: T0 - (50 - n) * HOUR,
      entry: { seriesId: comic.id, seriesTitle: comic.title, sectionId, section: section.number, number: n },
      // API 1.29.0: one chapter shows counts, one is listed but cannot open
      ...(comic.id === "cm1" && n === 1 ? { stats: { views: 1200, likes: 34, comments: 5 } } : {}),
      ...(comic.id === "cm2" && n === 2 ? { unavailable: "Licensed elsewhere" } : {}) };
  };
  const comicCard = (comic) => ({ id: comic.id, type: "comic", kind: "series", title: comic.title, url: BASE + "comic/" + comic.id, thumbnail: COMIC + "page-1.png", creator: FC });
  // page images by name: page-N 1000x1500, small 900x1400, spread 2000x1500 (a double-page scan), strip 800x12000, tail 800x1600
  const IMG = { "page-1": [1000, 1500], "page-2": [1000, 1500], "page-3": [1000, 1500], "page-4": [1000, 1500], "page-5": [1000, 1500], "page-6": [1000, 1500],
    small: [900, 1400], spread: [2000, 1500], strip: [800, 12000], tail: [800, 1600] };
  const PAGES = {
    "cm1-c1": ["page-1", "page-2", "spread", "page-3", "small", "page-4"],
    "cm1-c2": ["page-5", "page-6", "page-1", "page-2"],
    "cm1-c3": ["page-3", "spread", "page-4"],
    "cm1-c10": ["page-1", "page-2", "page-3"],
    "cm1-c10.5": ["page-4", "page-5"],
    "cm1-c11": ["page-6", "small", "page-1"],
    "cm2-c1": ["strip", "tail"],
    "cm2-c2": ["strip", "strip", "tail"],
  };

  const find = (id) => {
    const ch = /^(cm\d+)-c([\d.]+)$/.exec(id);
    if (ch && COMICS[ch[1]]) {
      const comic = COMICS[ch[1]], sectionId = Object.keys(comic.chapters).find((k) => comic.chapters[k].includes(Number(ch[2])));
      if (sectionId) return comicChapter(comic, sectionId, Number(ch[2]));
    }
    const ep = /^(sr\d+)-s(\d+)e(\d+)$/.exec(id);
    if (ep && SHOWS[ep[1]]) return episode(SHOWS[ep[1]], Number(ep[2]), Number(ep[3]));
    if (/^ck\d+$/.test(id)) return video(id, "Clip " + id.slice(2), Number(id.slice(2)), { creator: FCC });
    const m = /^(up|sh|lv|pv|rel|search)(\d+)$/.exec(id);
    return m ? video(id, "Item " + id, Number(m[2])) : video(id, "Item " + id, 1);
  };

  const B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
  const b64enc = (str) => { // ASCII only
    let out = "";
    for (let i = 0; i < str.length; i += 3) {
      const n = (str.charCodeAt(i) << 16) | ((str.charCodeAt(i + 1) || 0) << 8) | (str.charCodeAt(i + 2) || 0);
      out += B64[(n >> 18) & 63] + B64[(n >> 12) & 63] + (i + 1 < str.length ? B64[(n >> 6) & 63] : "=") + (i + 2 < str.length ? B64[n & 63] : "=");
    }
    return out;
  };
  const b64dec = (b64) => {
    let out = "", bits = 0, acc = 0;
    for (const c of b64.replace(/=+$/, "")) {
      acc = (acc << 6) | B64.indexOf(c); bits += 6;
      if (bits >= 8) { bits -= 8; out += String.fromCharCode((acc >> bits) & 255); }
    }
    return out;
  };
  let binaryChat = false;

  const partList = (prefix, n, label) => Array.from({ length: n }, (_, i) => ({
    id: prefix + "-" + (i + 1), title: label + " " + (i + 1), durationSeconds: 120 + i * 30, thumbnail: BASE + "thumb/" + prefix + "-" + (i + 1) + ".jpg",
  }));
  const PARTS = {
    pt1: { partsKind: "parts", parts: partList("pt1", 3, "Part") },
    ep1: { partsKind: "episodes", parts: partList("ep1", 4, "Episode") },
  };

  globalThis.extension = {
    // comments below the video: timestamps, a pinned chapter list, hearts and replies
    comments(id, cursor) {
      const who = (k) => ({ id: "u" + k, name: ["mika_draws", "Tomás R.", "pixelpanda", "Joana", "late night viewer", "RetroFan84", "kaito", "Bea Ferraz"][k % 8] });
      const H = 3600000;
      if (cursor && cursor.startsWith("r:")) {
        return { items: [
          { id: cursor + "-1", text: "2:41 exactly, I rewatched it 5 times", author: who(3), publishedAtMillis: T0 - 2 * H, likes: 40 },
          { id: cursor + "-2", text: "Same here lol", author: who(6), publishedAtMillis: T0 - H, likes: 3, hearted: true },
        ] };
      }
      const c = (n, text, extra) => Object.assign({ id: id + "-k" + n, text, author: who(n), publishedAtMillis: T0 - n * 5 * H, likes: 900 - n * 37 }, extra || {});
      return { items: [
        c(0, "Chapters, since the video has none:\n0:00 Intro\n1:15 The setup\n2:40 The big moment\n7:30 Building the rig\n12:05 First test\n18:20 It breaks\n21:30 The fix\n27:45 Final thoughts", { pinned: true, byCreator: true, author: FC, likes: 4200 }),
        c(1, "2:40 omg they really did that?", { replies: 2, repliesCursor: "r:" + id + "-k1" }),
        c(2, "The jump at 2:42 got me"),
        c(3, "2:40 I screamed", { hearted: true }),
        c(4, "12:05 that first test was so tense"),
        c(5, "Nobody talking about 12:07? the sound it made"),
        c(6, "Loved the whole thing. The editing is great, and the music fits perfectly."),
        c(7, "21:30 the fix was so simple in the end 😂", { replies: 4, repliesCursor: "r:" + id + "-k7" }),
        c(8, "18:20 called it"),
        c(9, "18:22 when it snapped I jumped"),
        c(10, "2:39 → 2:45 is the best six seconds on this platform"),
        c(11, "First time here, subscribed!"),
        c(12, "7:30 what glue is that?"),
        c(13, "21:33 the face he made 💀"),
        c(14, "27:50 wholesome ending"),
        c(15, "Anyone else rewatching 2:40 for the 10th time"),
      ] };
    },
    timedComments(id, from) {
      const KINDS = ["scroll", "top", "bottom"], COLORS = ["#ffffff", "#ff5555", "#55ff55", "#5599ff"];
      const comments = [];
      for (let k = 0; k < 6 && from < 600; k++) {
        const n = Math.round(from / 10) + k, at = from + k * 10;
        comments.push({ id: id + "-c" + n, text: "Comment " + n, atSeconds: at, position: KINDS[n % 3], author: "viewer" + (n % 5),
          ...(n % 4 === 0 ? {} : { color: COLORS[n % 4] }) });
      }
      return { comments, untilSeconds: from >= 600 ? null : from + 60 };
    },
    creator(id) {
      if (!creators[id]) throw new Error("gone");
      return creators[id];
    },
    uploads: (id, cursor) => id === "fc-clips" ? { items: clips() } : uploads(cursor),
    tabItems(id, tab, cursor) {
      if (tab === "shorts") return { items: [1, 2, 3, 4, 5, 6, 7, 8].map((n) => video("sh" + n, "Short " + n, n, { durationSeconds: 15 + n * 5 })) };
      if (tab === "live") {
        const items = [{ id: "lv0", type: "live", title: "Live now", url: BASE + "watch/lv0", creator: FC, thumbnail: BASE + "thumb/lv0.jpg", publishedAtMillis: T0 }];
        for (let n = 1; n <= 4; n++) items.push(video("lv" + n, "Past stream " + n, n * 24));
        return { items };
      }
      throw new Error("unsupported tab: " + tab);
    },
    playlists: (id, cursor) => ({ items: [["pl1", "Starters", 3], ["pl2", "Deep dives", 12], ["pl3", "Archive", 40], ["pl4", "Empty-ish", null]].map(([pid, title, n], i) => {
      const p = { id: pid, title, url: BASE + "playlist/" + pid, thumbnail: BASE + "thumb/" + pid + ".jpg", creator: FC };
      if (n !== null) p.itemCount = n;
      return p;
    }) }),
    playlist: (id, cursor) => ({ items: [1, 2, 3].map((n) => video("pv" + n, "Playlist video " + n, n, n === 2 ? { membersOnly: true } : {})) }),
    posts: (id, cursor) => posts(cursor),
    feeds: () => [{ id: "trending", title: "Trending" }, { id: "recent", title: "Recent" }, { id: "views", title: "Most viewed" }, { id: "episodes", title: "Latest episodes" }, { id: "comics", title: "Comics" }, { id: "shows", title: "Shows" }, { id: "clips", title: "Clips" }],
    feed: (cursor, section) => section === "episodes"
      ? { items: [showCard(SHOW), ...sectionEntries(SHOW, "s2").reverse()] }
      : section === "shows"
      ? { items: [showCard(SHOWS.sr2)] }
      : section === "clips"
      ? { items: clips() }
      : section === "comics"
      ? { items: [comicCard(COMICS.cm1), comicCard(COMICS.cm2)] }
      : cursor === "p2"
      ? { items: [7, 8, 9].map((n) => video(section + n, "More " + section + " " + n, n)) }
      : { items: [1, 2, 3, 4, 5, 6].map((n) => video(section + n, (section === "recent" ? "New upload " : section === "views" ? "Most viewed " : "Trending ") + n, n)), nextCursor: "p2" },
    // why: "clips" finds the clips channel, "Fixture Comic" finds three works with one title (comic, video series, and the mirror in fake-sources)
    search: (query, cursor) => /clips/i.test(query) ? { items: clips() } : /fixture comic/i.test(query) ? { items: [comicCard(COMICS.cm1), showCard(SHOWS.sr2)] } : ({ items: [1, 2, 3, 4].map((n) => video("search" + n, query + " " + n, n, {
      creator: { id: "fc-shorts", name: "Shorts Only" }, membersOnly: n === 3,
    })) }),
    detail: (id) => ({
      item: find(id), description: "Fixture item", views: 1234, ...(PARTS[id] || {}),
      chapters: [{ title: "Intro", startSeconds: 0 }, { title: "Main part", startSeconds: 95 }, { title: "Wrap-up", startSeconds: 380 }],
      related: [1, 2, 3, 4, 5, 6].map((n) => video("rel" + n, "Related video " + n, n, n === 4 || n === 5 ? { creator: { id: "fc-shorts", name: "Shorts Only" } } : {})).filter((v) => v.id !== id),
    }),
    series(id) {
      if (COMICS[id]) {
        const c = COMICS[id];
        return Object.assign({ id: c.id, title: c.title, url: BASE + "comic/" + c.id, poster: COMIC + "page-1.png", description: c.description,
          genres: ["Fixture"], year: 2025, ongoing: true, creator: FC, type: "comic", sections: c.sections }, c.readingMode ? { readingMode: c.readingMode } : {},
          c.externalIds ? { externalIds: c.externalIds } : {});
      }
      const show = SHOWS[id];
      if (!show) throw new Error("fake-channel: no series " + id);
      return Object.assign({ id: show.id, title: show.title, url: BASE + "show/" + show.id, poster: BASE + "thumb/" + show.id + ".jpg" }, show.banner ? { banner: BASE + "banner.jpg" } : {},
        { description: show.description, genres: show.genres, year: 2025, ongoing: true, creator: FC, sections: show.sections });
    },
    section(seriesId, sectionId, cursor) {
      if (COMICS[seriesId]) {
        const comic = COMICS[seriesId];
        if (!comic.chapters[sectionId]) throw new Error("fake-channel: no section " + sectionId);
        return { items: comic.chapters[sectionId].map((n) => comicChapter(comic, sectionId, n)) };
      }
      if (!SHOWS[seriesId]) throw new Error("fake-channel: no series " + seriesId);
      return { items: sectionEntries(SHOWS[seriesId], sectionId) };
    },
    pages(itemId) {
      if (!PAGES[itemId]) throw new Error("fake-channel: no pages for " + itemId);
      return { images: PAGES[itemId].map((name) => ({ url: COMIC + name + ".png", width: IMG[name][0], height: IMG[name][1] })), headers: { Referer: BASE } };
    },
    // a sponsor block across the Intro/Main part boundary (95 s): the seek bar colours it in both chapters
    segments: (source, itemId, url) => [{ startSeconds: 80, endSeconds: 140, category: "sponsor" }],
    chat(id) {
      if (id === "lvb") { binaryChat = true; return { url: "wss://chat.fake-channel.example.com/lvb", send: [b64enc("JOIN lvb")], binary: true }; }
      if (!/^lv\d+$/.test(id)) throw new Error("fake-channel: no chat for " + id);
      return { url: "wss://chat.fake-channel.example.com/" + id, send: ["JOIN " + id] };
    },
    chatParse(frames) {
      const messages = [], reply = [];
      for (const raw of frames) {
        const f = binaryChat ? b64dec(raw) : raw;
        if (f === "PING") { reply.push(binaryChat ? b64enc("PONG") : "PONG"); continue; }
        const m = /^MSG (\S+) (\d+) (\S+) (\S+) (.*)$/.exec(f);
        if (!m) continue;
        const [, id, time, author, color, text] = m;
        const parts = text.split(/(:[a-z]+:)/).filter((s) => s !== "").map((s) => {
          const e = /^:([a-z]+):$/.exec(s);
          return e ? { emote: { name: e[1], image: BASE + "emote/" + e[1] + ".png" } } : { text: s };
        });
        const badges = author.startsWith("mod_") ? [{ name: "moderator", image: BASE + "badge/moderator.png" }]
          : author.startsWith("sub_") ? [{ name: "subscriber" }] : [];
        messages.push(Object.assign({ id, author, badges, parts, timeMillis: Number(time) }, color === "-" ? {} : { color }));
      }
      return { messages, reply };
    },
    streams(id) {
      if (id === "up2" || id === "up5" || id === "pv2" || id === "search3") throw new Error(MEMBERS);
      if (id === "bot1") throw new Error("Sign in to confirm you're not a bot. This helps protect our community.\nyoutube: LOGIN_REQUIRED");
      const out = { streams: [{ url: BASE + id + ".mp4", kind: "progressive", height: 720 }] };
      if (id === "up1") out.subtitles = [
        { url: BASE + "up1.en.vtt", language: "en", label: "English" },
        { url: BASE + "up1.zh.json", language: "zh", label: "Chinese", format: "bcc" },
      ];
      return out;
    },
  };
})();
