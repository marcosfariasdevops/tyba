# Home page

The project's page, <https://marcosfariasdevops.github.io/tyba/>, is an [Astro](https://astro.build) project in `site/`. It is one page, built to static files, in every language the page has.

## Content

- `site/src/components/Home.astro` is the whole page; `site/src/i18n.ts` holds its texts, one entry for each language. A test compares them, so none is missing a text.
- Languages: English at the root, Brazilian Portuguese in `pt-br/` and Simplified Chinese in `zh-cn/`. A new language is an entry in `site/src/i18n.ts`, a page in `site/src/pages/`, a flag in `site/src/flags/` that `site/src/components/Flag.astro` lists, and its captures.
- The language menu shows a flag beside each language's own name, so nobody has to read a language to find their own. The flags come from country-flag-icons (MIT, `docs/licenses/country-flag-icons.txt`).
- The texts name only what a release has. The captures come from `dev`, so the page goes online for the first time with the release that has those screens.

## Downloads

`site/src/release.ts` asks the GitHub API, while the page is built, for the newest release that has every package, and the page links straight to the files. A release still being uploaded is skipped. The script in the page only picks the button for the visitor's system; without it, the button leads to the list of downloads. Visitors' browsers never call GitHub's API, and the page loads nothing from another host: fonts and images are its own.

## App captures

`site/src/assets/<screen>-<language>.png` are the app's own screens, drawn offscreen in the dark theme at twice the size, in the page's language. Every work in them is in the public domain and the covers were drawn for the page, so no capture shows a protected cover.

## Publishing

`.github/workflows/site.yml` builds and tests the page on a pull request that touches `site/`. On a push to `dev` that touches it, the same build goes to GitHub Pages, but only when Pages is on for the repository (Settings > Pages > Source: GitHub Actions): that setting is what puts the site online or takes it down. The last job of `.github/workflows/release.yml` starts the workflow again, so the version and the links follow each release.

To work on it: `npm ci`, `npm run dev` and `npm test` in `site/`, with Node 24.
