// Deterministic fixture: every call receives the source id as its last argument; titles name the source they got.
// The "comics" source mirrors fake-channel's comic cm1 (same title, overlapping chapters, other sections); its page URLs are the literal
// prefix that testing/Showcase.kt swaps for the generated local images.
(() => {
  const BASE = "https://fake-sources.example.com/";
  const COMIC = "https://fake-sources.example.com/comic/";
  const T0 = 1763300000000, HOUR = 3600000;
  const items = (source, label) => [1, 2, 3].map((n) => ({
    id: source + n, type: source === "live" ? "live" : "video", title: label + " [" + source + "] " + n, url: BASE + "watch/" + source + n,
  }));

  // cm1 in fake-channel has 1, 2, 3, 10, 10.5, 11; the mirror lacks 2 and 11, has 4 and 12 instead, and splits the rest into three arcs.
  const MIRROR = { id: "fs-cm1", title: "Fixture Comic", creator: { id: "fs-mirror", name: "Fake Comics" },
    sections: [{ id: "a1", title: "Arc 1", number: 1, chapters: [1, 3] }, { id: "a2", title: "Arc 2", number: 2, chapters: [4, 10] }, { id: "a3", title: "Arc 3", number: 3, chapters: [10.5, 12] }] };
  const chapter = (section, n) => ({ id: MIRROR.id + "-c" + n, type: "comic", title: "Chapter " + n, url: BASE + "comic/" + MIRROR.id + "/" + n, creator: MIRROR.creator,
    thumbnail: COMIC + "page-1.png", publishedAtMillis: T0 - (50 - n) * HOUR,
    entry: { seriesId: MIRROR.id, seriesTitle: MIRROR.title, sectionId: section.id, section: section.number, number: n } });
  const card = { id: MIRROR.id, type: "comic", kind: "series", title: MIRROR.title, url: BASE + "comic/" + MIRROR.id, thumbnail: COMIC + "page-1.png", creator: MIRROR.creator };
  const PAGES = {
    1: ["page-1", "page-2", "page-3"], 3: ["page-3", "spread", "page-4"], 4: ["page-5", "page-6"],
    10: ["page-1", "small", "page-2"], 10.5: ["page-4", "page-5"], 12: ["page-6", "page-1", "page-2", "page-3"],
  };
  const SIZE = { spread: [2000, 1500], small: [900, 1400] };

  globalThis.extension = {
    // why: only a comic query answers on the comics source, so searches for other words keep returning the two video sources alone
    search: (query, cursor, source) => source === "comics" ? { items: /comic/i.test(query) ? [card] : [] } : { items: items(source, query) },
    feeds: (source) => [{ id: "main", title: "Main " + source }],
    feed: (cursor, section, source) => ({ items: source === "comics" ? [card] : items(source, "Feed " + section) }),
    series(id, source) {
      if (id !== MIRROR.id) throw new Error("fake-sources: no series " + id);
      return { id: MIRROR.id, title: MIRROR.title, url: BASE + "comic/" + MIRROR.id, poster: COMIC + "page-1.png", description: "A mirror of the fixture comic: other sections, some chapters missing.",
        genres: ["Fixture"], year: 2025, ongoing: true, creator: MIRROR.creator, type: "comic",
        sections: MIRROR.sections.map((s) => ({ id: s.id, title: s.title, number: s.number, entryCount: s.chapters.length })) };
    },
    section(seriesId, sectionId, cursor, source) {
      const section = seriesId === MIRROR.id && MIRROR.sections.find((s) => s.id === sectionId);
      if (!section) throw new Error("fake-sources: no section " + sectionId);
      return { items: section.chapters.map((n) => chapter(section, n)) };
    },
    pages(itemId, source) {
      const n = Number(/^fs-cm1-c([\d.]+)$/.exec(itemId)?.[1]);
      if (!PAGES[n]) throw new Error("fake-sources: no pages for " + itemId);
      return { images: PAGES[n].map((name) => ({ url: COMIC + name + ".png", width: (SIZE[name] || [1000, 1500])[0], height: (SIZE[name] || [1000, 1500])[1] })), headers: { Referer: BASE } };
    },
  };
})();
