// Serves each capture as it is at a fixed address, captures/<screen>-<language>.png, for the README (docs/site.md).
import { readFile } from "node:fs/promises";
import { join } from "node:path";
import type { APIRoute } from "astro";

const directory = join(process.cwd(), "src/assets");

export const getStaticPaths = () => Object.keys(import.meta.glob("../../assets/*.png")).map((path) => ({ params: { name: path.replace(/^.*\/|\.png$/g, "") } }));

export const GET: APIRoute = async ({ params }) =>
  new Response(new Uint8Array(await readFile(join(directory, `${params.name}.png`))), { headers: { "Content-Type": "image/png" } });
