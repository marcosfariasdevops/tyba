// The pages of the file, in order: the name, what draws it, and its theme when it is not the dark one
import { feed } from "./screens/feed.mjs";
import { works } from "./screens/works.mjs";
import { players } from "./screens/players.mjs";
import { library } from "./screens/library.mjs";
import { more } from "./screens/more.mjs";
import { telegram } from "./screens/telegram.mjs";
import { torrents } from "./screens/torrents.mjs";
import { proposals } from "./screens/proposals.mjs";
import { access } from "./screens/access.mjs";
import { sections } from "./screens/sections.mjs";
import { player } from "./screens/player.mjs";
import { sources } from "./screens/sources.mjs";
import { placeEntries } from "./screens/place-entries.mjs";
import { suggestions } from "./screens/suggestions.mjs";
import { toLink } from "./screens/to-link.mjs";
import { upcoming } from "./screens/upcoming.mjs";
import { status } from "./screens/status.mjs";
import { lists } from "./screens/lists.mjs";
import { libraryLayout } from "./screens/library-layout.mjs";
import { missingPicks } from "./screens/missing-picks.mjs";
import { extensionUses } from "./screens/extension-uses.mjs";
import { importApps } from "./screens/import-apps.mjs";
import { importTrackers } from "./screens/import-trackers.mjs";
import { aiSettings } from "./screens/ai-settings.mjs";
import { aiHistory } from "./screens/ai-history.mjs";
import { aiContent } from "./screens/ai-content.mjs";
import { voice } from "./screens/voice.mjs";
import { aiChoose } from "./screens/ai-choose.mjs";
import { aiDevice } from "./screens/ai-device.mjs";
import { aiComponents, aiFuture } from "./screens/ai-more.mjs";

export const pages = [
  ["Feed", feed],
  ["Upcoming", upcoming],
  ["Works", works],
  ["Players and readers", players],
  ["Library", library],
  ["Browse, channels and settings", more],
  ["Telegram", telegram],
  ["Torrents", torrents],
  ["Proposals", proposals],
  ["Access to media", access],
  ["Sections", sections],
  ["New player", player],
  ["One work, several sources", sources],
  ["Placing an entry by hand", placeEntries],
  ["Same-work suggestions", suggestions],
  ["To link", toLink],
  ["Status", status],
  ["Lists", lists],
  ["Library layout", libraryLayout],
  ["Missing picks of a saved view", missingPicks],
  ["What an extension uses", extensionUses],
  ["Importing from another app", importApps],
  ["Importing from a tracking service", importTrackers],
  ["AI settings", aiSettings],
  ["AI translation history", aiHistory],
  ["AI translation in content", aiContent],
  ["AI on this device", aiDevice],
  ["AI for each kind of text", aiChoose],
  ["Voice typing", voice],
  ["AI components", aiComponents],
  ["AI future concepts", aiFuture],
  ["AI settings, light", aiSettings, "light"],
  ["AI translation history, light", aiHistory, "light"],
  ["AI translation in content, light", aiContent, "light"],
];
