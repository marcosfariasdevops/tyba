# Desktop integration and AppStream

What the app installs for the desktop and the store: the desktop file, icons, the MetaInfo file, and every other exported file. For a GNOME or KDE app the HIG-level quality of the MetaInfo (name, summary, screenshots, brand colours) is also in `gnome-compliance` and `kde-compliance`.

## Desktop file

### DESK-01: Do not write `flatpak run` into the desktop file's `Exec`; Flatpak rewrites it on install.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (appdata.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "Desktop files do not need to manually make the `Exec` value `flatpak run ...` as that is done by `flatpak` itself during installation."

### DESK-02: Set the desktop file's `Icon` to the app ID (`$FLATPAK_ID`, `$FLATPAK_ID.foo` or `$FLATPAK_ID-foo`).

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (appdata.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "The value must be of the following patterns: `$FLATPAK_ID`, `$FLATPAK_ID.foo` or `$FLATPAK_ID-foo`."

### DESK-03: Do not hide a graphical app's desktop file (`Hidden=true`, `NoDisplay=true`).

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (appdata.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "This is only allowed for console applications."

### DESK-04: Include a desktop file for every graphical app.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "All graphical applications must include a desktop file."

### DESK-05: Name the desktop file `<app ID>.desktop` and install it in `/app/share/applications/`; only `$FLATPAK_ID.desktop`, `$FLATPAK_ID.foo.desktop` and `$FLATPAK_ID-foo.desktop` are exported.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/conventions.html, "must be placed in /app/share/applications/"
- Source: https://docs.flatpak.org/en/latest/conventions.html, "Flatpak will export the following desktop filename patterns:"
- Source: https://docs.flatpak.org/en/latest/conventions.html, "Unless a desktop file is exported by Flatpak, host applications cannot access it."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "are either not installed to the proper location during the build or does not match the `$FLATPAK_ID`."

### DESK-06: Check the desktop file with `desktop-file-validate` and fix every error it reports.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/conventions.html, "The desktop-file-validate command can be used to check for errors in desktop files."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "supplied in the build have failed validation with `desktop-file-validate`."

### DESK-07: Give the desktop file an `Exec` key whose value is the command to run (the manifest `command`), not a `flatpak run` line.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "Desktop files must have an `Exec` key."
- Source: https://docs.flatpak.org/en/latest/conventions.html, "The original value of the key becomes the value of the --command"

### DESK-08: Set a non-empty `Icon` key; a file extension on it may only be `svg`, `svgz` or `png`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "There must be an icon key present in the desktop file of a graphical application."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "The `Icon` key in the desktop file must have a proper value."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "only `svg, svgz, png` are allowed."

### DESK-09: Set `Terminal=true` in the desktop file of a console app that is shown on the desktop.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "This is for console applications only."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "but no `Terminal=true` is present."

### DESK-10: List at least one valid Menu specification category in the desktop file; do not rely on generic ones (`GTK`, `Qt`, `KDE`, `GNOME`, `GUI`, `Application`), which are filtered out.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "as these are filtered by Appstream."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "and no proper (non low-quality) category."
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "for a list of valid category names."

Such words can go in `Keywords`. Categories set in the MetaInfo file override the desktop file's.

## MetaInfo

### META-01: Ship a MetaInfo file whose `<id>` is the app ID.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (appdata.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "does not match the `FLATPAK_ID` (the `id` or `app-id` used in the Flatpak manifest)."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "is missing from the build."

### META-02: Declare `<launchable type="desktop-id">` with the app ID's desktop file.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (appdata.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "All MetaInfo files for desktop applications must have the launchable tag."

### META-03: Include screenshots as raster images (no SVG).

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (appdata.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "is missing screenshots or the screenshots are not properly defined under the `screenshots/screenshot/image` tag."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "There is a SVG or SVGZ screenshot link in the MetaInfo file."

### META-04: Include an OARS `<content_rating>`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (appdata.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "content-rating-missing"

### META-05: List releases, each with a `version` and a `date` or `timestamp`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (appdata.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "release-version-missing, release-time-missing"

### META-06: Declare `<project_license>` (SPDX; `LicenseRef-proprietary=<URL>` for proprietary) and `<metadata_license>`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (appdata.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "is missing the `project_license` tag."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "Proprietary licenses must use `LicenseRef-proprietary` with a link to the license."

### META-07: Name the developer (`<developer id="..."><name>`).

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (appdata.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "is missing a developer tag."

### META-08: Install the MetaInfo file as `/app/share/metainfo/<app ID>.metainfo.xml`, not the legacy `/app/share/appdata/<app ID>.appdata.xml`.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/conventions.html, "MetaInfo files should be named using the application ID, must end with the .metainfo.xml file extension, and must be placed in /app/share/metainfo/."
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "are considered to be the legacy path and filename, respectively."

### META-09: Make the MetaInfo filename and its `<id>` match the manifest's `id` exactly.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "This ID and the filename must match exactly with the `id` set in the Flatpak manifest."

### META-10: Validate the MetaInfo file with `flatpak run --command=flatpak-builder-lint org.flatpak.Builder appstream <id>.metainfo.xml` and fix warnings as well as errors.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "flatpak run --command=flatpak-builder-lint org.flatpak.Builder appstream %{id}.metainfo.xml"
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "Both errors and warnings are considered to be fatal by `appstreamcli`"
- Source: https://docs.flatpak.org/en/latest/conventions.html, "The appstreamcli validate --explain command can be used to check MetaInfo files for errors."

### META-11: Start the MetaInfo file with the XML declaration and a `<component>` whose `type` fits the app: `desktop-application`, `console-application`, `addon` or `runtime`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "All MetaInfo files must start with:"
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "is for graphical desktop applications."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "The following types are supported on Flathub:"

### META-12: Do not rename the `<id>` unless absolutely necessary; when you must, add the old ID as `<provides><id>` and `<replaces><id>`.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "should not be renamed unless absolutely necessary."
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "please add the old"

Renaming the Flatpak ID itself means a resubmission. `rename-appdata-file` in the manifest adds the old ID to `provides` itself.

### META-13: Give the MetaInfo file a `<metadata_license>` (CC0-1.0 or FSFAP when upstream gives none) and a `<project_license>` that is a valid SPDX identifier or expression.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "it should be licensed with FSFAP or Creative Commons Zero, version 1."
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "The value must be a valid SPDX license identifier or a valid SPDX License expression."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "has an invalid or unknown license tag."

### META-14: Use only `p`, `ol`/`ul` with `li`, `em` and `code` in `<description>`, with at least one non-empty `p`, `ol` or `ul`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "Only the following child tags are supported:"
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "The description must have at least one non empty `p`, `ol` or `ul` tag."

### META-15: Say in the description when the app exists only in a few languages, and mention or link any post-install step, each as a bold `**...**` paragraph.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "only exists in a small number of select locales"
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "they **must** be mentioned or linked."
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "will make the content of any `p` tag bold"

### META-16: Declare exactly one `<launchable type="desktop-id">`, naming an installed desktop file that follows the exportable patterns.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "Multiple launchable tags must not be used."
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "The value must correspond to an installed desktop file"
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "was not found."

With the tag present, `appstreamcli compose` takes the icon, keywords and categories from the desktop file.

### META-17: Generate the age rating with the OARS generator, as `oars-1.1`, and tag it from what the app really contains.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "Use the OARS website to generate age rating information for your application."
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "Applications must be properly tagged by OARS data based on their content."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "or has an invalid `type` key present."

### META-18: Point each screenshot `<image>` at a direct image URL; for a git-hosted image use a tag or a commit, not a branch.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "must be a direct link to a image resource on the web."
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "link should be from a tag or a commit and not a branch."

### META-19: Mark one screenshot `type="default"`.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "is missing `type=default` on one of them."

### META-20: Build with `--compose-url-policy=full --mirror-screenshots-url=https://dl.flathub.org/media` when the app is built or uploaded outside Flathub, so screenshots are mirrored.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "Externally built or uploaded apps must ensure that it was built using"
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "Externally uploaded apps must ensure to"

### META-21: Order releases by version (check with `appstreamcli vercmp`), with no release dated in the future.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "Release dates must not be in the future and versions must be properly ordered"
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "are not in the proper order."

### META-22: Add a `<translation type="gettext">` or `<translation type="qt">` tag with the translation file prefix, and install the files where `appstreamcli compose` looks.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "need to provide the prefix of"
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "expects the translations at:"

For gettext that is `/app/share/locale/<lang>/LC_MESSAGES/<id>.mo`.

### META-23: Translate MetaInfo text with `xml:lang` siblings: never put `xml:lang` on the English value, and for `description` put it on each `p` and `li`, not on `description`, `ul` or `ol`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "English tag values must not use the `xml:lang` property."
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "has to be translated by each"
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "has translated the `description` tag itself."

### META-24: Give `<developer>` a reverse-DNS `id` and one untranslated `<name>` that is the app's author or developer.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "The `id` must be a reverse DNS, for example `org.example`."
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "must be the author or developer of the application."
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "Only one `developer` tag and only one child `name` tag in"

### META-25: Use `<requires>`, `<recommends>` and `<supports>` at most once each, and `<requires>` only for hard needs.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "Each of these parent tags must be present at most once in the metainfo"
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "denotes an absolute requirement on the property"

Desktop and touch: `<supports>` with `keyboard`, `pointing`, `touch`. Desktop only: `<requires>` with `keyboard`, `pointing`. A required gamepad goes in `<requires>`, an optional one in `<supports>`.

### META-26: Set `<display_length>` to a realistic minimum window size in logical pixels: 360 for mobile and desktop, 768 for desktop only.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "The tag value must be a positive integer, measured in logical pixels."
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "should be a realistic measurement of"
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "Usually `360` is used as a baseline here."

### META-27: Give an application extension a MetaInfo file with `type="addon"` and an `<extends>` tag naming the app.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "All extensions should include a MetaInfo file and all application"

### META-28: Prefix non-standard MetaInfo tags with `x-` or put them under `<custom>`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "Non-standard tags must be prefixed with `x-`"

## Icons

### ICON-01: Name the app icon after the app ID, as PNG or SVG, in `/app/share/icons/hicolor/<size>/apps/`.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/conventions.html, "Icons must be named using the application's ID, be in either PNG or SVG"
- Source: https://docs.flatpak.org/en/latest/conventions.html, "/app/share/icons/hicolor/$size/apps/"

For example `hicolor/128x128/apps/org.gnome.Dictionary.png` or `hicolor/scalable/apps/org.gnome.Dictionary.svg`.

### ICON-02: Provide an icon for every graphical app: an SVG, or at least a 256x256 PNG.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Graphical applications must provide, preferably a SVG icon or at least"
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "All desktop applications must install icons of the"

### ICON-03: Make the icon square and no larger than 512x512 pixels.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/conventions.html, "Icons must be square-shaped, meaning their width and height must be the"
- Source: https://docs.flatpak.org/en/latest/conventions.html, "The maximum size allowed by the specification is 512x512px."

### ICON-04: Put only SVG files in `hicolor/scalable/apps` and only PNG files in the sized `hicolor/<size>/apps` folders.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "The scalable folder is only reserved for SVG icons."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "The sized folders are only reserved for PNG icons."

### ICON-05: Name at least one icon `$FLATPAK_ID`, `$FLATPAK_ID.foo` or `$FLATPAK_ID-foo` (with `.png`, `.svg` or `.svgz`); other names are not exported.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/conventions.html, "Flatpak will export the following icon name patterns:"
- Source: https://docs.flatpak.org/en/latest/conventions.html, "Unless an icon is exported by Flatpak, host applications cannot access it."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "An icon is considered by Flatpak to be exportable if it matches any of"

### ICON-06: Install a PNG of at least 128px or an SVG, so `appstreamcli compose` can generate the catalogue icons.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "provided atleast a 128px png icon or a SVG icon"

### ICON-07: Install the icon the desktop file's `Icon` key names, under the exact filename.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "is not installed to the proper"

### ICON-08: For a console app, name an installed icon with `<icon type="stock">` and no extension, or use `<icon type="remote">` with a URL.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "must not contain the extension suffix."
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "can be used with the tag value being a direct HTTP(S)"

## Exported files

### EXPORT-01: Prefix every file the app exports with its app ID.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/manifests.html, "must be prefixed using the"
- Source: https://docs.flatpak.org/en/latest/manifests.html, "Exports are application files that are made available to the host"

### EXPORT-02: Rename exported files in the app's own source rather than with `rename-icon`, `rename-desktop-file` or `rename-appdata-file`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/manifests.html, "The best way to"
- Source: https://docs.flatpak.org/en/latest/manifests.html, "renaming files in tree is therefore the most"

### EXPORT-03: When you rename a desktop file or MetaInfo file in the manifest, keep the `<launchable>` and `<id>` consistent.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "If `rename-desktop-file` is used in the manifest, this tag will also"
- Source: https://docs.flathub.org/docs/for-app-authors/metainfo-guidelines, "can automatically update the"

### EXPORT-04: Install a D-Bus service file as `/app/share/dbus-1/services/<app ID>.service` (or `<app ID>.foo.service`).

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/conventions.html, "must end in .service."
- Source: https://docs.flatpak.org/en/latest/conventions.html, "The rest of the filename must match"

### EXPORT-05: Set the service file's `Name` key to the filename without `.service`, and own a D-Bus name equal to the app ID.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/conventions.html, "The value of the Name key inside the service file must match"
- Source: https://docs.flatpak.org/en/latest/conventions.html, "the D-Bus service name is expected to be the same as the application ID"

### EXPORT-06: Install a GNOME Shell search provider as `/app/share/gnome-shell/search-providers/<app ID>-search-provider.ini` (the name may be a subname).

- Scope: `flatpak`; stack: `gtk`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/conventions.html, "The search provider file must be installed as"
- Source: https://docs.flatpak.org/en/latest/conventions.html, "Flatpak will mark all search providers files as disabled when exporting"

### EXPORT-07: Install a KRunner D-Bus plugin as `/app/share/krunner/dbusplugins/<app ID>.desktop` (Flatpak 1.16.0 or newer; the name may be a subname).

- Scope: `flatpak`; stack: `qt`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/conventions.html, "The plugin file must be installed as"
- Source: https://docs.flatpak.org/en/latest/conventions.html, "Flatpak supports exporting these since 1.16.0"

### EXPORT-08: Install a MIME definition as `/app/share/mime/packages/<app ID>.xml` (or `<app ID>-mime.xml`), and do not rely on its magic rules or glob priority.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/conventions.html, "The MIME file must be installed as"
- Source: https://docs.flatpak.org/en/latest/conventions.html, "Flatpak may rewrite these MIME files to remove magic mime"

## Fonts, themes and other integration

### THEME-01: Ship a GTK or Qt theme as a Flatpak extension on the runtime's extension point (`org.gtk.Gtk3theme`, `org.kde.KStyle`), not from the host.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/desktop-integration.html, "The solution to this is to package the themes as flatpaks."
- Source: https://docs.flatpak.org/en/latest/extension.html, "it's best to define or use an"
- Source: https://docs.flatpak.org/en/latest/extension.html, "are automatically installed by Flatpak"

### THEME-02: Read the colour scheme through the Settings portal; the app has to support reading it.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/desktop-integration.html, "The application needs to support reading it, and the proper portal backends"

### THEME-03: Do not depend on host fontconfig files; use the runtime's fontconfig and the fonts exposed under `/run/host/fonts`, `/run/host/local-fonts` and `/run/host/user-fonts`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/desktop-integration.html, "Fontconfig config files from the host are not exposed."
- Source: https://docs.flatpak.org/en/latest/desktop-integration.html, "are exposed at /run/host/fonts"

### THEME-04: Look for host icon themes in `/run/host/share/icons` and `/run/host/user-share/icons`, not in `~/.icons`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/desktop-integration.html, "host icons from /usr/share/icons are exposed"
- Source: https://docs.flatpak.org/en/latest/desktop-integration.html, "is a legacy path and should not be used."

### THEME-05: Use a status icon only as a supplement, never as the only way to reach a feature or status (no tray-only "minimize to tray").

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/desktop-integration.html, "to ensure compatibility, it is recommended to use status icons only"

### THEME-06: Draw the app's own window controls on Wayland (toolkits do this); use `libdecor` for a raw Wayland client.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/desktop-integration.html, "applications must always provide their own."
