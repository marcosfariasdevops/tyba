// The source AltStore Classic and SideStore read to install and update the iPhone and iPad app (docs/site.md).
import { assetOf, type GitHubRelease, versionOf } from "./release.ts";

const repo = "https://github.com/marcosfariasdevops/tyba";
const home = "https://marcosfariasdevops.github.io/tyba/";

/** Where the site serves the source. People's apps keep this address, so it never changes. */
export const sourceAddress = `${home}altstore.json`;

export function addSourceLinks(address: string) {
  const url = encodeURIComponent(address);
  return { altstore: `altstore://source?url=${url}`, sidestore: `sidestore://source?url=${url}` };
}

// why: AltStore refuses an app whose permissions differ from the source's, so they are read from the app's own Info.plist
const usageDescriptions = (infoPlist: string) =>
  Object.fromEntries([...infoPlist.matchAll(/<key>(NS\w+UsageDescription)<\/key>\s*<string>([^<]*)<\/string>/g)].map((m) => [m[1], m[2]]));

// why: the release's notes are Markdown with commit hashes, which these apps show as they are
const plain = (notes: string) => notes.replace(/^#+ |\*\*| \((?:[0-9a-f]{7,40})\)$/gm, "").trim();

export function altStoreSource(releases: GitHubRelease[], infoPlist: string) {
  const versions = releases
    .filter((release) => !release.draft && !release.prerelease)
    .flatMap((release) => {
      const file = assetOf(release, "ios.ipa");
      if (!file) return [];
      const version = versionOf(release);
      return [
        {
          version,
          // why: ios.yml gives the build the release's version as its build number too, and AltStore compares both with the file
          buildVersion: version,
          date: release.published_at,
          localizedDescription: plain(release.body ?? ""),
          downloadURL: file.browser_download_url,
          size: file.size,
          minOSVersion: "17.0",
        },
      ];
    });
  if (!versions.length) throw new Error("no release on GitHub has an iOS file for the source");
  const about = "A free, open-source app for videos, live streams, podcasts, comics, books and audiobooks, with no account.";
  return {
    name: "Tyba",
    subtitle: "Videos, podcasts, comics and books",
    description: about,
    iconURL: `${home}icon.png`,
    website: home,
    tintColor: "#7B2FF7",
    apps: [
      {
        name: "Tyba",
        bundleIdentifier: "io.gitlab.marcosfariasdev.tyba",
        developerName: "marcosfariasdevops",
        subtitle: "Videos, podcasts, comics and books",
        localizedDescription: `${about}\n\nSource code: ${repo}`,
        iconURL: `${home}icon.png`,
        tintColor: "#7B2FF7",
        category: "entertainment",
        versions,
        appPermissions: { entitlements: [] as string[], privacy: usageDescriptions(infoPlist) },
      },
    ],
    news: [] as never[],
  };
}
