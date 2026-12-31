import infoPlist from "../../../app/iosApp/Tyba/Info.plist?raw";
import { altStoreSource } from "../altstore.ts";
import { githubReleases } from "../release.ts";

export async function GET() {
  return new Response(JSON.stringify(altStoreSource(await githubReleases(), infoPlist)), { headers: { "Content-Type": "application/json" } });
}
