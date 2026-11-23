# 0057: The rail is always collapsed

Status: accepted, 2026-11-23. Amends [0046](0046-material3-adaptive-feed-first.md) (Navigation). Issue #128.

## Context
ADR 0046 gave the rail a menu button that expanded it to labels beside the icons, started it expanded on a large desktop window, and mapped the Desktop interface override onto the expanded rail. The rail's width then changed between windows and sessions, and the content card moved with it. The owner wants the rail one consistent width.

## Decision
- The navigation rail is always Material's collapsed wide rail (`WideNavigationRailCollapsed`). There is no expand button.
- The Interface override maps Desktop and Tablet onto the collapsed rail; Phone stays the short bar. Auto is still Material's own pick.

## Alternatives
- **Keep the button, start collapsed.** The width still changes on a click, which is what the owner asked to remove.

## Consequences
- Labels show under the icons only, as the collapsed rail draws them; a large desktop window no longer opens with the wide rail.
- Desktop and Tablet differ only where other code reads the layout (the floating player picks the card for both).
