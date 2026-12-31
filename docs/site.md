# Home page

The project's page, <https://marcosfariasdevops.github.io/tyba/>, is an [Astro](https://astro.build) project in `site/`. It is one page, built to static files, in every language the page has.

## Content

- `site/src/components/Home.astro` is the whole page; `site/src/i18n.ts` holds its texts, one entry for each language. A test compares them.
- Languages: English at the root, Brazilian Portuguese in `pt-br/` and Simplified Chinese in `zh-cn/`. A new language is an entry in `site/src/i18n.ts`, a page in `site/src/pages/`, a flag in `site/src/flags/` that `site/src/components/Flag.astro` lists, and its captures (`recordCaptures` in `sharedUI/build.gradle.kts`).
- The language menu shows a flag beside each language's own name. The flags come from country-flag-icons (MIT, `docs/licenses/country-flag-icons.txt`).
- The carousel under the kinds of media shows what sets the app apart, with abstract drawings (`site/src/components/Art.astro`) instead of captures, and a tag on what the newest version brought. While the iOS file is of an older version, a line says that the tagged features are not on iPhone and iPad yet. Drop a tag once a later version is out.
- The texts name only what a release has. The captures are of the release it offers.

## Downloads

`site/src/release.ts` asks the GitHub API, while the page is built, for the newest release that has every package, and the page links straight to the files. A release still being uploaded is skipped. The iOS file comes some time after the others, so the page offers the previous one until `.github/workflows/ios.yml` attaches it and starts a new build. The script in the page only picks the button for the visitor's system; without it, the button leads to the list of downloads. Visitors' browsers never call GitHub's API, and the page loads nothing from another host.

## AltStore and SideStore source

The page serves `altstore.json`, which AltStore Classic and SideStore read to install and update the iPhone and iPad app; the iOS row has a button for each to add it. `site/src/altstore.ts` lists, newest first, the releases among the ten newest that have `tyba-<version>-ios.ipa`, so it follows each release with the rest of the page. The permissions it declares are the usage descriptions of `iosApp/Tyba/Info.plist`, since these apps refuse a file whose permissions differ. Its address never changes, because people's apps keep it. AltStore PAL is another format, for notarized apps, and the source does not serve it.

## F-Droid repository

The page serves Tyba's own F-Droid repository at `fdroid/repo`, which F-Droid clients read to install and update the Android app; the Android row has a button that adds it. It is not the official F-Droid catalogue. Its address never changes, because people's clients keep it.

- `scripts/release/fdroid-repo.sh` builds it with fdroidserver (pinned in `packaging/fdroid/requirements.txt` and `build-requirements.txt`) from the APKs of the newest release that has one for every ABI, without the universal one. The APKs keep the release's signature, so someone who installed one from GitHub or Obtainium updates without reinstalling. The app's texts for it are in `packaging/fdroid/metadata`.
- The index is signed with the APK's release key (the `ANDROID_KEYSTORE_B64` and `ANDROID_KEYSTORE_PASS` secrets), and `site.yml` carries that certificate's fingerprint. So the page's publication holds the key that signs app updates, in a job that runs no npm package. `scripts/release/fdroid-key.sh` moves the index to a key of its own, setting the `FDROID_KEYSTORE_B64` and `FDROID_KEYSTORE_PASS` secrets and the `FDROID_FINGERPRINT` variable; everyone who added the repository then has to add it again.
- A pull request that runs the workflow builds the repository with a throwaway key and publishes nothing.

## App captures

The captures are the app's own screens, drawn offscreen in the dark theme at twice the size, in each language. `./gradlew :sharedUI:recordCaptures` records them into `sharedUI/build/captures` (`SiteCapturesTest`, `SiteLibrary`); the Chinese ones need Noto Sans CJK. Every work in them is in the public domain and `site/covers.mjs` drew the covers.

- Every release records them from its own code and attaches `tyba-<version>-captures.zip` (`.github/workflows/release.yml`). A failure there holds no package.
- The page's build takes the captures of the release it offers (`npm run captures`). The ones in `site/src/assets` serve a release without any, and local work.
- The page serves each one at `captures/<screen>-<language>.png`, a fixed address for the README.
- The golden check records the English ones too, so a screen change that breaks a capture fails on its pull request.

## Publishing

`.github/workflows/site.yml` builds and tests the page on a pull request that touches `site/`, `iosApp/Tyba/Info.plist`, `scripts/release/fdroid-repo.sh` or `packaging/fdroid/`. On a push to `dev` that touches any of them, the same build goes to GitHub Pages, with the repository, but only when Pages is on for the repository (Settings > Pages > Source: GitHub Actions): that setting is what puts the site online or takes it down. The last job of `.github/workflows/release.yml` starts the workflow again, so the version and the links follow each release.

To work on it: `npm ci`, `npm run dev` and `npm test` in `site/`, with Node 24.
