# Rule format

Every reference file lists rules in this shape, grouped under `##` headings:

### PREFIX-NN: one imperative sentence

- Scope: `all` | `android` | `desktop`; window: `any` | `compact` | `medium` | `expanded` (and `large`/`extra-large` where the source uses them)
- Level: `must` (the source says must/required/never, or a WCAG minimum) | `should` (recommended)
- Check: `script` (name of the script that checks it) | `review` (judgement, runtime, or not yet scripted)
- Source: <URL>, "short quote from that page"

Optional body: one or two lines with the concrete value or API (`48.dp`, `NavigationSuiteScaffold`).
