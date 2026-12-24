import assert from "node:assert/strict";
import { test } from "node:test";
import { newestComplete, sizeLabel } from "../src/release.ts";

const names = (v: string) => [
  `tyba-${v}-android.apk`,
  `tyba-${v}-linux-x64.flatpak`,
  `tyba-${v}-linux-arm64.flatpak`,
  `tyba-${v}-linux-x64.AppImage`,
  `tyba-${v}-linux-arm64.AppImage`,
  `tyba-${v}-windows-x64.msi`,
  `tyba-${v}-macos-arm64.dmg`,
  `tyba-${v}-macos-x64.dmg`,
];
const release = (v: string, over = {}, files = names(v)) => ({
  tag_name: `v${v}`,
  draft: false,
  prerelease: false,
  assets: files.map((name) => ({ name, state: "uploaded", size: 39_861_776, browser_download_url: `https://example.com/${name}` })),
  ...over,
});

test("takes the version and every file of the newest release", () => {
  const r = newestComplete([release("0.17.0"), release("0.16.0")]);
  assert.equal(r.version, "0.17.0");
  assert.equal(r.files.apk.url, "https://example.com/tyba-0.17.0-android.apk");
  assert.equal(r.files.macIntel.url, "https://example.com/tyba-0.17.0-macos-x64.dmg");
});

test("passes over a release that still misses a file", () => {
  const partial = release("0.17.0", {}, names("0.17.0").slice(0, 3));
  assert.equal(newestComplete([partial, release("0.16.0")]).version, "0.16.0");
});

test("passes over a release with a file that is still uploading", () => {
  const uploading = release("0.17.0");
  uploading.assets[0].state = "starter";
  assert.equal(newestComplete([uploading, release("0.16.0")]).version, "0.16.0");
});

test("passes over drafts and pre-releases", () => {
  const r = newestComplete([release("0.18.0", { draft: true }), release("0.17.0", { prerelease: true }), release("0.16.0")]);
  assert.equal(r.version, "0.16.0");
});

test("fails when no release is complete, so a page without downloads is never published", () => {
  assert.throws(() => newestComplete([release("0.17.0", {}, [])]), /no release/);
});

test("takes the captures a release has, and offers one that has none", () => {
  const name = "tyba-0.17.0-captures.zip";
  assert.equal(newestComplete([release("0.17.0", {}, [...names("0.17.0"), name])]).captures, `https://example.com/${name}`);
  assert.equal(newestComplete([release("0.16.0")]).captures, undefined);
});

test("writes sizes in whole megabytes", () => {
  assert.equal(sizeLabel(39_861_776), "40 MB");
});
