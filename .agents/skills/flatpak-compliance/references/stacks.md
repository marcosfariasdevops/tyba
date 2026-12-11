# Toolkits and languages

Rules for the toolkit and language a Flatpak is built with: Electron, Qt and KDE, GTK and GNOME, Rust, Python, Node, .NET and Java. Rules for any stack are in `manifest.md` and `permissions.md`.

## Electron

### ELEC-01: Use the Freedesktop runtime for an Electron app, with `org.freedesktop.Sdk`.

- Scope: `flatpak`; stack: `electron`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/electron.html, "The Freedesktop runtime is generally the best runtime to use with Electron applications"

### ELEC-02: Use the Electron BaseApp: set `base: org.electronjs.Electron2.BaseApp` and a matching `base-version`.

- Scope: `flatpak`; stack: `electron`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/electron.html, "Using the Electron base app is much faster and more convenient than manually building Electron dependencies."

`base-version` is the runtime branch, e.g. `'24.08'`.

### ELEC-03: Add a Node.js SDK extension (`org.freedesktop.Sdk.Extension.node<N>`) to `sdk-extensions` and put it on the path with `append-path: /usr/lib/sdk/node<N>/bin`.

- Scope: `flatpak`; stack: `electron`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/electron.html, "you need Node.js available at build time"

The extension name must be the same in `sdk-extensions` and `append-path`.

### ELEC-04: Launch the app through `zypak-wrapper` from a wrapper script named in `command`, instead of disabling the Chromium sandbox.

- Scope: `flatpak`; stack: `electron`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/electron.html, "The Electron app is run through a simple shell script that wraps"
- Source: https://docs.flatpak.org/en/latest/electron.html, "zypak-wrapper /app/main/electron-sample-app"

`zypak` makes Chromium's sandbox work inside Flatpak; do not pass `--no-sandbox`.

### ELEC-05: Default an Electron app to X11: `--socket=x11`, so it runs under Xwayland in a Wayland session.

- Scope: `flatpak`; stack: `electron`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/electron.html, "for display access, only X11 should be used as the default configuration"

### ELEC-06: Offer native Wayland on Electron 20 or newer with `--ozone-platform-hint=auto`.

- Scope: `flatpak`; stack: `electron`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/electron.html, "the --ozone-platform-hint=auto flag can be passed to the program"

`auto` picks Wayland in a Wayland session and X11 or Xwayland otherwise.

### ELEC-07: Enable native Wayland by default only with both `--socket=wayland` and `--socket=fallback-x11`.

- Scope: `flatpak`; stack: `electron`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/electron.html, "To make native Wayland the default for users, --socket=fallback-x11 and --socket=wayland must be used in the manifest."

The page notes native Wayland in Electron is still experimental and advises X11 as the default.

### ELEC-08: Set `XCURSOR_PATH` to the host icon directories for correct cursor scaling under Wayland.

- Scope: `flatpak`; stack: `electron`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/electron.html, "the XCURSOR_PATH environment variable must be set to the host's corresponding directories"

`--env=XCURSOR_PATH=/run/host/user-share/icons:/run/host/share/icons`.

### ELEC-09: Do not request `--talk-name=org.freedesktop.Notifications` for Electron notifications; libnotify 0.8.0 or newer uses the notification portal.

- Scope: `flatpak`; stack: `electron`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/electron.html, "is not required anymore"

`org.electronjs.Electron2.BaseApp` ships `libnotify>=0.8.0` since `branch/23.08`.

### ELEC-10: Make the desktop file name the Flatpak ID: set `desktopName` in `package.json` (e.g. `"com.example.MyApp.desktop"`).

- Scope: `flatpak`; stack: `electron`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/electron.html, "In Flatpak the name of the desktop file must be the id of the Flatpak."

Otherwise the window icon can go missing under Wayland. For a repacked binary, run `patch-desktop-filename` from the BaseApp on `resources/app.asar`.

### ELEC-11: For `setProgressBar` and `setBadgeCount`, use the correct desktop file name and add `--talk-name=com.canonical.Unity`.

- Scope: `flatpak`; stack: `electron`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/electron.html, "The Flatpak also needs the --talk-name=com.canonical.Unity permission."

### ELEC-12: For a tray icon, grant `--talk-name=org.kde.StatusNotifierWatcher`; current Electron needs no name ownership.

- Scope: `flatpak`; stack: `electron`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/desktop-integration.html, "you must at least have the --talk-name=org.kde.StatusNotifierWatcher permission to register an item"
- Source: https://docs.flatpak.org/en/latest/desktop-integration.html, "known exceptions include Electron versions older than 23.3.0"

Do not add `--own-name=org.kde.*` for current Electron.

### ELEC-13: Build offline: generate the npm or yarn sources with `flatpak-node-generator` and include `generated-sources.json` in the module.

- Scope: `flatpak`; stack: `electron`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/electron.html, "Node.js packages must be downloaded prior to running the build."
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "There is no network access during the build process."

`flatpak-node-generator npm package-lock.json`; for yarn use `yarn.lock`.

### ELEC-14: Install with the offline npm cache: set `npm_config_offline: 'true'` and `XDG_CACHE_HOME`/`npm_config_cache` under `/run/build/<module>/flatpak-node`, and run `npm install --offline`.

- Scope: `flatpak`; stack: `electron`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/electron.html, "installing dependencies from packages that have already been cached"

### ELEC-15: Run `npm` from a module that has `node_modules` absent when generating sources, and keep `package-lock.json` or `yarn.lock` committed.

- Scope: `flatpak`; stack: `electron`
- Level: `should`
- Check: `review`
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/node/README.md, "you must run this script when the node_modules directory is NOT present"

Generate the lockfile with `npm install --package-lock-only`.

### ELEC-16: Do not package prebuilt Electron or app binaries; use the BaseApp's Electron and build the app code from source.

- Scope: `flathub`; stack: `electron`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Binary or precompiled files must not be present in the submission pull request."

Flathub may grant case-by-case exceptions to well-known vendors only.

## Qt and KDE

### QT-01: Use `org.kde.Platform` with `org.kde.Sdk` as runtime and SDK for a Qt app.

- Scope: `flatpak`; stack: `qt`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/qt.html, "we have the org.kde.Platform runtime (and corresponding org.kde.Sdk sdk runtime) that will offer us most Qt modules and KDE Frameworks"

Use the `<Qt version>-<release>` branch, e.g. `5.15-24.08`.

### QT-02: Do not bundle Qt over the KDE runtime; to control Qt yourself, base on `org.freedesktop.Platform` and bundle only the parts you need.

- Scope: `flatpak`; stack: `qt`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/qt.html, "it's also possible to use the org.freedesktop.Platform as a base and bundle the parts of Qt you need"

### QT-03: Build a Qt app with `cmake-ninja` and `-DCMAKE_BUILD_TYPE=RelWithDebInfo` (or `Release`).

- Scope: `flatpak`; stack: `qt`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/qt.html, "buildsystem: cmake-ninja"

From the page's example manifest.

### QT-04: Give a Qt app `--share=ipc`, `--device=dri` and both `--socket=wayland` and `--socket=fallback-x11`.

- Scope: `flatpak`; stack: `qt`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/qt.html, "- --socket=fallback-x11"
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "applications that do, should use --socket=fallback-x11 and --socket=wayland"

Use only `--socket=x11` if the app has no native Wayland support.

### QT-05: Rely on Qt's portal support instead of blanket filesystem access.

- Scope: `flatpak`; stack: `qt`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Interface toolkits like GTK3 and Qt5 implement transparent support for portals"

### QT-06: For a Qt app on Wayland that wants a GTK look, install `org.kde.WaylandDecoration.QAdwaitaDecorations` (Qt 5.15-22.08+ and 6.5+ runtimes).

- Scope: `flatpak`; stack: `qt`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/desktop-integration.html, "org.kde.WaylandDecoration.QAdwaitaDecorations and org.kde.WaylandDecoration.QGnomePlatform-decoration need to be installed"

Older runtimes use `org.kde.PlatformTheme.QGnomePlatform`; part of upstream Qt from 6.8.

### QT-07: Ship a Qt theme as an `org.kde.KStyle.<Name>` extension built for the app's KDE runtime branch.

- Scope: `flatpak`; stack: `qt`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/desktop-integration.html, "The theme needs to be available for the KDE runtime branch used by the application."

### QT-08: For a Qt tray icon, grant `--talk-name=org.kde.StatusNotifierWatcher`; KNotifications needs no name ownership.

- Scope: `flatpak`; stack: `qt`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/desktop-integration.html, "you must at least have the --talk-name=org.kde.StatusNotifierWatcher permission to register an item"
- Source: https://docs.flatpak.org/en/latest/desktop-integration.html, "Current versions of Electron, Chromium, KNotifications, and libappindicator are known to work without ownership permissions."

### QT-09: Report KDE runtime problems upstream instead of patching around them in the manifest.

- Scope: `flatpak`; stack: `qt`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/qt.html, "If you discover any issues we encourage you to report them"

The runtime lives at `invent.kde.org/packaging/flatpak-kde-runtime`.

## GTK and GNOME

### GTK-01: Use `org.gnome.Platform` with `org.gnome.Sdk` as runtime and SDK for a GTK or libadwaita app.

- Scope: `flatpak`; stack: `gtk`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/desktop-integration.html, "applications using up-to-date org.gnome.Platform 3.24+"

### GTK-02: Do not request direct dconf access; with glib 2.60.5 and xdg-desktop-portal 1.1.0 it is not needed in most cases.

- Scope: `flatpak`; stack: `gtk`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "you do not need direct DConf access in most cases"

### GTK-03: Migrate existing host dconf settings with `--metadata=X-DConf=migrate-path=/org/example/foo/`.

- Scope: `flatpak`; stack: `gtk`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "to migrate the DConf settings on the host into the sandbox by adding"

Needs Flatpak 1.3.4 or newer. The path must resemble the app ID or it is not allowed.

### GTK-04: Give a GTK app gvfs access with `--talk-name=org.gtk.vfs.*` and `--filesystem=xdg-run/gvfsd`.

- Scope: `flatpak`; stack: `gtk`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Typical GNOME and GTK applications should use"

Non-GTK apps use `--filesystem=xdg-run/gvfs` instead.

### GTK-05: Do not use `--talk-name=org.gtk.vfs` without the `.*`.

- Scope: `flatpak`; stack: `gtk`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "No application should be using --talk-name=org.gtk.vfs in its manifest"

There is no D-Bus service named `org.gtk.vfs`.

### GTK-06: Use GTK's portal support for file choosers and similar; do not add filesystem access to replace it.

- Scope: `flatpak`; stack: `gtk`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Interface toolkits like GTK3 and Qt5 implement transparent support for portals"

For code that is not on a toolkit with portal support, call the portal APIs directly.

### GTK-07: Rely on the Settings portal for the theme on Wayland; do not bundle host themes.

- Scope: `flatpak`; stack: `gtk`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/desktop-integration.html, "On Wayland, the active theme is exposed via the corresponding Settings portal."

Package a GTK theme as an extension if it is to be available in the sandbox.

## Rust

### RUST-01: Add `org.freedesktop.Sdk.Extension.rust-stable` to `sdk-extensions`, on the branch matching the runtime.

- Scope: `flatpak`; stack: `rust`
- Level: `should`
- Check: `review`
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/cargo/README.md, "Rust and cargo is provided by the Flatpak extension org.freedesktop.Sdk.Extension.rust-stable"
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/cargo/README.md, "The $branch must match the runtime-version of org.freedesktop.Sdk."

GNOME and KDE runtimes are based on `org.freedesktop.Sdk`.

### RUST-02: Put the extension on the path with `append-path: /usr/lib/sdk/rust-stable/bin` in `build-options`.

- Scope: `flatpak`; stack: `rust`
- Level: `should`
- Check: `review`
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/cargo/README.md, "append-path: /usr/lib/sdk/rust-stable/bin is used to add the location in the Flatpak extension where rust and cargo binaries are located"

### RUST-03: Generate `cargo-sources.json` from `Cargo.lock` with `flatpak-cargo-generator.py` and list it in `sources`.

- Scope: `flatpak`; stack: `rust`
- Level: `must`
- Check: `review`
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/cargo/README.md, "python3 flatpak-cargo-generator.py /path/to/Cargo.lock -o cargo-sources.json"
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/cargo/README.md, "should be added to the Flatpak manifest inside sources"

Regenerate it whenever `Cargo.lock` changes.

### RUST-04: Build offline: set `CARGO_NET_OFFLINE: 'true'` and run `cargo --offline fetch` and `cargo build --offline --release`.

- Scope: `flatpak`; stack: `rust`
- Level: `must`
- Check: `review`
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/cargo/README.md, "cargo build --offline --release --all-features"
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "There is no network access during the build process."

### RUST-05: Set `CARGO_HOME` to `/run/build/<module-name>/cargo`, or install the generated `cargo/config` as `.cargo/config.toml`.

- Scope: `flatpak`; stack: `rust`
- Level: `should`
- Check: `review`
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/cargo/README.md, "Either the CARGO_HOME environment variable needs to be set to /run/build/$module-name/cargo"

### RUST-06: Copy the generated config to `.cargo/config.toml` when the build sets its own `CARGO_HOME` or has bare git dependencies.

- Scope: `flatpak`; stack: `rust`
- Level: `should`
- Check: `review`
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/cargo/README.md, "In this case, copy the generated config to .cargo in the Flatpak manifest"

Symptom: `can't checkout from '$git-url': you are in the offline mode`.

### RUST-07: Vendor the crates (`cargo vendor`) into a source tarball as an alternative to `cargo-sources.json`.

- Scope: `flatpak`; stack: `rust`
- Level: `should`
- Check: `review`
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/cargo/README.md, "create a vendored tarball which has all the cargo modules inside it along with the source code"

Easier to automate per release; the generator needs the manifest updated each release.

## Python

### PY-01: Install Python dependencies with `flatpak-pip-generator`, which writes a `python3-<name>.json` module for the manifest.

- Scope: `flatpak`; stack: `python`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/python.html, "flatpak-pip-generator can be used to generate the necessary manifest JSON"

`python3 flatpak-pip-generator --requirements-file=requirements.txt`; pass `--runtime` for the right Python version.

### PY-02: Install the app itself with `pip3 install --prefix=/app` in a `simple` module.

- Scope: `flatpak`; stack: `python`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/python.html, "the --prefix=/app option is important, because otherwise pip would try to install the module under /usr/"

`/usr` is read-only in the sandbox.

### PY-03: Prefer universal wheels and sdists; build platform wheels from source unless `--prefer-wheels` is deliberate.

- Scope: `flatpak`; stack: `python`
- Level: `should`
- Check: `review`
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/pip/readme.md, "universal wheels (none-any.whl) > sdists"
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/pip/readme.md, "Platform specific wheels are ignored unless explicitly enabled"

### PY-04: Never use `--share=network` in `build-args` to let `pip` download packages at build time.

- Scope: `flatpak`; stack: `python`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "There is no network access during the build process. This means using --share=network inside build-args will not work."

Generate the modules with the pip generator instead.

## Node

### NODE-01: Generate npm, yarn or pnpm sources with `flatpak-node-generator <npm|yarn|pnpm> <lockfile>`, which writes `generated-sources.json`.

- Scope: `flatpak`; stack: `node`
- Level: `must`
- Check: `review`
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/node/README.md, "flatpak-node-generator takes a package manager (npm, yarn, or pnpm), and a path to a lockfile for that package manager."

### NODE-02: Use a Node.js SDK extension (`org.freedesktop.Sdk.Extension.node<N>`) and pass it with `--node-sdk-extension`.

- Scope: `flatpak`; stack: `node`
- Level: `should`
- Check: `review`
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/node/README.md, "Flatpak node SDK extension (e.g. org.freedesktop.Sdk.Extension.node24//25.08)"

### NODE-03: Run the generator with `node_modules` absent; for npm generate the lockfile with `--package-lock-only`.

- Scope: `flatpak`; stack: `node`
- Level: `must`
- Check: `review`
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/node/README.md, "If you're using npm, you must run this script when the node_modules directory is NOT present."

### NODE-04: Pass `--no-devel` (and `--production` to `npm install`) to leave out dev dependencies of a built app.

- Scope: `flatpak`; stack: `node`
- Level: `should`
- Check: `review`
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/node/README.md, "If you're on npm or pnpm and you don't want to include devel dependencies, pass --no-devel."

### NODE-05: Install offline: `npm install --offline` with `npm_config_offline: 'true'`; for pnpm use `pnpm install --offline --frozen-lockfile`.

- Scope: `flatpak`; stack: `node`
- Level: `should`
- Check: `review`
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/node/README.md, "pnpm install --offline --frozen-lockfile"

### NODE-06: Split a large sources file with `--split` so it fits the GitHub size limit.

- Scope: `flatpak`; stack: `node`
- Level: `should`
- Check: `review`
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/node/README.md, "the generated-sources.json may be larger than GitHub's maximum size"

### NODE-07: With node-chromedriver, set `CHROMEDRIVER_SKIP_DOWNLOAD=true` and add the generated chromedriver directory to `PATH`.

- Scope: `flatpak`; stack: `node`
- Level: `should`
- Check: `review`
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/node/README.md, "Add CHROMEDRIVER_SKIP_DOWNLOAD=true to your environment variables."

## .NET

### DOTNET-01: Use `org.freedesktop.Platform` with a `dotnet<N>` SDK extension, and set `prepend-path`, `append-ld-library-path` and `prepend-pkg-config-path` under `/usr/lib/sdk/dotnet<N>`.

- Scope: `flatpak`; stack: `dotnet`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/dotnet.html, "org.freedesktop.Sdk.Extension.dotnet8"
- Source: https://docs.flatpak.org/en/latest/dotnet.html, "prepend-path: "/usr/lib/sdk/dotnet8/bin""

### DOTNET-02: Add a `dotnet` module that runs `/usr/lib/sdk/dotnet<N>/bin/install.sh`, and set `--env=DOTNET_ROOT=/app/lib/dotnet`.

- Scope: `flatpak`; stack: `dotnet`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/dotnet.html, "/usr/lib/sdk/dotnet8/bin/install.sh"
- Source: https://docs.flatpak.org/en/latest/dotnet.html, "--env=DOTNET_ROOT=/app/lib/dotnet"

This bundles the .NET runtime into the app.

### DOTNET-03: Generate NuGet sources with `flatpak-dotnet-generator.py` into `nuget-sources.json` and list it in `sources`.

- Scope: `flatpak`; stack: `dotnet`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/dotnet.html, "Run the NuGet source config generator script flatpak-dotnet-generator.py"
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/dotnet/README.md, "Tool to automatically generate a flatpak-builder sources file from a .NET Core .csproj file."

`python3 flatpak-dotnet-generator.py --dotnet 8 --freedesktop 24.08 nuget-sources.json <app>/<project>.csproj`.

### DOTNET-04: Pass `--source ./nuget-sources` to `dotnet build` and `dotnet publish`.

- Scope: `flatpak`; stack: `dotnet`
- Level: `must`
- Check: `review`
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/dotnet/README.md, "make sure you add the --source nuget-sources argument"

### DOTNET-05: Publish with `dotnet publish ... -c Release --no-self-contained` and copy the output to `${FLATPAK_DEST}/bin`.

- Scope: `flatpak`; stack: `dotnet`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/dotnet.html, "dotnet publish <project-name>.csproj -c Release --no-self-contained --source ./nuget-sources"

### DOTNET-06: Use a Linux-compatible desktop framework (Avalonia, Uno, Eto, GtkSharp, Gir.Core).

- Scope: `flatpak`; stack: `dotnet`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/dotnet.html, "The application is built with a Linux-compatible .NET desktop application framework"

## Java

### JAVA-01: Use an OpenJDK SDK extension (`org.freedesktop.Sdk.Extension.openjdk<N>`) as a build extension or in `sdk-extensions`.

- Scope: `flatpak`; stack: `java`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/extension.html, "org.freedesktop.Sdk.Extension.openjdk11 as a build-extension"

### JAVA-02: For Gradle, generate a sources file with the `flatpak-gradle-generator` plugin and point `repositories` at its offline repository.

- Scope: `flatpak`; stack: `java`
- Level: `should`
- Check: `review`
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/gradle/README.md, "Using a Gradle plugin"
- Source: https://raw.githubusercontent.com/flatpak/flatpak-builder-tools/master/gradle/README.md, "Gradle will use the normal repositories such as Maven Central during regular ("online") builds, and the "offline repository" in the flatpak-builder sandbox environment."

Add the offline repository to `pluginManagement` in `settings.gradle` too.
