import assert from "node:assert/strict";
import { test } from "node:test";
import { fdroidAddress, fdroidLink } from "../src/fdroid.ts";

const fingerprint = "0123456789ABCDEF".repeat(4);

test("serves the repository at the address F-Droid clients recognise", () => {
  assert.equal(fdroidAddress, "https://marcosfariasdevops.github.io/tyba/fdroid/repo");
});

test("adds the repository with the fingerprint of its index key", () => {
  assert.equal(fdroidLink(fingerprint), `fdroidrepos://marcosfariasdevops.github.io/tyba/fdroid/repo?fingerprint=${fingerprint}`);
});

// why: the page is published before the owner creates the key, and then there is no repository to add
test("offers no link without a fingerprint", () => {
  assert.equal(fdroidLink(undefined), undefined);
  assert.equal(fdroidLink(""), undefined);
});

test("refuses a value that is no SHA-256 fingerprint", () => {
  assert.throws(() => fdroidLink("AB:CD"), /fingerprint/);
});
