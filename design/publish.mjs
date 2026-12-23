// Imports Tyba-design.penpot into a Penpot project over its API, so no tab has to stay open. It arrives as a new file.
// Usage: node publish.mjs "<project name>"   (after build.mjs)
// PENPOT_ACCESS_TOKEN holds the token of the Penpot account; in a cloud session the network proxy adds the header instead.
import fs from "node:fs";
import { execFileSync } from "node:child_process";
import { fileURLToPath } from "node:url";

process.chdir(fileURLToPath(new URL(".", import.meta.url)));
const host = process.env.PENPOT_URL || "https://design.penpot.app";
const token = process.env.PENPOT_ACCESS_TOKEN;
const headers = { Accept: "application/json", ...(token && { Authorization: `Token ${token}` }) };

async function call(method, options) {
  const r = await fetch(`${host}/api/main/methods/${method}`, { headers, ...options });
  const body = await r.text();
  // why: an import answers 200 and sends its failure as an event of the stream
  if (!r.ok || /^event: ?error/m.test(body)) throw new Error(`${method}: HTTP ${r.status} ${body.slice(0, 400)}`);
  return body;
}

const wanted = process.argv[2];
const projects = JSON.parse(await call("get-all-projects"));
const project = projects.find((p) => p.name === wanted);
if (!project) {
  console.error(`Name one of your projects: ${projects.map((p) => p.name).join(", ")}`);
  process.exit(1);
}
const commit = execFileSync("git", ["rev-parse", "--short", "HEAD"], { encoding: "utf8" }).trim();
const name = `Tyba design ${new Date().toISOString().slice(0, 10)} ${commit}`;
const files = async () => JSON.parse(await call(`get-project-files?project-id=${project.id}`));
const before = new Set((await files()).map((f) => f.id));
const form = new FormData();
form.set("name", name);
form.set("project-id", project.id);
form.set("file", new Blob([fs.readFileSync("Tyba-design.penpot")], { type: "application/zip" }), "Tyba-design.penpot");
await call("import-binfile", { method: "POST", body: form });
// why: Penpot keeps the name written in the file, the same for every import
const file = (await files()).find((f) => !before.has(f.id));
if (!file) throw new Error(`the import made no file in ${project.name}`);
await call("rename-file", {
  method: "POST",
  headers: { ...headers, "Content-Type": "application/json" },
  body: JSON.stringify({ id: file.id, name }),
});
console.log(`${name} is in ${project.name}`);
