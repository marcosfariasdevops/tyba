# Rule format

Every reference file lists rules in this shape, grouped under `##` headings:

### PREFIX-NN: one imperative sentence

- Applies: `all` | `github` | `forgejo` | `rust` | `gradle` | `containers` | `release` (comma-separated where it applies to more than one)
- Level: `must` (skipping it costs minutes on most runs, or makes a cache or a check wrong) | `should` (worth it once measured)
- Source: <URL of the official documentation the rule rests on>

Then one to three lines: the concrete setting, flag or snippet, and **Pitfall:** where practice showed a way to get it wrong. A rule keeps its ID for good; a dropped rule leaves a gap in the numbering.
