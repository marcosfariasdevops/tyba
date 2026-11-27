# 0098: A score scale per media type

Status: accepted, 2026-11-27. Issue #250. Amends [0070](0070-tracking-lists.md) (its "Score ... shown in the scale picked in Settings ... A synced setting").

## Context
The score scale was one user-wide setting. People rate comics in stars and series in points, and want both at once; one scale for every kind of media forced a choice.

## Decision
- **One synced scale per kind of media**: series and videos (live streams share the videos' scale), podcasts, music and comics. Each is a setting of its own (`tracking.scoreScale.video`, `.podcast`, `.music`, `.comic`), listed under Settings, History.
- **Defaults**: music 10 points, comics 5 stars, the others 10 points.
- **Migration**: a stored old global scale (`tracking.scoreScale`) seeds every kind that has no value of its own, once, and is then deleted. An old backup restored later brings the row back and the next start seeds again.
- **Stored scores stay 0-100**, so there is no data migration and trackers still convert from them as 0070 says.
- **Where it shows**: every place that shows or enters a score uses the scale of that work's type. A list that mixes kinds shows each card in its own scale; statistics over mixed kinds use 10 points, over one kind that kind's scale.

## Consequences
- Peers on an older build read only the old key and keep their own global value until they update, which 0070 already accepts for settings.
