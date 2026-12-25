// The files the page offers, read from GitHub when the site is built, so a new release needs no edit here.
interface Asset {
  name: string;
  state: string;
  size: number;
  browser_download_url: string;
}
export interface GitHubRelease {
  tag_name: string;
  published_at: string;
  body: string | null;
  draft: boolean;
  prerelease: boolean;
  assets: Asset[];
}

const endings = {
  apk: "android.apk",
  flatpak: "linux-x64.flatpak",
  flatpakArm: "linux-arm64.flatpak",
  appImage: "linux-x64.AppImage",
  appImageArm: "linux-arm64.AppImage",
  msi: "windows-x64.msi",
  macArm: "macos-arm64.dmg",
  macIntel: "macos-x64.dmg",
} as const;
export type FileKey = keyof typeof endings;
export interface Release {
  version: string;
  files: Record<FileKey, { url: string; size: string }>;
  /** The app captures release.yml recorded from this release's code; releases up to 0.16.0 have none. */
  captures?: string;
  /** The newest iOS file up to this release; releases up to 0.16.0 have none. */
  ios?: { version: string; url: string; size: string };
}

export const sizeLabel = (bytes: number) => `${Math.round(bytes / 1_000_000)} MB`;

export const versionOf = (release: GitHubRelease) => release.tag_name.replace(/^v/, "");

export function assetOf(release: GitHubRelease, ending: string) {
  return release.assets.find((a) => a.state === "uploaded" && a.name === `tyba-${versionOf(release)}-${ending}`);
}

// why: the iOS file is attached over an hour after the others (ios.yml), so the page offers the one before until then, instead of waiting
function newestIos(releases: GitHubRelease[]): Release["ios"] {
  for (const release of releases) {
    const asset = assetOf(release, "ios.ipa");
    if (asset) return { version: versionOf(release), url: asset.browser_download_url, size: sizeLabel(asset.size) };
  }
}

// why: the release's jobs upload side by side, so the newest one can still miss a file while the site builds
export function newestComplete(releases: GitHubRelease[]): Release {
  const published = releases.filter((r) => !r.draft && !r.prerelease);
  for (const [index, release] of published.entries()) {
    const found = Object.entries(endings).map(([key, ending]) => {
      const asset = assetOf(release, ending);
      return asset && [key, { url: asset.browser_download_url, size: sizeLabel(asset.size) }];
    });
    if (found.every(Boolean)) {
      const files = Object.fromEntries(found as [string, object][]) as Release["files"];
      return {
        version: versionOf(release),
        files,
        captures: assetOf(release, "captures.zip")?.browser_download_url,
        ios: newestIos(published.slice(index)),
      };
    }
    console.warn(`${release.tag_name} misses a file the page offers, so the page takes an older release`);
  }
  throw new Error("no release on GitHub has every file the page offers");
}

let loaded: Promise<Release> | undefined;

// why: the page of every language asks, and one answer keeps them equal
export const latestRelease = () => (loaded ??= load());

async function load(): Promise<Release> {
  return newestComplete(await githubReleases());
}

let listed: Promise<GitHubRelease[]> | undefined;

/** The newest releases, asked once for the whole build. */
export const githubReleases = () => (listed ??= list());

async function list(): Promise<GitHubRelease[]> {
  const token = process.env.GITHUB_TOKEN;
  const response = await fetch("https://api.github.com/repos/marcosfariasdevops/tyba/releases?per_page=10", {
    headers: { Accept: "application/vnd.github+json", ...(token && { Authorization: `Bearer ${token}` }) },
  });
  if (!response.ok) throw new Error(`GitHub releases: HTTP ${response.status}`);
  return response.json();
}
