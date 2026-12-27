// Replaces the captures in src/assets with the ones of the release the page offers, so the page shows the app a visitor downloads.
import { execFileSync } from "node:child_process";
import { mkdtemp, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { latestRelease } from "./release.ts";

const { version, captures } = await latestRelease();
if (captures) {
  const response = await fetch(captures);
  if (!response.ok) throw new Error(`captures of ${version}: HTTP ${response.status}`);
  const zip = join(await mkdtemp(join(tmpdir(), "captures-")), "captures.zip");
  await writeFile(zip, Buffer.from(await response.arrayBuffer()));
  execFileSync("unzip", ["-q", "-o", "-j", zip, "*.png", "-d", join(import.meta.dirname, "assets")]);
  console.log(`the captures of ${version}`);
} else {
  console.warn(`${version} has no captures, so the page keeps the ones in src/assets`);
}
