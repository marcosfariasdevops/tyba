// Deterministic fixture extension for tests and scripts/shots.sh: no network, fixed data, no clock or randomness.
// Load it in a dev build: `tyba-harness index <out> <key> harness/fixtures/fake-channel`, serve <out> on
// http://localhost:<port>/ and add http://localhost:<port>/index.json as a repo.
(() => {
  const BASE = "https://fake-channel.example.com/";
  const T0 = 1763300000000, HOUR = 3600000;
  const FC = { id: "fc-full", name: "Fake Channel" };
  const MEMBERS = "Join this channel to get access to members-only content";

  const video = (id, title, i, extra) => Object.assign({
    id, type: "video", title, url: BASE + "watch/" + id, creator: FC,
    thumbnail: BASE + "thumb/" + id + ".jpg", durationSeconds: 300 + i * 61, publishedAtMillis: T0 - i * HOUR,
  }, extra || {});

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
      description: "A fixture channel with every tab.", subscribers: 1250000, tabs: ["videos", "shorts", "live", "playlists", "community"] },
    "fc-plain": { id: "fc-plain", name: "Plain Channel", url: BASE + "c/fc-plain", avatar: BASE + "avatar.jpg", description: "No tabs reported.", subscribers: 1000 },
    "fc-shorts": { id: "fc-shorts", name: "Shorts Only", url: BASE + "c/fc-shorts", avatar: BASE + "avatar.jpg", subscribers: 5000, tabs: ["shorts"] },
  };

  const SHOW = { id: "sr1", title: "Fixture Show" };
  const SECTIONS = [{ id: "s1", title: "Season 1", number: 1, entryCount: 4 }, { id: "s2", title: "Season 2", number: 2, entryCount: 3 }];
  const episode = (s, e) => video("sr1-s" + s + "e" + e, "Episode " + e, (2 - s) * 10 + (5 - e), {
    entry: { seriesId: SHOW.id, seriesTitle: SHOW.title, sectionId: "s" + s, section: s, number: e },
  });
  const sectionEntries = (sectionId) => {
    const section = SECTIONS.find((x) => x.id === sectionId);
    if (!section) throw new Error("fake-channel: no section " + sectionId);
    return Array.from({ length: section.entryCount }, (_, i) => episode(section.number, i + 1));
  };
  const showCard = { id: SHOW.id, type: "video", kind: "series", title: SHOW.title, url: BASE + "show/sr1", thumbnail: BASE + "thumb/sr1.jpg", creator: FC };

  const find = (id) => {
    const ep = /^sr1-s(\d+)e(\d+)$/.exec(id);
    if (ep) return episode(Number(ep[1]), Number(ep[2]));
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
    uploads: (id, cursor) => uploads(cursor),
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
    feeds: () => [{ id: "trending", title: "Trending" }, { id: "recent", title: "Recent" }, { id: "views", title: "Most viewed" }, { id: "episodes", title: "Latest episodes" }],
    feed: (cursor, section) => section === "episodes"
      ? { items: [showCard, ...sectionEntries("s2").reverse()] }
      : cursor === "p2"
      ? { items: [7, 8, 9].map((n) => video(section + n, "More " + section + " " + n, n)) }
      : { items: [1, 2, 3, 4, 5, 6].map((n) => video(section + n, (section === "recent" ? "New upload " : section === "views" ? "Most viewed " : "Trending ") + n, n)), nextCursor: "p2" },
    search: (query, cursor) => ({ items: [1, 2, 3, 4].map((n) => video("search" + n, query + " " + n, n, {
      creator: { id: "fc-shorts", name: "Shorts Only" }, membersOnly: n === 3,
    })) }),
    detail: (id) => ({
      item: find(id), description: "Fixture item", views: 1234, ...(PARTS[id] || {}),
      chapters: [{ title: "Intro", startSeconds: 0 }, { title: "Main part", startSeconds: 95 }, { title: "Wrap-up", startSeconds: 380 }],
      related: [1, 2, 3, 4, 5, 6].map((n) => video("rel" + n, "Related video " + n, n, n === 4 || n === 5 ? { creator: { id: "fc-shorts", name: "Shorts Only" } } : {})).filter((v) => v.id !== id),
    }),
    series(id) {
      if (id !== SHOW.id) throw new Error("fake-channel: no series " + id);
      return { id: SHOW.id, title: SHOW.title, url: BASE + "show/sr1", poster: BASE + "thumb/sr1.jpg", banner: BASE + "banner.jpg",
        description: "A fixture series with two seasons.", genres: ["Comedy", "Fixture"], year: 2025, ongoing: true, creator: FC, sections: SECTIONS };
    },
    section(seriesId, sectionId, cursor) {
      if (seriesId !== SHOW.id) throw new Error("fake-channel: no series " + seriesId);
      return { items: sectionEntries(sectionId) };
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
      const out = { streams: [{ url: BASE + id + ".mp4", kind: "progressive", height: 720 }] };
      if (id === "up1") out.subtitles = [
        { url: BASE + "up1.en.vtt", language: "en", label: "English" },
        { url: BASE + "up1.zh.json", language: "zh", label: "Chinese", format: "bcc" },
      ];
      return out;
    },
  };
})();
