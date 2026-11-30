# 0055: Extensions is an entry page of tiles, each opening a sub-page

Status: accepted, 2026-11-23; the category name (now Sources) is superseded by [0134](0134-settings-grouped-by-intent.md). Refines [0047](0047-list-detail-library-settings-groups.md). Issue #127.

## Context
Settings > Extensions was one long page: repos, every installed extension (with a delete icon and a chevron), the source order, one search-key field per source, the available extensions and the manual install. It grew with every extension, the source order moved with up and down arrows, the search keys sat apart from the extension they belong to, and an extension's own page showed its settings as flat text rows without the tile background the rest of Settings has.

## Decision
- **The category is a short entry page**: grouped tiles for Installed (count and updates), Source order, Repositories (count) and Add extension, then the search trigger. Each tile opens a page in place with a back arrow, as an extension's page already did. The first section of the category (`SEARCH_KEYS`) is the entry page; a search result for another section opens its page.
- **One level up on one pane**: a page inside a category tells the app bar its title and back action (`InnerPage`), so the arrow in the bar goes up one page, not out of the whole category. On two panes the page draws its own back arrow under the pane's heading.
- **Installed** lists the extensions as tiles (icon, name, version and origin, an Update button when one is offered); a tap opens the extension's page. **Uninstall** is a destructive button at the end of that page.
- **An extension's page** is grouped tiles: Settings (search key, request limit, relay route, comments, declared settings), Instances, Can reach. The search key of each of its sources is edited there, in a dialog; the global list of keys is gone.
- **Source order** is reordered by dragging each row's grip. Dragging cannot be done with a screen reader or a keyboard, so each row also has the custom actions "Move up" and "Move down".

## Alternatives
- **Tabs on the Extensions page.** Material's tabs switch views of one set of content; these are different tasks, and a tab row is wide on a phone.
- **A `LazyColumn` for the reorderable list.** The settings page scrolls itself, so a lazy list inside has no height. The reorderable list is a Column with a drag gesture, which is fine for the handful of sources there are.

## Consequences
- The page does not grow with the number of extensions or sources.
- Settings search finds the same rows; a hit on a section opens the page that holds it.
