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

  const find = (id) => {
    const m = /^(up|sh|lv|pv|rel|search)(\d+)$/.exec(id);
    return m ? video(id, "Item " + id, Number(m[2])) : video(id, "Item " + id, 1);
  };

  globalThis.extension = {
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
    feeds: () => [{ id: "trending", title: "Trending" }, { id: "recent", title: "Recent" }, { id: "views", title: "Most viewed" }],
    feed: (cursor, section) => cursor === "p2"
      ? { items: [7, 8, 9].map((n) => video(section + n, "More " + section + " " + n, n)) }
      : { items: [1, 2, 3, 4, 5, 6].map((n) => video(section + n, (section === "recent" ? "New upload " : section === "views" ? "Most viewed " : "Trending ") + n, n)), nextCursor: "p2" },
    search: (query, cursor) => ({ items: [1, 2, 3, 4].map((n) => video("search" + n, query + " " + n, n, {
      creator: { id: "fc-shorts", name: "Shorts Only" }, membersOnly: n === 3,
    })) }),
    detail: (id) => ({
      item: find(id), description: "Fixture item", views: 1234,
      chapters: [{ title: "Intro", startSeconds: 0 }, { title: "Main part", startSeconds: 95 }, { title: "Wrap-up", startSeconds: 380 }],
      related: [1, 2, 3, 4, 5, 6].map((n) => video("rel" + n, "Related video " + n, n, n === 4 || n === 5 ? { creator: { id: "fc-shorts", name: "Shorts Only" } } : {})).filter((v) => v.id !== id),
    }),
    // a sponsor block across the Intro/Main part boundary (95 s): the seek bar colours it in both chapters
    segments: (source, itemId, url) => [{ startSeconds: 80, endSeconds: 140, category: "sponsor" }],
    chat(id) {
      if (!/^lv\d+$/.test(id)) throw new Error("fake-channel: no chat for " + id);
      return { url: "wss://chat.fake-channel.example.com/" + id, send: ["JOIN " + id] };
    },
    chatParse(frames) {
      const messages = [], reply = [];
      for (const f of frames) {
        if (f === "PING") { reply.push("PONG"); continue; }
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
      return { streams: [{ url: BASE + id + ".mp4", kind: "progressive", height: 720 }] };
    },
  };
})();
