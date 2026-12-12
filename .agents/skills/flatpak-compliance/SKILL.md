---
name: flatpak-compliance
description: Flatpak and Flathub compliance for any Linux desktop app. Covers the Flatpak Builder manifest (app ID, runtime and SDK, modules and sources, build options, cleanup, extensions), sandbox permissions in finish-args (what to avoid, what Flathub refuses or wants justified), XDG Desktop Portals and which permission each one replaces, a need-by-need least-permission table, desktop integration (desktop file, icons, MetaInfo, exported files), toolkit and language specifics (Electron, Qt/KDE, GTK, Rust, Python, Node, .NET, Java), and publishing on Flathub (inclusion policy, licences, submission, review, verification, maintenance, the linter). Use when writing or reviewing a Flatpak manifest or its finish-args, choosing permissions or portals for an app, packaging an app as a Flatpak, preparing a Flathub submission or update, or when asked whether an app follows Flatpak or Flathub rules.
---

# flatpak-compliance

A catalogue of numbered rules (`FS-02`, `PORTAL-10`, `SUB-04`), each with its scope (any Flatpak, or Flathub only), stack, level (`must` / `should`), check (`script` or `review`) and a quoted source from docs.flatpak.org, the XDG Desktop Portal docs or docs.flathub.org. Scripts check the `script` rules in manifests, desktop files and MetaInfo; you judge the `review` rules.

All paths below are relative to this skill's directory.

## Steps

1. **Pick the scope.** A change to a manifest or the app's integration files: the changed files (`--changed`). An audit or a Flathub submission: the whole tree. Writing a new manifest or choosing permissions: start at step 3 with `references/needs.md`, then come back to step 2 once the manifest exists. Done when you know the project root and which of these it is.

2. **Run the scripts.**

   ```sh
   python3 scripts/check.py <project-root> [--changed [BASE]] [--only PREFIX,...] [--must]
   ```

   Findings come grouped by rule, `must` first, each with its file and line relative to `<project-root>`. Done when the command has run and you have its output (exit 1 means findings, 0 means clean). When Flatpak is installed, also run Flathub's linter, which is the authority the scripts approximate: `flatpak run --command=flatpak-builder-lint org.flatpak.Builder manifest <manifest>` and, after a build with `--repo=repo`, `... repo repo`.

3. **Read the rules the work touches.**

   | The work touches | Read |
   |---|---|
   | what the app needs to do and the least permission for it | `references/needs.md` (a table, no rules) |
   | `finish-args`: sockets, devices, filesystem, D-Bus, network, conditional permissions | `references/permissions.md` |
   | file dialogs, opening links, notifications, background, camera, screen capture, USB, secrets, settings | `references/portals.md` |
   | the app ID, top-level keys, runtime and SDK, modules, sources, build options, cleanup, extensions, manifest style | `references/manifest.md` |
   | the desktop file, icons, MetaInfo, exported files, themes and fonts | `references/integration.md` |
   | Electron, Qt/KDE, GTK/GNOME, Rust, Python, Node, .NET, Java | `references/stacks.md` (the app's stacks only) |
   | publishing on Flathub (policy, licences, submission, review, verification, maintenance) or outside it | `references/flathub.md` |

   Done when every row that applies has been read.

4. **Judge every `review` rule** in the files you read against the project, honouring each rule's scope (`flathub` rules bind only an app published there, though they are good practice anywhere) and stack. For every permission the manifest asks for, find the need it serves in `needs.md`: a permission with no need, or broader than the need's least permission, is a finding. Done when every applicable rule has a verdict: compliant, partial or non-compliant.

5. **Fix or report.** When writing, fix every `must` finding and every `should` finding you cannot justify, then re-run step 2 until it is clean or each remaining finding has a stated reason. A broad permission that is truly needed keeps a `# why:` comment on its line or directly above (YAML), and the same reason goes into the Flathub pull request, where moderators approve permissions. When reviewing, report.

## Report

One line per finding, `must` before `should`:

```
non-compliant SOCK-05   [must]   org.example.App.yml:24: `--socket=session-bus`; ask for the names with --talk-name (references/permissions.md)
partial       PORTAL-10 [should] src/main.rs:88: opens files with a custom dialog under --filesystem=home instead of the FileChooser portal
```

End with the count per verdict, the permissions that need a stated reason for Flathub's moderators, and what you could not judge from the source (runtime portal behaviour, `flatpak run --log-session-bus` output, the built repo) as things to check in a build.

## What the scripts check

The scripts decide only what the manifest, desktop and MetaInfo text decide; every other rule is `review`. Scripted rules per reference file (`python3 scripts/check.py --coverage` prints this table; a test keeps it in step with the catalogue):

| File | Scripted | Rules |
|---|---|---|
| `references/flathub.md` | 0 of 119 | - |
| `references/integration.md` | 10 of 60 | DESK-01, DESK-02, DESK-03, META-01, META-02, META-03, META-04, META-05, META-06, META-07 |
| `references/manifest.md` | 19 of 120 | ID-01, ID-02, ID-03, ID-04, ID-05, ID-06, MAN-01, MAN-02, MAN-03, MAN-04, MAN-05, MAN-06, MOD-01, MOD-02, MOD-03, MOD-04, MOD-05, MOD-06, MOD-07 |
| `references/permissions.md` | 29 of 80 | SOCK-01, SOCK-02, SOCK-03, SOCK-04, SOCK-05, SOCK-06, DEV-01, DEV-02, FS-01, FS-02, FS-03, FS-04, FS-05, FS-06, FS-07, FS-08, FS-09, DBUS-01, DBUS-02, DBUS-03, DBUS-04, DBUS-05, DBUS-06, DBUS-07, DBUS-08, DBUS-09, DBUS-10, DBUS-11, PERM-01 |
| `references/portals.md` | 0 of 53 | - |
| `references/stacks.md` | 0 of 58 | - |

`manifest.py` reads JSON and YAML manifests (PyYAML when installed, else a small reader for the block YAML manifests use) and follows modules and sources included by file name. `appdata.py` reads `.desktop` and MetaInfo files, and reports a manifest whose app ID has no MetaInfo file. Rules Flathub grants on a stated reason (`DEV-01`, `FS-02`, `FS-07`, `FS-08`, `FS-09`, `DBUS-03`, `DBUS-11`) pass with a `why:` comment; the never-excepted ones do not.

## Script findings that are wrong

The scripts read source text, so they can be wrong (a manifest generated at build time, a desktop file renamed by `rename-desktop-file`, MetaInfo releases filled in by a release script). Say why in the report, and fix the script (`scripts/`, with a test in `tests/`) when the same pattern recurs. Tests: `python3 -m unittest discover -s tests -t tests`.

## Keeping the catalogue current

Rules follow `references/FORMAT.md`. `python3 scripts/fppage.py <URL>` prints a page as the quote checker reads it (reStructuredText source for docs.flatpak.org and the portal docs, rendered text for docs.flathub.org). `python3 scripts/quotes.py [--cache DIR]` checks every quote against its page; run it after editing a reference and now and then to catch upstream changes (Flathub's policy moves fastest). A new rule takes the next free number in its group; scripts and reports refer to rules by ID, so an existing rule keeps its number for good.
