# Portals

The portals an app should use instead of static permissions, what each one replaces, and the habits that go with them (window identifiers, requests, sessions, denial). The permissions themselves are in `permissions.md`; the need-by-need table is `needs.md`.

## Why portals

### PORTAL-01: Use a portal instead of a static permission when one covers the use case.

- Scope: `flathub`; stack: `any`
- Level: `must`
- Check: `review`
- Source: https://docs.flathub.org/docs/for-app-authors/requirements, "using the portal becomes mandatory instead of static permissions."

Flathub makes the portal mandatory when it exists, is supported across the ecosystem and covers the use case; an exception is decided case by case.


### PORTAL-02: Prefer a portal to blanket filesystem or service access.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Using portals as an alternative to blanket filesystem access, wherever possible."


### PORTAL-03: Use the portal APIs also when the app runs unsandboxed.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/reasons-to-use-portals.html, "App developers are encouraged to use portal APIs even for unsandboxed apps."

One desktop-agnostic code path for every environment.


### PORTAL-04: Capture the screen through the ScreenCast portal on Wayland; there is no other way.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/reasons-to-use-portals.html, "some desktop features are primarily - and sometimes exclusively - available through portals."


## Toolkits that use portals

### PORTAL-05: Use the toolkit's portal-aware API instead of calling the host directly.

- Scope: `flatpak`; stack: `gtk`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/portals.html, "GTK will transparently use portals for some functionality when it detects that it is being used inside a Flatpak sandbox."

GTK: `GtkPrintOperation`, `g_app_info_launch_default_for_uri()`, `gtk_application_inhibit()`, `g_application_send_notification()`.


### PORTAL-06: Open files in GTK with `GtkFileChooserNative`.

- Scope: `flatpak`; stack: `gtk`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/portals.html, "Use GtkFileChooserNative (or GtkFileChooserButton) to open files."


### PORTAL-07: Use `QFileDialog` and keep the native dialog in Qt.

- Scope: `flatpak`; stack: `qt`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/portals.html, "Avoid using QFileDialog::DontUseNativeDialog."


### PORTAL-08: Open URLs and send mail in Qt with `QDesktopServices::openUrl` or `KIO::OpenUrlJob`; show notifications with `KNotification::notify()`.

- Scope: `flatpak`; stack: `qt`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/portals.html, "Use QDesktopServices::openUrl(const QUrl &url) or KIO::OpenUrlJob to"


### PORTAL-09: Do not ask for `--talk-name=org.freedesktop.Notifications` in an Electron app; libnotify uses the portal.

- Scope: `flatpak`; stack: `electron`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/electron.html, "--talk-name=org.freedesktop.Notifications is not required anymore."

Needs libnotify 0.8.0 or newer; `org.electronjs.Electron2.BaseApp` ships it since `branch/23.08`.


## Files

### PORTAL-10: Ask for user-chosen files with the FileChooser portal, not `--filesystem`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.FileChooser.html, "The FileChooser portal allows sandboxed applications to ask the user for access to files outside the sandbox."

The choice of the user is the grant; the app gets that file and nothing else. Same for saving (`SaveFile`) and folders.


### PORTAL-11: Expect document-portal paths for files the portal hands out; never assume the host path.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/documents-and-fuse.html, "Inside the Flatpak sandbox, files for which the app has permission to access are available at /run/flatpak/doc."
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Documents.html, "the view inside the sandbox is restricted to just those files that the application is allowed to access."

Keep the path or the file the portal returned; do not rebuild the host path from it, and open a sibling file only if the portal granted it.


### PORTAL-12: Let the user pick a whole folder through the chooser instead of granting a directory.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/portals.html, "it can also open directories."

GTK file chooser (`xdg-desktop-portal-gtk` 1.7.1 or newer) and Qt `QFileDialog` (5.18.90 or newer) both do.


### PORTAL-13: Move files between apps with the FileTransfer portal (drag and drop, copy and paste).

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.FileTransfer.html, "operates as a middle-man between apps when transferring files via drag-and-drop or copy-paste"

Toolkits use the `application/vnd.portal.filetransfer` mimetype.


### PORTAL-14: Send files to the trash with the Trash portal.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Trash.html, "This simple interface lets sandboxed applications send files to the trashcan."


## Open and launch

### PORTAL-15: Open links and files in other apps with the OpenURI portal, not a host command.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.OpenURI.html, "open URIs (e.g. a http: link to the applications homepage) under the control of the user."

Do not ask for `org.freedesktop.Flatpak` to run `xdg-open` (see DBUS-03).


### PORTAL-16: Compose mail with the Email portal.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Email.html, "This simple portal lets sandboxed applications request to send an email"


### PORTAL-17: Install launchers (web apps, shortcuts) with the DynamicLauncher portal, not by writing `.desktop` files.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.DynamicLauncher.html, "allows sandboxed (or unsandboxed) applications to install launchers (.desktop files)"


### PORTAL-18: Set the wallpaper with the Wallpaper portal.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Wallpaper.html, "This simple interface lets sandboxed applications set the user's desktop background picture."


## Notifications, background and printing

### PORTAL-19: Show notifications through the Notification portal.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Notification.html, "This simple interface lets sandboxed applications send and withdraw notifications."

Ask for no `--talk-name=org.freedesktop.Notifications`.


### PORTAL-20: Ask to run in the background or to autostart with the Background portal, not `~/.config/autostart` or systemd units.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Background.html, "lets sandboxed applications request that the application is allowed to run in the background or started automatically when the user logs in."

The matching static permission to avoid is `~/.config/systemd` (FS-09).


### PORTAL-21: Treat a status icon as an extra, never the only way to reach a feature or a status.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/desktop-integration.html, "to ensure compatibility, it is recommended to use status icons only in a supplementary manner"

Many distributions show no tray.


### PORTAL-22: For a StatusNotifier tray icon ask only for `--talk-name=org.kde.StatusNotifierWatcher`; do not own `org.kde.*`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/desktop-integration.html, "--talk-name=org.kde.StatusNotifierWatcher permission to register an item."
- Source: https://docs.flatpak.org/en/latest/desktop-integration.html, "Current versions of Electron, Chromium, KNotifications, and libappindicator are known to work without ownership permissions."

`--own-name=org.kde.*` is needed only by Electron older than 23.3.0.


### PORTAL-23: Block sleep, idle or logout with the Inhibit portal.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Inhibit.html, "lets sandboxed applications inhibit the user session from ending, suspending, idling or getting switched away."


### PORTAL-24: Print through the Print portal, normally via the toolkit (`GtkPrintOperation`, Qt print dialogs).

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Print.html, "It is expected that high-level toolkit APIs such as GtkPrintOperation will hide most of this complexity."

Raw CUPS access (`--socket=cups`) is the fallback for apps with their own print pipeline.


## Devices, capture and input

### PORTAL-25: Open cameras through the Camera portal, not `--device=all`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Camera.html, "The camera portal enables applications to access camera devices, such as web cams."

The portal hands out a PipeWire remote; the app reads frames from it.


### PORTAL-26: Prefer the specialised portal (Camera, Screenshot, ...) over the USB portal for a device type that has one.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Usb.html, "Applications should prefer specialized portals for specific device types, such as the Camera portal for cameras."


### PORTAL-27: Declare the USB devices the app supports with `--usb=` queries (and `--nousb=` to hide some) instead of `--device=usb`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "Enumerable devices are specified with a query passed with --usb= while hidden devices are specified with a query passed with --nousb=."

Queries compose with `+`: `--usb=vnd:1234+dev:3456`, `--usb=cls:06:*`. Needs Flatpak 1.15.11 or newer; for a long list use `--usb-list` or `--usb-list-file`. See DEV-02.


### PORTAL-28: Acquire each USB device through the USB portal; `--usb=` only makes it enumerable.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "This permission only allows to enumerate devices. To open them, permission must be requested from the portal."
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Usb.html, "This method may prompt a dialog for the user to allow or deny the app from accessing specific devices."

`EnumerateDevices` or `CreateSession` (monitoring), then `AcquireDevices` and `FinishAcquireDevices`; wrap the returned fd with `libusb_wrap_sys_device()` or `hid_libusb_wrap_sys_device()`.


### PORTAL-29: Capture the screen through a ScreenCast session: `CreateSession`, `SelectSources`, `Start`, `OpenPipeWireRemote`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.ScreenCast.html, "The Screen cast portal allows to create screen cast sessions."

`SelectSources` is called once per session; read the streams from the PipeWire remote.


### PORTAL-30: Keep the ScreenCast restore token and use it for the next session; each token is single use.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.ScreenCast.html, "Restore tokens are single-use: each new session must use the token from the previous one."

Set `persist_mode`; the user then does not re-select sources every time.


### PORTAL-31: Take a screenshot with the Screenshot portal.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Screenshot.html, "This simple portal lets sandboxed applications request a screenshot."


### PORTAL-32: Drive input and the clipboard of a remote session through RemoteDesktop; Clipboard extends that session and has none of its own.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.RemoteDesktop.html, "The Remote desktop portal allows to create remote desktop sessions."
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Clipboard.html, "This portal does not create its own sessions."


### PORTAL-33: Capture pointer and keyboard input with the InputCapture portal.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.InputCapture.html, "The InputCapture portal allows capturing input events from connected physical or logical devices."


### PORTAL-34: Register global shortcuts with the GlobalShortcuts portal; they belong to a session of the app.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.GlobalShortcuts.html, "All global shortcuts are bound to a session, and all sessions are bound to the application that created them."

They fire whatever the focus.


### PORTAL-35: Ask the Location portal for the position instead of reaching a host location service.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Location.html, "This simple interface lets sandboxed applications query basic information about the location."


### PORTAL-36: Start GameMode through the GameMode portal.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.GameMode.html, "Interface for accessing GameMode from within the sandbox."

It maps PIDs when the sandbox has its own PID namespace.


### PORTAL-37: Ask for realtime threads through the Realtime portal, not `--system-talk-name=org.freedesktop.RealtimeKit1`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Realtime.html, "Interface for setting a thread to realtime from within the sandbox."


### PORTAL-38: Read the user's name and avatar from the Account portal.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Account.html, "lets sandboxed applications query basic information about the user, like their name and avatar photo."


## Secrets and settings

### PORTAL-39: Store a secret with the Secret portal (a per-app master secret) instead of talking to `org.freedesktop.secrets`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Secret.html, "The Secret portal allows sandboxed applications to retrieve a per-application secret."

Use it as the key that encrypts the app's own confidential data. See DBUS-06.


### PORTAL-40: Read the appearance (colour scheme, accent colour, contrast, reduced motion) from the Settings portal, and treat unknown values as no preference.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/desktop-integration.html, "Appearance settings, such as the Freedesktop color-scheme preference, are also exposed similarly via the respective Settings portal."
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Settings.html, "Unknown values should be treated as 0 (no preference)."

Listen to the change signal; do not read dconf.


### PORTAL-41: Do not use the Settings portal as general settings storage.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Settings.html, "It is not for general purpose settings."

The app's own settings go in its XDG config dir (GSettings with the default backend works).


### PORTAL-42: Do not ask for dconf access; migrate old values with `--metadata=X-DConf=migrate-path=/org/example/foo/`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/sandbox-permissions.html, "you do not need direct DConf access in most cases."

The path must resemble the app ID. See PERM-01.


## System monitors

### PORTAL-43: Read network status through the toolkit (`GNetworkMonitor`), which uses the NetworkMonitor portal.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.NetworkMonitor.html, "Applications are expected to use this interface indirectly, via a library API such as the GLib GNetworkMonitor interface."

No permission beyond `--share=network` for the connection itself.


### PORTAL-44: Resolve proxies through the toolkit (`GProxyResolver`), which uses the ProxyResolver portal.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.ProxyResolver.html, "via a library API such as the GLib GProxyResolver interface."


### PORTAL-45: React to low memory and power profile through `GMemoryMonitor` and `GPowerProfileMonitor`.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.MemoryMonitor.html, "via a library API such as the GLib GMemoryMonitor interface."
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.PowerProfileMonitor.html, "via a library API such as the GLib GPowerProfileMonitor interface."


## Window identifiers, requests and sessions

### PORTAL-46: Pass the parent window to every portal call that shows a dialog.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/window-identifiers.html, "These dialogs should generally be placed on top of the application window that triggered them."

`x11:<XID>` (hex) under X11, `wayland:<HANDLE>` from `xdg_foreign` under Wayland. Toolkits do this for you.


### PORTAL-47: Pass an empty parent window string when no handle is available, rather than omitting or inventing one.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/window-identifiers.html, "if you don't have a suitable handle, just pass an empty string for"


### PORTAL-48: Wait for the `Response` signal of a Request; do not block on the method reply.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/requests.html, "Therefore portal APIs don't just use async method calls (which time out after at most 25 seconds), but instead return results via a Response signal on"

The dialog may stay open for minutes.


### PORTAL-49: Subscribe to `Response` before the call, using a unique `handle_token`, and check the returned handle.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Request.html, "The token that the caller provides should be unique and not guessable."
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Request.html, "This change was made to let applications subscribe to the Response signal before making the initial portal call, thereby avoiding a race condition."

Libraries (GDBus wrappers, `ashpd`, `libportal`) already do this.


### PORTAL-50: Close a Session when done, and handle the service closing it.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/sessions.html, "Sessions can be ended from the application side by calling the Close() method on the session."

The service may emit `Closed` first.


### PORTAL-51: Treat a denied or cancelled request as a normal answer and degrade gracefully.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Usb.html, "This method may prompt a dialog for the user to allow or deny the app from accessing specific devices."
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/security-model.html, "errors deny access rather than grant it"

Disable the feature, show why and how to grant it again (Settings or `flatpak permission-set`); do not retry in a loop or fall back to a wider permission.


### PORTAL-52: Check the portal's `version` property before calling a newer method, and handle a missing interface.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/requests.html, "every portal has at least one version property that specifies the maximum version supported by xdg-desktop-portal."
- Source: https://flatpak.github.io/xdg-desktop-portal/docs/api-reference.html, "Applications should gracefully handle interface or method no longer being available"

Use `has-usb-portal` in `--device-if` to fall back on the permission only where the portal is absent.


### PORTAL-53: Do not assume a portal backend is installed; a feature may be missing on a desktop without it.

- Scope: `flatpak`; stack: `any`
- Level: `should`
- Check: `review`
- Source: https://docs.flatpak.org/en/latest/desktop-integration.html, "the proper portal backends need to be installed for this to work."
