// Tyba's own F-Droid repository, which .github/workflows/site.yml publishes beside the page (docs/site.md).

/** Where the site serves the repository. People's F-Droid clients keep this address, so it never changes. */
export const fdroidAddress = "https://marcosfariasdevops.github.io/tyba/fdroid/repo";

/** The link that adds the repository to an F-Droid client, or none while the owner has not made the key that signs its index. */
export function fdroidLink(fingerprint: string | undefined) {
  if (!fingerprint) return;
  if (!/^[0-9A-F]{64}$/.test(fingerprint)) throw new Error(`not a SHA-256 fingerprint: ${fingerprint}`);
  return `${fdroidAddress.replace("https:", "fdroidrepos:")}?fingerprint=${fingerprint}`;
}
