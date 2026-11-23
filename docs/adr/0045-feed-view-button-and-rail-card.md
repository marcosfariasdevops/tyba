# 0045: One View button on the feed, and a rounded content card in the rail layout

Status: accepted, 2026-11-22. Issue #103.

## Context
The feed's app bar held up to six actions: Filter, Subscriptions, Layout, Refresh, a hide-watched toggle and a More menu with Refresh all and Hide watched. On a phone they crowded the search field. In the rail layout the title bar with the wordmark and the flat rail beside the content made three bands of chrome. A prototype (`proto/103-layout`) compared four feed-bar variants and four chrome variants, and the tester picked one of each.

## Decision
- **One View button** (Tune icon, with a dot while a source filter or hide watched is on) replaces Filter, Layout, the hide-watched action and the More menu. It opens an overlay with three tabs: Filter (source chips, Hide watched), Layout (density) and Actions (Refresh all). The overlay is a bottom sheet on a phone and a popover under the button on rail and desktop layouts. Subscriptions and Refresh or Stop stay in the bar.
- **The rail layout draws content as a rounded card.** The rail sits on the chrome colour, the content is a card (`shapes.large`, surface colour) inset at its end and bottom, and the app bar sits on the card's colour. The rail layout has no title bar with the wordmark. On desktop, where the layout is only reached by forcing Tablet, a strip of chrome colour above the card holds the window buttons and is the drag area.
- ADRs 0020 and 0021 cover the expanded player's title bar and are unchanged. The bottom-bar layout keeps its title bar.

## Consequences
- Other screens keep their own Layout action; only the feed folds it into View.
- Hide watched and Refresh all are one tap further away than the old More menu entries on desktop, in exchange for a bar that fits on a phone.
