# Rule format

Every reference file lists rules in this shape, grouped under `##` headings:

### PREFIX-NN: one imperative sentence

- Scope: `flatpak` | `flathub`; stack: `any` | `gtk` | `qt` | `electron` | `rust` | `python` | `node` | `dotnet` | `java`
- Level: `must` (the source says must/never/always, or a linter error that is never excepted) | `should` (recommended, or an error Flathub excepts on a stated reason)
- Check: `script` (name of the script that checks it) | `review` (judgement, runtime, or not yet scripted)
- Source: <URL>, "short quote from that page"

Optional body: one or two lines with the concrete value or flag (`--socket=fallback-x11`, `org.freedesktop.portal.FileChooser`).

`flatpak` applies to any Flatpak, wherever it is published; `flathub` is a requirement of Flathub (its requirements, review, linter or quality guidelines) on top of that. `stack` says which toolkit or language the rule is written for; `any` is all of them.

Each quote appears verbatim on its page (`python3 scripts/quotes.py` checks them all; markup, typographic quotes and whitespace do not count). docs.flatpak.org and the XDG Desktop Portal docs are quoted from their reStructuredText source, docs.flathub.org from the rendered page; `python3 scripts/fppage.py <URL>` prints either.
