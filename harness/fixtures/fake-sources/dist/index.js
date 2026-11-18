// Deterministic fixture: every call receives the source id as its last argument; titles name the source they got.
(() => {
  const BASE = "https://fake-sources.example.com/";
  const items = (source, label) => [1, 2, 3].map((n) => ({
    id: source + n, type: source === "live" ? "live" : "video", title: label + " [" + source + "] " + n, url: BASE + "watch/" + source + n,
  }));
  globalThis.extension = {
    search: (query, cursor, source) => ({ items: items(source, query) }),
    feeds: (source) => [{ id: "main", title: "Main " + source }],
    feed: (cursor, section, source) => ({ items: items(source, "Feed " + section) }),
  };
})();
