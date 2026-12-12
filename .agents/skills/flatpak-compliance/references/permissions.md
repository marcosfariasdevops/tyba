# Sandbox permissions

The static permissions in `finish-args`: what a Flatpak may ask for, what it should avoid, and what Flathub refuses. The portal that replaces a permission is in `portals.md`; the need-by-need table is `needs.md`.

## Display and sockets

### SOCK-01: Do not grant both `--socket=x11` and `--socket=fallback-x11`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "in the manifest has both `--socket=x11` and `--socket=fallback-x11`."

### SOCK-02: Grant `--socket=fallback-x11` only together with `--socket=wayland`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Note that you must still use ``--socket=wayland`` for wayland permission"
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "applications that do, should use ``--socket=fallback-x11`` and ``--socket=wayland``."

The linter's code is `finish-args-fallback-x11-without-wayland`; its page describes the check backwards.

### SOCK-03: Use `--socket=fallback-x11`, not `--socket=x11`, when the app supports Wayland.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "Use `--socket=fallback-x11` instead of `--socket=x11` when the application supports Wayland."

A Wayland-only app (`--socket=wayland` alone) is a linter warning too: add `fallback-x11` when the app also runs on X11.

### SOCK-04: Grant `--share=ipc` with any X11 socket.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "in the manifest has `--socket=x11` or `--socket=fallback-x11` but no `--share=ipc`."
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "without it the X11 shared memory extension will not work"

### SOCK-05: Never grant the whole session or system bus (`--socket=session-bus`, `--socket=system-bus`).

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "stops the filtering and using them is a security risk. So they must be avoided, unless the application is a development tool."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "in the manifest has `--socket=session-bus` or `--socket=system-bus`."

Ask for the names the app talks to with `--talk-name`/`--system-talk-name`; `flatpak run --log-session-bus` lists them.

### SOCK-06: Do not deny permissions in `finish-args` (`--nosocket`, `--nodevice`, `--unshare`).

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "in the manifest has `--nosocket=socket_name`."

### SOCK-07: Grant `--socket=cups`, `pcsc`, `gpg-agent` or `ssh-auth` only when the app talks to that service.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "This is not commonly needed unless the application interacts with GPG such as e-mail clients or GPG frontends."
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "This is not commonly needed unless the application interacts with SSH such as Git clients or SSH frontends."

`pcsc` is smart-card access, `cups` the printing system; users can drop an unused one (see `PERM-02`).

### SOCK-08: Treat `--socket=gpg-agent` as a privilege grant: it may let the app perform privileged GPG operations.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "This may allow acquiring additional permissions that can be used to perform priviledged GPG operations."

### SOCK-09: Avoid `--socket=inherit-wayland-socket`; only input-method style apps need it.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "It’s a very sensitive permission as it prevents Wayland client state from being sandboxed."
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Input method applications may need this."

### SOCK-10: Use only `--socket=x11` for an app without native Wayland support.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Applications that do not support native Wayland should use only ``--socket=x11``"

## Devices

### DEV-01: Avoid `--device=all`; ask for the device class the app uses (`dri`, `input`, `usb`, `kvm`) or the USB portal.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `script` (manifest.py)
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "While not ideal, ``--device=all`` can be used to access devices like webcams, CD/DVD drives etc."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "`all` grants access to every device except `shm`, so the additional device permissions are redundant."

A `why:` comment on the line or directly above documents a justified `--device=all` and passes the script; Flathub still asks for the reason in the pull request.

### DEV-02: Back `--device=input` and `--device=usb` with `--require-version=1.16.0` or newer, or with a conditional fallback.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "such as `--device=input` or `--device=usb` but doesn't have `--require-version`."
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "``--device-if=all:!has-input-device``"

### DEV-03: Ask for `--device=dri` only for OpenGL rendering.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "``--device=dri`` - OpenGL rendering"

### DEV-04: Ask for `--device=kvm` only when the app runs virtual machines through `/dev/kvm`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Kernel based Virtual Machine ``/dev/kvm``"

### DEV-05: Ask for `--device=shm` only when the app needs `/dev/shm`; `--device=all` does not include it.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Shared Memory in ``/dev/shm``."
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "All devices, including all of the above except ``shm``"

### DEV-06: Use `--device=input` for game controllers instead of `--device=all`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Input devices as exposed in ``/dev/input``. This includes game controllers."

### DEV-07: Ask for `--allow=bluetooth` only when the app uses Bluetooth sockets.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "``--allow=bluetooth`` - Allow access to Bluetooth (``AF_BLUETOOTH``) sockets"

### DEV-08: Ask for `--allow=multiarch` only to run 32-bit programs.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/multiarch.html, "In order to set up the run time environment for 32-bit executables, first you'll need to allow it in ``finish-args``"

Static binaries then work; dynamic ones also need the `Compat.i386` extension.

### DEV-09: Use the USB portal with `--usb=` queries rather than `--device=usb`; `--device=usb` is broader and exposes every USB device.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "The ``--device=usb`` permission is broader than what the USB portal is supposed to provide and allows unfettered access to any USB device on the bus."
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "if you run a scanner driver, there is no reason for USB security devices to be accessible."

Valid uses: scanners (SANE), photo cameras (libgphoto2), flashing devices.

### DEV-10: Write USB queries with `vnd:` (vendor), `dev:` (device, always with a vendor) and `cls:` (class and subclass), joined with `+`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "a device rule always comes with a vendor rule as a device ID is only unique within a vendor."
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Queries are made out of rules. These rules are composable with ``+``."

`--usb=vnd:1234+dev:3456`, `--usb=cls:06:*` (all PTP devices). IDs are 4 hex digits; class and subclass 2.

## Filesystem

### FS-01: Never grant `--filesystem=host-root`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "in the manifest has `--filesystem=host-root`, `--filesystem=host-root:rw`, or `--filesystem=host-root:create`."

### FS-02: Avoid `host`, `host-os`, `host-etc` and `home`; use a portal, an XDG directory or a narrow path.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `script` (manifest.py)
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Avoiding full home access and instead using XDG directories such as ``xdg-music`` or ``xdg-download`` etc."
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "must be kept to an absolute minimum."

A `why:` comment documents a justified grant (a file manager, an IDE) and passes the script.

### FS-03: Do not grant both `home` and `host`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "`host` grants access to `home`. Specifying both is redundant."

### FS-04: Write home paths as `~/dir` or `home/dir`, never as `/home/...` or `/var/home/...`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "`--filesystem=~/foo`, `--filesystem=home`, `--filesystem=home/foo` should be used instead."

### FS-05: Grant `/run/media`, `/media` or `/mnt` whole, without a device subpath.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "Please use `/run/media` or `/run/media/` instead."
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Note that these should not have subpaths in them unless the value of the subpath can be consistently pre-determined."

### FS-06: Do not ask for reserved paths (`/app`, `/bin`, `/dev`, `/etc`, `/lib*`, `/proc`, `/run/flatpak`, `/run/host`, `/sbin`, `/usr`).

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "The following paths and subpaths of them are reserved and asking access to them with ``--filesystem`` will have no effect"

### FS-07: Do not grant a whole XDG base directory (`xdg-config`, `xdg-cache`, `xdg-data`, `~/.config`, `~/.cache`, `~/.local`, `~/.local/share`); name the subdirectory.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "in the manifest has filesystem access to entire `~/.config`."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "in the manifest has `--filesystem=xdg-config`, with or without any of `:ro, :rw, :create`."

Flathub excepts these only on a stated reason; a `why:` comment passes the script.

### FS-08: Do not ask for the legacy `~/.icons`, `~/.fonts` or `~/.themes`; themes ship as Flatpak extensions.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "This is a legacy path and should not be used."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "The correct way to integrate third party themes for Flatpaks is to package them as Flatpak extensions."

### FS-09: Do not ask for `~/.config/systemd`.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "in the manifest has filesystem access to `~/.config/systemd`."

Autostart and background running go through the Background portal (`portals.md`).

### FS-10: Add `:ro` to every `--filesystem` grant that does not need writing.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Using read-only access wherever possible, using the ``:ro`` option."

### FS-11: Use `:create` only when the app must create the directory if it is missing.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "read/write access, and create the directory if it doesn't exist"

### FS-12: Store config, cache and state in the XDG base directories under `~/.var/app/<app-id>`; that needs no grant.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Then no additional filesystem access would be required."

### FS-13: Prefer a named XDG user directory (`xdg-download`, `xdg-music`, `xdg-documents`, `xdg-pictures`, `xdg-videos`) to `home`, with a subpath when one is enough.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Avoiding full home access and instead using XDG directories such as ``xdg-music`` or ``xdg-download`` etc."
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "For example, ``--filesystem=xdg-documents/path``."

### FS-14: Use `xdg-run/<path>` for a socket or directory under the runtime directory, not a broader grant.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Access subdirectories of the XDG runtime directory"

`--filesystem=xdg-run/gvfsd`, `xdg-run/dconf`.

### FS-15: Use `--persist=DIR` for an app that hardcodes `~/.foo`, instead of granting `home`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "This makes it possible to avoid configuring access to the entire home directory"
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "A ``--persist=.foo`` bind mounts"

`--persist` takes no `:create`, `:ro` or `:rw` suffix and no `xdg-*` values; Flatpak creates the directory.

### FS-16: Do not retain or share configuration with a non-Flatpak install of the app.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Retaining and sharing configuration with non-Flatpak installations is to be avoided."

### FS-17: Ask for `/tmp`, `/var`, `/boot`, `/sys`, `/root` or `~/.var/app` explicitly; `home` and `host` do not include them.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "need to be explicitly requested with ``--filesystem`` and are not available with"

Inside the sandbox `/var/{cache,config,data,tmp}` already map to `~/.var/app/$FLATPAK_ID`; `--filesystem=/var` replaces them with the host's `/var`. An app sees only its own `~/.var/app/$FLATPAK_ID`.

### FS-18: Write permissions as literal values: no variable expansion or substitution in `--filesystem` or `--env`.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "these permissions are completely static"

Use `~/dir`, `xdg-*` or an absolute path.

### FS-19: Grant `/media`, `/run/media` and `/mnt` for removable media; they are shared with `host` automatically.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "The following filesystem permissions should work in most cases"
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "``/media, /run/media`` is shared automatically if they exist."

Flatpak does not control where the host mounts drives; prefer the FileChooser portal when a user picks the drive.

## D-Bus

### DBUS-01: Do not list portals in `--talk-name`; `org.freedesktop.portal.*` is allowed by default.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "Portal interfaces do not need to be manually added. These are allowed by Flatpak by default."

### DBUS-02: Do not ask to own or talk to the app's own ID or its MPRIS name; Flatpak grants both.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "This access is granted automatically by Flatpak and there is no need to specify manually."
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Any ownership beyond what is granted by default ie. own namespace and ``org.mpris.MediaPlayer2.$FLATPAK_ID`` is typically unnecessary"

### DBUS-03: Avoid `--talk-name=org.freedesktop.Flatpak`: it runs commands on the host, outside the sandbox.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "This access allows commands to run outside the sandbox."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "Granted on sufficient explanation being provided and only for Flatpak clients or development apps."

A `why:` comment documents an IDE or Flatpak client and passes the script.

### DBUS-04: Never use a wildcard over a whole desktop namespace (`org.freedesktop.*`, `org.gnome.*`, `org.kde.*`).

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "The manifest has a `talk-name` that is `org.freedesktop.*`."
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "It is recommended to use the minimum required talk-name permissions."

### DBUS-05: Do not ask to talk to `org.freedesktop.DBus`; the bus itself is always reachable.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "the bus itself ``org.freedesktop.DBus`` and portal APIs of the form ``org.freedesktop.portal.*``."

### DBUS-06: Spell the Secret Service `org.freedesktop.secrets` (lower case), or use the Secret portal.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "The correct name is `org.freedesktop.secrets`."

### DBUS-07: For GVfs use `--talk-name=org.gtk.vfs.*` and `xdg-run/gvfsd` (GTK) or `xdg-run/gvfs` (others), never `org.gtk.vfs`.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "No application should be using ``--talk-name=org.gtk.vfs`` in its manifest, as there are no D-Bus services named ``org.gtk.vfs``."

### DBUS-08: Do not own names on the system bus (`--system-own-name`).

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "are blocked by default."

### DBUS-09: Do not use `--no-talk-name` or `--no-system-talk-name`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "in the manifest has `--no-talk-name` or `--no-system-talk-name`."

### DBUS-10: Do not talk to portal backends (`org.freedesktop.impl.portal.*`) on the system bus.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "starting with `org.freedesktop.impl.portal.`."

### DBUS-11: Justify any talk name into the desktop shell (`org.kde.plasmashell`, `org.kde.KWin`).

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "in the manifest has a `--talk-name=` starting with `org.kde.plasmashell`."

A `why:` comment passes the script; Flathub grants these on a stated reason.

### DBUS-12: Request the minimum `--talk-name` set; find the names with `flatpak run --log-session-bus <app-id>`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "It is recommended to use the minimum required talk-name permissions."
- Source: https://docs.flatpak.org/en/latest/debugging.html, "This can be useful to figure out the bus names used by an application"

`flatpak run --log-system-bus` does the same for the system bus; it needs a system bus name in the permissions, a bogus one will do.

### DBUS-13: Use `--socket=session-bus` or `--socket=system-bus` only for a development tool.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "So they must be avoided, unless the application is a development tool."

### DBUS-14: Use the Secret portal, or `--talk-name=org.freedesktop.secrets`, for the Secret Service.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "The correct name is `org.freedesktop.secrets`."

### DBUS-15: Do not use dconf directly: use the dconf migration instead of `--talk-name=ca.desrt.dconf`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "you do not need direct DConf access in most cases."

### DBUS-16: Migrate old dconf settings with `--metadata=X-DConf=migrate-path=/org/example/foo/` (Flatpak 1.3.4+); the path must resemble the app ID.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "The path must be similar to your app-id or it will not be allowed"

### DBUS-17: Use the legacy dconf grants only for an old runtime or a real need for direct access.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "If you are targeting older runtimes or require direct DConf access for other reasons you can use these permissions"

`--filesystem=xdg-run/dconf`, `--filesystem=~/.config/dconf:ro`, `--talk-name=ca.desrt.dconf`, `--env=DCONF_USER_CONFIG_DIR=.config/dconf`.

### DBUS-18: Give a GTK/GNOME app `--talk-name=org.gtk.vfs.*` and `--filesystem=xdg-run/gvfsd`; a non-GTK app `--filesystem=xdg-run/gvfs`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Typical GNOME and GTK applications should use"
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Typical non-GNOME and non-GTK applications should use"

## Other finish-args

### PERM-01: Use `--metadata` only for `X-DConf=migrate-path=/your/app/path/`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `script` (manifest.py)
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "uses `--metadata` without the `X-DConf=migrate-path=/` prefix."

### PERM-02: Let users override permissions: do not ship defaults a user cannot do without (Firefox ships `--socket=pcsc` and users may remove it).

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-users/permissions, "maintainers are encouraged to allow only a limited set of permissions by default."

### PERM-03: Set `--require-version` when a permission is newer than the Flatpak builds that must run the app.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "doesn't have `--require-version`."

Linter wants at least 1.16.0 with `--device=input` or `--device=usb`.

### PERM-04: Give a newer permission (`--device=input`, `--device=usb`) a conditional fallback or a version requirement: older Flatpak fails on it.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Using newer permissions like ``input`` or ``usb`` will have no effect on older Flatpak versions and will fail when used through Flatpak commandline."

## Default sandbox

### BOX-01: Assume the default sandbox: no host files except the runtime, the app, `~/.var/app/$FLATPAK_ID` and `$XDG_RUNTIME_DIR/app/$FLATPAK_ID` (only the last two writable).

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "No access to any host files except the runtime, the app,"

### BOX-02: Assume no network, no device nodes, no host processes and no X11, system bus or PulseAudio unless granted.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "No access to the network."
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "No access to host services like X11, system D-Bus, or PulseAudio."

## Policy

### POL-01: Keep static permissions to an absolute minimum and follow XDG standards.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "must be kept to an absolute minimum."
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "Applications should rely on"

### POL-02: Use a portal instead of a static permission when a suitable one exists, is supported across the ecosystem and fits the use case.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "using the portal becomes mandatory instead of static permissions."
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "This approach enables applications to avoid having to configure blanket access"

Exceptions are decided case by case; a niche or unmaintained setup is no ground for one.

### POL-03: Do not ship overly permissive configurations or bypass security mechanisms.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "shipping overly permissive configurations will not be accepted."

### POL-04: Do not request the network or other invasive permissions for an app built on end-of-life, high-risk software.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "request the network or any other invasive permissions will not be accepted."

### POL-05: Explain in the pull request description why the app needs each permission it adds or changes.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "explain in its description why the application needs the requested access."
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "explain why the application needs the exact access in the pull request."

### POL-06: Expect permissions to be moderated apart from the linter: passing the linter or getting an exception does not approve them.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "Passing the linter or receiving a linter exception does not approve an application's permissions."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "Permission moderation is separate and does not override remaining linter errors."

### POL-07: Read the `flathub/permissions` check result; a GitHub review approval does not approve permissions.

- Scope: `flathub`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/maintenance, "Approval from a GitHub code review does not approve permissions."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "The `flathub/permissions` check reports whether the permissions are"

A moderator approves or rejects on the Flathub website; a rejection carries a rationale the bot posts.

## Network

### NET-01: Ask for `--share=network` only if the app reaches the network.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "``--share=network`` - Access the network"

### NET-02: Know that `--share=network` also exposes host services on abstract Unix sockets (X server, session bus) with no permission checks.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Giving network access also grants access to all host services listening on abstract Unix sockets"

## Audio

### AUDIO-01: Ask for `--socket=pulseaudio` only for sound; it includes the microphone, MIDI and `/dev/snd`, and is sensitive.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "It includes sound input (mic), sound output/playback, MIDI and ALSA sound devices in ``/dev/snd``."
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "This permission can be sensitive in certain situations."

## Environment

### ENV-01: Set `--env=` only to literal values; it takes no variable expansion.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "variable expansion or substitution (for example in ``--filesystem`` or ``--env``)"

Typical uses in the sources: `--env=GIO_EXTRA_MODULES=/app/lib/gio/modules/`, `--env=DOTNET_ROOT=/app/lib/dotnet`. The sources say nothing on `LD_PRELOAD`.

## Conditional permissions

### COND-01: Use conditional flags (`--socket-if=`, `--device-if=`, `--share-if=`, `--allow-if=`) only with Flatpak 1.17.0 or newer in the manifest build.

- Scope: `flatpak`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "will require Flatpak 1.17.0 or newer to build and attempting to build them with older Flatpak versions will produce an error."

The Flathub linter note speaks of 1.18.0 for the conditional syntax; see `DEV-02` for `--require-version` on a plain `usb` or `input`.

### COND-02: Write a condition as `--socket-if=PERMISSION:CONDITION`, negated with `!`: `true`, `false`, `has-input-device`, `has-usb-device`, `has-usb-portal`, `has-wayland`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Conditions can be negated by prefixing with ``!``."

### COND-03: On Flathub use only `--device-if=all:!has-input-device`, `--device-if=all:!has-usb-device` and `--device-if=usb:!has-usb-portal`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "Only `if:all:!has-input-device, if:all:!has-usb-device, if:usb:!has-usb-portal` are allowed."

### COND-04: Pair `--device-if=all:!has-input-device` with `--device=input`, and `--device-if=all:!has-usb-device` with `--device=usb`.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "uses the conditional permission `--device-if=all:!has-input-device` but no `--device=input`."
- Source: https://docs.flathub.org/docs/for-app-authors/linter, "uses the conditional permission `--device-if=all:!has-usb-device` but no `--device=usb`."

### COND-05: Use a conditional grant to narrow a broad permission while keeping old Flatpak working.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "allow users or developers to specify tighter permission grants (as they are added in new Flatpak versions) while fallback to older grants"

### COND-06: Deny with `--nosocket=`/`--unshare=` plus a conditional grant to drop an unconditional permission, for an override or a non-Flathub manifest.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "This denial can be combined with conditional grants to remove unconditional access while allowing conditional access"

On Flathub `--nosocket` and friends in `finish-args` are an error (`SOCK-06`).

