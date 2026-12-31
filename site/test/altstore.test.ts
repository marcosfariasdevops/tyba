import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import { addSourceLinks, altStoreSource } from "../src/altstore.ts";

const read = (path: string) => readFileSync(new URL(`../../app/iosApp/${path}`, import.meta.url), "utf8");
const infoPlist = read("Tyba/Info.plist");
const project = read("Tyba.xcodeproj/project.pbxproj");

const release = (v: string, over = {}, asset = {}, files = [`tyba-${v}-android.apk`, `tyba-${v}-ios.ipa`]) => ({
  tag_name: `v${v}`,
  draft: false,
  prerelease: false,
  published_at: "2026-12-25T21:35:00Z",
  body: `Notes of ${v}`,
  assets: files.map((name) => ({ name, state: "uploaded", size: 56_028_133, browser_download_url: `https://example.com/${name}`, ...asset })),
  ...over,
});

const app = (...releases: ReturnType<typeof release>[]) => altStoreSource(releases, infoPlist).apps[0];

test("offers every release with an iOS file, newest first", () => {
  assert.deepEqual(app(release("0.19.0"), release("0.18.0")).versions[0], {
    version: "0.19.0",
    buildVersion: "0.19.0",
    date: "2026-12-25T21:35:00Z",
    localizedDescription: "Notes of 0.19.0",
    downloadURL: "https://example.com/tyba-0.19.0-ios.ipa",
    size: 56_028_133,
    minOSVersion: "17.0",
  });
  assert.deepEqual(app(release("0.19.0"), release("0.18.0")).versions.map((v) => v.version), ["0.19.0", "0.18.0"]);
});

test("leaves out drafts, pre-releases, uploads in progress and releases without an iOS file", () => {
  const versions = app(
    release("0.23.0", { draft: true }),
    release("0.22.0", { prerelease: true }),
    release("0.21.0", {}, { state: "starter" }),
    release("0.20.0", {}, {}, ["tyba-0.20.0-android.apk"]),
    release("0.19.0"),
  ).versions;
  assert.deepEqual(versions.map((v) => v.version), ["0.19.0"]);
});

test("fails without any iOS file, so an empty source is never published", () => {
  assert.throws(() => altStoreSource([release("0.16.0", {}, {}, [])], infoPlist), /no release/);
});

test("names the app's bundle identifier and oldest iOS as the Xcode project does", () => {
  const source = app(release("0.19.0"));
  assert.equal(source.bundleIdentifier, /PRODUCT_BUNDLE_IDENTIFIER = ([^;]+);/.exec(project)![1]);
  assert.equal(source.versions[0].minOSVersion, /IPHONEOS_DEPLOYMENT_TARGET = ([^;]+);/.exec(project)![1]);
});

test("declares the permissions of Info.plist, which AltStore compares with the app", () => {
  const { entitlements, privacy } = app(release("0.19.0")).appPermissions;
  assert.deepEqual(entitlements, []);
  assert.deepEqual(Object.keys(privacy).sort(), [...infoPlist.matchAll(/<key>(NS\w+UsageDescription)<\/key>/g)].map((m) => m[1]).sort());
  assert.equal(privacy.NSFaceIDUsageDescription, "Tyba unlocks with your face when you turn on its app lock.");
});

test("links that add the source to AltStore and SideStore", () => {
  assert.deepEqual(addSourceLinks("https://example.com/tyba/altstore.json"), {
    altstore: "altstore://source?url=https%3A%2F%2Fexample.com%2Ftyba%2Faltstore.json",
    sidestore: "sidestore://source?url=https%3A%2F%2Fexample.com%2Ftyba%2Faltstore.json",
  });
});
