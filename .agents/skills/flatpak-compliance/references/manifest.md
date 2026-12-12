# The manifest

The Flatpak Builder manifest: the app ID, the top-level keys, the runtime and SDK, modules and their sources, build options and cleanup. Permissions (`finish-args`) are in `permissions.md`; language and toolkit specifics in `stacks.md`.

## Application ID

### ID-01: Set the app ID (`id`, or the older `app-id`).

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "The app id (`id` or `app-id`) is not defined in the Flatpak manifest."

### ID-02: Give the ID 3 to 5 components of `[A-Za-z0-9_]`, none starting with a digit, a dash only in the last one, and at most 255 characters.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "The ID must not exceed 255 characters and must have at least 3 components. Applications must not exceed 5 components."
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Each component must contain only the characters `[A-Z][a-z][0-9]_`. A dash `-` is only allowed in the last component."
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "If any component has an initial digit, it needs to be prefixed with an underscore similarly."

### ID-03: Under a code-hosting domain, use `io.github.`, `io.gitlab.`, `page.codeberg.` or `io.frama.` and at least 4 components.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "must use `io.github., io.gitlab., page.codeberg., io.frama.` prefixes respectively and must have at least 4 components."

`com.github.`, `com.gitlab.`, `org.codeberg.` and `org.framagit.` are reserved for the platforms' own projects.

### ID-04: Name the manifest file after the app ID (`<id>.json`, `<id>.yaml` or `<id>.yml`).

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "does not match the app id used in the manifest."

### ID-05: Do not end the ID in a generic term (`.desktop`, `.app`, `.linux`).

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "The ID must not end in generic terms like `.desktop, .app, .linux`."

### ID-06: Write the domain part of the ID in lower case.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "The domain portion must be in lowercase and must convert dash `-` to underscore `_`."

The script checks the first two components (three under a code-hosting prefix); the reviewer judges the rest of the domain.

### ID-07: Make the ID reverse-DNS, `{tld}.{vendor}.{product}`, starting with a domain the project controls.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/conventions, "the first section should be a domain controlled by the project"

### ID-08: Own the domain or the repository the ID names, and have it reachable over HTTPS.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "must have control over the domain."

Verification may place a token under `https://<domain>/.well-known/org.flathub.VerifiedApps.txt`.

### ID-09: Choose the ID carefully before submitting; a rename means resubmitting.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Please choose the ID carefully"
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "If it needs to be renamed at any point, the application needs to be"

### ID-10: Make the ID exactly the MetaInfo `<id>`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "The ID must exactly match the"

### ID-11: Do not use a protected prefix (`org.gnome.`, `org.kde.`, `com.system76.`) unless the project is the one registered or hosted for it.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "`org.gnome.`: Only apps in"
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "The project must be hosted in a"

### ID-12: Repeat the app name as the last component when the domain alone is not specific (`io.github.foo.foo`, `org.example.Example`).

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/conventions, "Don't hesitate to repeat the application name even if it is already part of the domain name section of the identifier"
- Source: https://docs.flatpak.org/en/latest/conventions, "A better ID would be"

### ID-13: Follow the D-Bus naming rules for bus names when building the ID.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/conventions, "Developers must follow the standard"

### ID-14: Do not plan a rename that keeps the domain, or one soon after acceptance; renames are reviewed conservatively.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "A rename that does not change the domain portion of the"
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "A rename requested immediately after the initial submission has been accepted."

## Top-level keys

### MAN-01: Set `command` to the name of the main binary in `/app/bin`, not a path.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "This must be just the name of the main binary of the application and the binary must be present in `$FLATPAK_DEST/bin`."

### MAN-02: List at least one module.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "has no `modules` property."

### MAN-03: Leave `branch` out of an app manifest; Flathub sets it.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "On Flathub, the branch is automatically set by the build service using `--default-branch` argument."

### MAN-04: Do not give the build network access (`--share=network` in `build-args`); every dependency is a source.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "There is no network access during the build process. This means using `--share=network` inside `build-args` will not work."
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "All dependencies needed to build and run the application must be present in the manifest as sources"

### MAN-05: Never clean up `/lib/debug`.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "This must not be cleaned up as it is used to generate debug data for the Flatpak by Flatpak Builder."

### MAN-06: Declare `finish-args`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "The manifest has no finish-args."

### MAN-07: Put the manifest at the top level of the repository, named after the app ID.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "must be at the top level"

### MAN-08: Start the manifest with `id`, `runtime`, `runtime-version`, `sdk` and `command`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/manifests, "including the id, runtime, runtime-version, sdk and command parameters"

### MAN-09: Prefix every exported file (desktop file, icon, MetaInfo) with the app ID.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/manifests, "The names of files that are exported by a Flatpak must be prefixed using the application ID"

### MAN-10: Rename exported files in the application's own source; use `rename-*` only when that is not possible.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/manifests, "The best way to do this is to rename these files directly in the application's source."
- Source: https://docs.flatpak.org/en/latest/manifests, "renaming files in tree is therefore the most reliable approach"

Build-time renaming can introduce internal naming conflicts.

### MAN-11: Use `rename-desktop-file`, `rename-icon` and `rename-appdata-file` with the name of the source file to rename.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/manifests, "Each of these properties accepts the name of the source file to be renamed."

### MAN-12: Give `rename-icon` the icon name without a file extension.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://manpages.debian.org/testing/flatpak-builder/flatpak-manifest.5.en.html, "so it should not include a filename extension."

### MAN-13: Declare `finish-args` at the top level of the manifest, not in a module.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/manifests, "Finishing is the build stage where the application's sandbox permissions are specified"

Permissions themselves are in `permissions.md`.

### MAN-14: Add a `flathub.json` that skips an architecture the app does not support.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "If the application is supported on only one architecture, please include a"
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "Flathub has builders for `x86_64`, and `aarch64`"

`{"skip-arches": ["aarch64"]}` or `{"only-arches": ["x86_64"]}`.

### MAN-15: Keep `flathub.json` at the top level, next to the manifest.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "must reside in the top-level root, next to the Flatpak manifest."

### MAN-16: Install the license file of every module to `$FLATPAK_DEST/share/licenses/$FLATPAK_ID`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "for each module in the Flatpak manifest is installed to"

flatpak-builder does it for common license file names in the source root; otherwise `install -Dm0644 LICENSE -t $FLATPAK_DEST/share/licenses/$FLATPAK_ID/<module>`.

### MAN-17: Do not put source code or build artifacts in the submission.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Under no circumstances should source code nor build artifacts be included in the submission."

### MAN-18: Write the manifest by hand, not with AI-generated or AI-assisted content.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Flathub manifests must not contain AI-generated or AI-assisted content."

Disclosure does not exempt a manifest.

## Sources

### MOD-01: Pin every `git` source to a `commit` (with its `tag`), over an `http(s)` `url`; never to a branch.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "At least a `commit` or a `tag` or both must be present."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "The `url` property must use a `http` or a `https` link."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "It should use either `commit`, or `tag` and `commit` or a `tag` in place of `branch`."

### MOD-02: Give a `git` source that names a `tag` its `commit` too.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "The module should use both for reproducibility."

The linter warns; for a new submission it is an error.

### MOD-03: Check archives and files with `sha256` or `sha512`, not `md5` or `sha1`.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "is using the deprecated and insecure `md5` checksum."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "It is recommended to switch to `sha256` or `sha512`."

A remote `archive` or `file` source with no checksum at all fails to build.

### MOD-04: Give `dest-filename` a file name, not a path.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "It must be a filename only."

### MOD-05: Do not use `type: dir` sources.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "Please consider replacing it with `type: file` or other kinds of sources."

### MOD-06: Give every `git` source after the first in a module its own `dest`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "Git sources cannot be stacked together."

### MOD-07: Do not pass `--enable-debug=no` to an autotools module.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "using buildsystem `autotools` sets `--enable-debug=no`."

### MOD-08: Build the app's own module last; a dependency that changes often and is independent may go last instead.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/manifests, "Modules are built in the order they are declared in the manifest."
- Source: https://docs.flatpak.org/en/latest/manifests, "The general recommendation is to place the"

### MOD-09: Declare a dependency before the module that needs it, or nest it under that module.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/manifests, "Modules can either be nested to clearly show the dependency structure"

### MOD-10: Set `buildsystem` to the project's own (`meson`, `cmake`, `cmake-ninja`, `autotools`, `qmake`); use `simple` only when there is none.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/manifests, "Using the proper buildsystem is almost always preferred rather than manually handling the correct setup."
- Source: https://docs.flatpak.org/en/latest/manifests, "A "simple" build method is also available"

### MOD-11: Tune the build with `config-opts` and `make-args` instead of cleaning up what it should not have built.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/manifests, "it is often better to build less components through"

Skip docs, man pages and tests at configure time.

### MOD-12: Use `post-install` for fix-ups after the install phase (extra files, removals).

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://manpages.debian.org/testing/flatpak-builder/flatpak-manifest.5.en.html, "An array of shell commands that are run after the install phase."

### MOD-13: Take a dependency from `flathub/shared-modules`, added as a git submodule, before writing your own module for it.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/shared-modules, "These can be used as a git submodule, like so:"
- Source: https://docs.flatpak.org/en/latest/manifests, "The repository is intended to be used as a git submodule."

`git submodule add https://github.com/flathub/shared-modules.git`, then list `shared-modules/<name>/<file>.json` in `modules`.

### MOD-14: Keep git submodules in the manifest repository to the `flathub`, `flathub-infra` and `flatpak` GitHub orgs.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "Git submodules outside of the GitHub orgs"

### MOD-15: Add `x-checker-data` to each versioned source so updates are proposed automatically.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "If the manifest has `x-checker-data` defined for sources and they"

### MOD-16: Do not let `x-checker-data` track commits; track releases or tags.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "is tracking commits in `x-checker-data`."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "Tracking or updating a module on each commit is not allowed."

### MOD-17: Publish stable releases only: no nightly builds or development snapshots.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Nightly releases, development snapshots, or any software requiring daily"

### MOD-18: Build everything from source; leave binary downloads to `extra-data` or a granted exception.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "All source available submissions must be built entirely from source code."

### MOD-19: Use `extra-data` for sources that cannot be redistributed.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Non-redistributable sources must use"

### MOD-20: Pin a git `commit` to what its `tag` points to.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/module-sources, "In case of a tag, this must be the commit, the tag points to"

Check with `git rev-list -n 1 $tag`.

### MOD-21: Set `disable-submodules` when a git source must not check out its submodules.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/module-sources, "By default flatpak-builder will do a shallow-clone of the git"
- Source: https://docs.flatpak.org/en/latest/module-sources, "and disable-submodules can be used to override this behaviour."

Git sources check out submodules and clone shallow by default; `git lfs` is not supported (run `git lfs pull` from `build-commands`).

### MOD-22: Keep patches minimal and ship every one with the manifest; stay close to upstream.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Submissions must aim to distribute the application with minimal"
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "patches must be included in the submission along with the manifest."

Send each patch upstream so it can be dropped.

### MOD-23: Use a `type: patch` source, not a `shell` source, for anything beyond a quick edit.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/module-sources, "a patch should be used for any complex modification to make it fail safe."

`path` (or `paths`) is relative to the manifest; `strip-components` changes `-p1`.

### MOD-24: Use `dest` to put a source in a subdirectory, for example to replace a bundled dependency.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/module-sources, "This is often useful to replace bundled dependencies inside sources"

### MOD-25: Set `dest-filename` on a `file` source so build commands can rely on its name.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/module-sources, "is typically used with this source type to make the"

### MOD-26: Give an `archive` source `mirror-urls` as a fallback for its `url`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/module-sources, "is a list of alternative urls that will be used for"

### MOD-27: Set `strip-components` to match the archive's layout (default 1), and `archive-type` when the suffix does not say.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/module-sources, "is the number of pathname components to strip"
- Source: https://docs.flatpak.org/en/latest/module-sources, "In case the correct archive type cannot be"

### MOD-28: Use a local source `path` relative to the manifest root, not an absolute one.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/module-sources, "is relative to the root of manifest"

### MOD-29: Wrap launch arguments in a `type: script` source with a `dest-filename`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/module-sources, "This is often useful if the executable requires custom arguments"

### MOD-30: Give each `extra-data` source `url`, `sha256`, `size` and `filename`.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/module-sources, "The following properties must be present for an"

### MOD-31: Install the desktop file, icon and MetaInfo of an `extra-data` app at build time, outside `/app/extra/export/`.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/module-sources, "must be installed beforehand so that appstream can compose them"
- Source: https://docs.flatpak.org/en/latest/module-sources, "desktop files and icons must not be placed in"

### MOD-32: Install `apply_extra` as `${FLATPAK_DEST}/bin/apply_extra` and bundle the tools it runs.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/module-sources, "but must be installed as"
- Source: https://docs.flatpak.org/en/latest/module-sources, "The dependencies needed to run the commands in the script must be"

It runs in a sandbox with no network, D-Bus or host access, and only under `/app/extra`.

### MOD-33: Restrict a source to its architecture with `only-arches` or `skip-arches` (binary packages, `extra-data`).

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/module-sources, "This is often useful for binary packages."
- Source: https://docs.flatpak.org/en/latest/module-sources, "can be used to make the build specific to that"

### MOD-34: Include the generated dependency manifests (npm, yarn, cargo, pip) for an offline build.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "that can be used to generate dependency manifests for npm, yarn, cargo,"
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "These manifests must be included in the submission."

Generators live in `flatpak/flatpak-builder-tools`; see `stacks.md` for each stack.

## Runtime and SDK

### RT-01: Set `runtime`, `runtime-version` and the matching `sdk`.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/dependencies, "Flatpak requires each application to"
- Source: https://docs.flatpak.org/en/latest/manifests, "Specifying a runtime and runtime version allows that the runtime that is"

### RT-02: Pick the runtime that already provides the libraries the app uses.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/dependencies, "If a runtime exists that provides"
- Source: https://docs.flatpak.org/en/latest/dependencies, "libraries that you plan on using, this is usually the correct runtime to use!"

### RT-03: Use Freedesktop for any app, GNOME for GNOME-platform apps, KDE for KDE and most Qt apps.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/available-runtimes, "is the standard runtime that can be used for any application."
- Source: https://docs.flatpak.org/en/latest/available-runtimes, "is appropriate for any application that uses the GNOME platform."
- Source: https://docs.flatpak.org/en/latest/available-runtimes, "most Qt-based applications."

The GNOME and KDE runtimes are built on Freedesktop.

### RT-04: Do not create your own runtime.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/dependencies, "application developers should generally not consider creating their own."

### RT-05: Build with the SDK that matches the runtime and version.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/building-introduction, "Applications that use the runtime are built with the matching SDK."

### RT-06: Do not use an end-of-life runtime, extension or BaseApp.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Submissions using an end-of-life runtime, extension or baseapp"

### RT-07: Submit on a runtime hosted on Flathub, at its latest version.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "must be hosted on Flathub and must be the latest"

### RT-08: Keep the runtime current; move to a newer branch when one is available.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "Keep the runtime up to date where feasible"
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "A newer branch of the runtime used by the Flatpak package, is available."

### RT-09: Plan runtime upgrades around the support period: 2 years for Freedesktop, about a year for GNOME.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/runtimes, "A given branch of the Freedesktop runtime has a 2 year support period"
- Source: https://docs.flathub.org/docs/for-app-authors/runtimes, "Usually a given branch of the runtime is supported for an year"

The linter turns the EOL warning into an error once the runtime is EOL by three consecutive releases.

### RT-10: Bundle only what the runtime lacks, and keep the number of bundled modules low.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/dependencies, "try and keep the number of bundled modules as low as possible"
- Source: https://docs.flatpak.org/en/latest/dependencies, "rather than bundle it yourself."

### RT-11: Check what the runtime ships (`/usr/manifest.json`, `pkg-config --list-all`, `ldconfig -p`) before bundling a library.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/available-runtimes, "The best way to check software packaged in the runtime is to look at"

`flatpak run --command=pkg-config <SDK ID>//<branch> --list-all`.

### RT-12: Bundle a library for a version the runtime lacks, a patched build, or app data; otherwise use the runtime's.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/dependencies, "different versions of libraries that are in your chosen runtime"

### RT-13: Add build-time toolchains as `sdk-extensions` (`org.freedesktop.Sdk.Extension.rust-stable`, `node`, `llvm`, `openjdk`, `golang`, `dotnet`).

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/extension, "can be used to install extra extensions having"
- Source: https://docs.flatpak.org/en/latest/extension, "These are similarly made available during build and"

They are not in the final Flatpak.

### RT-14: Put an SDK extension's `bin` on the path through `build-options`, and match its name in both places.

- Scope: `flatpak`; stack: `node`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/electron, "must be the same in sdk-extensions and append-path"
- Source: https://docs.flatpak.org/en/latest/electron, "Enable the extension by adding it to"

`append-path: /usr/lib/sdk/node18/bin`; `.NET` uses `prepend-path`, `append-ld-library-path` and `prepend-pkg-config-path` the same way.

### RT-15: Use a BaseApp for a large framework (`base`, `base-version`), for example `org.electronjs.Electron2.BaseApp` for Electron.

- Scope: `flatpak`; stack: `electron`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/dependencies, "it is a good idea to check for available BaseApps before you start building."
- Source: https://docs.flatpak.org/en/latest/electron, "Using the Electron base"

## Build options and cleanup

### BUILD-01: Install into `/app` (`$FLATPAK_DEST`); leave `prefix` at its default.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://manpages.debian.org/testing/flatpak-builder/flatpak-manifest.5.en.html, "The build prefix for the modules (defaults to /app for"
- Source: https://docs.flatpak.org/en/latest/conventions, "a top-level /app directory,"

Only an extension points `prefix` elsewhere (`/app/<extension directory>`).

### BUILD-02: Remove build leftovers with `cleanup` patterns (headers, `*.a`, `*.la`, `pkgconfig`, man pages, docs).

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/manifests, "that are not wanted as part of the application, such as headers or developer"

`/include`, `/lib/pkgconfig`, `/share/man`, `*.a`, `*.la`.

### BUILD-03: Start a `cleanup` pattern with `/` to match from the prefix; otherwise it matches the basename.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/manifests, "Items starting with"
- Source: https://manpages.debian.org/testing/flatpak-builder/flatpak-manifest.5.en.html, "Note that any patterns will"

A module-level `cleanup` only matches files that module installed; top-level matches everything.

### BUILD-04: Give a build-only dependency module `cleanup: ['*']`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/manifests, "will cleanup all artifacts built from that module"

### BUILD-05: Use `cleanup-commands` for removals a pattern cannot express.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/manifests, "The `cleanup-commands` property can be a list of cleanup commands"

### BUILD-06: Do not clean up `/lib/debug` in a module either.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "has a `cleanup` with `/lib/debug` or a"

### BUILD-07: Leave `strip` and `no-debuginfo` at their defaults so a `.Debug` extension is built.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/debugging, "creates a Debug extension. This can be disabled with the"
- Source: https://manpages.debian.org/testing/flatpak-builder/flatpak-manifest.5.en.html, "extracts all debug info in ELF files to separate files and puts them into an"

### BUILD-08: Leave `separate-locales` on for an app so translations go to a `.Locale` extension.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://manpages.debian.org/testing/flatpak-builder/flatpak-manifest.5.en.html, "Separate out locale files and translations to an"
- Source: https://docs.flatpak.org/en/latest/dependencies, "They add support for more languages to the parent application or runtime."

An extension sets `separate-locales: false`.

### BUILD-09: Do not rely on the network in the build; fetch everything as a source and configure tools to work offline.

- Scope: `flatpak`; stack: `node`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/electron, "By default, flatpak-builder doesn't allow build tools to access the"
- Source: https://docs.flatpak.org/en/latest/electron, "npm_config_offline"

`--share=network` in `build-args` is for a throwaway local build only; Flathub rejects it (MAN-04).

### BUILD-10: Set build environment variables with `build-options.env` (cache directories, offline flags), not in the commands.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://manpages.debian.org/testing/flatpak-builder/flatpak-manifest.5.en.html, "This is a dictionary defining environment variables to be"

### BUILD-11: Override `build-options` per architecture with `arch`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://manpages.debian.org/testing/flatpak-builder/flatpak-manifest.5.en.html, "This is a dictionary defining a separate build options"

### BUILD-12: Write `/app` in scripts that run at runtime or in `apply_extra`; `$FLATPAK_DEST` is not set there.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/module-sources, "Please avoid using them when creating the script in the manifest"

### BUILD-13: Read user data from the XDG base directories; Flatpak maps them to `~/.var/app/<app-id>`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/conventions, "These environment variables are always set by Flatpak and override any host values."
- Source: https://docs.flatpak.org/en/latest/conventions, "applications that aren't using one of these toolkits can expect to find their XDG base directories in the following locations"

`$XDG_CONFIG_HOME`, `$XDG_DATA_HOME`, `$XDG_CACHE_HOME`, `$XDG_STATE_HOME`; use the toolkit's own call (`g_get_user_config_dir`, `QStandardPaths`, `app.getPath`) where there is one.

### BUILD-14: Build and install locally with `flatpak-builder --force-clean --user --install-deps-from=flathub --repo=repo --install builddir <manifest>`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/first-build, "flatpak-builder --force-clean --user --install-deps-from=flathub --repo=repo --install builddir org.flatpak.Hello.yml"

### BUILD-15: Build with `org.flatpak.Builder` before submitting: `flatpak run --command=flathub-build org.flatpak.Builder --install <manifest>`.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "Flathub recommends using"
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "flatpak run --command=flathub-build org.flatpak.Builder --install <manifest>"

With `extra-data`, build without `--install`, then `flatpak install --user -y ./repo $FLATPAK_ID`.

### BUILD-16: Run the manifest linter: `flatpak run --command=flatpak-builder-lint org.flatpak.Builder manifest <manifest>`.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/submission, "Please try to run the"
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "flatpak run --command=flatpak-builder-lint org.flatpak.Builder manifest <manifest>"

### BUILD-17: Run the repo linter on the build: `flatpak-builder-lint repo repo` (build with `--repo=repo`).

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "flatpak run --command=flatpak-builder-lint org.flatpak.Builder repo repo"
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "called `repo`. This is generated when"

### BUILD-18: Debug a build with `flatpak-builder --run <build-dir> <manifest> sh`, or an installed app with `flatpak run --command=sh --devel <id>`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/debugging, "$ flatpak-builder --run <build-dir> <manifest> sh"
- Source: https://docs.flatpak.org/en/latest/debugging, "$ flatpak run --command=sh --devel --filesystem=$(pwd) $FLATPAK_ID"

## Extensions

### EXT-01: Prefix an extension's ID with its extension point's ID (`<app-id>.Plugin.<name>`).

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "must prefix their ID with the extension point ID"

### EXT-02: Name an extension point after the app or runtime ID plus a generic term (`com.obsproject.Studio.Plugin`).

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/dependencies, "By convention, extension points follow the ID of the application or"

### EXT-03: Define the extension point in the app when only that app uses it, in the runtime when many do.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/extension, "it's best to define or use an extension point in the application."

### EXT-04: Create the extension's mount directory in the build (`cleanup-commands: mkdir -p ${FLATPAK_DEST}/<dir>`).

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/extension, "The directory has to end up in the final flatpak. If it is"

### EXT-05: Match an extension's `version` to the base runtime version.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/extension, "the extension version must match the base runtime version."

For GNOME and KDE runtimes the base is the Freedesktop version (`flatpak remote-info flathub -m <runtime> | grep -A 5 -F '[Extension org.freedesktop.Sdk.Extension]'`).

### EXT-06: Do not declare `.Debug`, `.Locale` or `.Sources` extensions; flatpak-builder makes them.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/extension, "do not need to be specified manually."

### EXT-07: Build an extension with `build-extension: true`, the extension point's `version` as `branch`, and `separate-locales: false`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/extension, "instructs flatpak to build an extension."
- Source: https://docs.flatpak.org/en/latest/extension, "branch must be the version declared in the extension point."

### EXT-08: Set `build-options` `prefix` and `prepend-*` for an extension; its paths are not on `PATH` or `PKG_CONFIG_PATH`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/extension, "Note that the extension prefix or location of pkg-config files will not"

### EXT-09: Ship an extension MetaInfo file so software stores can list it.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/extension, "A MetaInfo file should be provided for discoverability in software"

### EXT-10: Export a bundled extension from the app manifest with `bundle: true`, its ID under the app ID.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/extension, "property allows exporting them as separate extensions from the application"

### EXT-11: Offer an unmaintained extension point (`no-autodownload: true`) to let the host supply policies or drivers.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/extension, "Flatpak also supports"
- Source: https://docs.flatpak.org/en/latest/extension, "unmaintained extensions that allows loading"

Example: `org.mozilla.firefox.systemconfig` with `directory: etc/firefox`.

### EXT-12: End a BaseApp's ID in `BaseApp`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "must have `BaseApp` as the last component of the Flatpak ID"

### EXT-13: Keep an extension or BaseApp ABI-stable per branch, on a runtime with a stable ABI.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "BaseApps and Extensions must be built against a runtime that provides"
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "must themselves maintain a stable ABI in a"

## Manifest style

### STYLE-01: Write the manifest as JSON or YAML.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/manifests, "The input to flatpak-builder is a JSON or YAML file"

### STYLE-02: Write JSON with 4-tab indent, LF, UTF-8, double quotes, a trailing newline and no trailing commas; use `"x-comment"` for comments.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Indentation must be 4 tabs with LF line endings."
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Trailing commas are not allowed."
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Double quotes must be used for all keys and string values."

### STYLE-03: Write YAML with 2-space indent, LF, UTF-8, a trailing newline, a blank line between modules and unaligned values.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Indentation must be 2 spaces with LF line endings."
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Blank lines should be inserted between modules."
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Values must not be vertically aligned."

### STYLE-04: Order manifest keys logically, not alphabetically.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Manifest properties must be ordered logically and not alphabetically."

### STYLE-05: Order top-level keys: `id`, `runtime`, `runtime-version`, `sdk`, `command`, the base and extension keys, `rename-*`, `finish-args`, `cleanup`, `cleanup-commands`, `build-options`, `modules`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "id or app-id"
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "finish-args"
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "build-options"

`branch`, `build-extension`, `separate-locales` and `appstream-compose` sit between `sdk` and `command`.

### STYLE-06: Order module keys: `name`, `buildsystem`, `build-options`, build-system args, `only-arches`, `config-opts` or `build-commands`, `post-install`, `cleanup`, `sources`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "config-opts or build-commands"
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "post-install"

### STYLE-07: Order source keys: `type`, `url` or `path`, `mirror-urls`, checksum or `commit`/`tag`, `size`, `dest`, `strip-components`, `only-arches`, `x-checker-data`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "mirror-urls"
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "x-checker-data"

### STYLE-08: Make a sub-manifest only for generated sources; keep everything else in the main manifest.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Sub-manifests with sources must only be created when they are generated"
