# 0032: A native StatusNotifierItem tray, AWT as fallback

Status: accepted, 2026-11-21.

## Context
The desktop tray icon (shown only while the window is hidden to the tray) came from Compose's `Tray`, which is `java.awt.TrayIcon`. On Linux AWT draws it through the XEmbed system tray protocol. KDE Plasma on Wayland has no XEmbed tray; `xembedsniproxy` embeds the X11 window and grabs its pixels into a StatusNotifierItem, and that grab has no real alpha, so the icon's antialiased edges come out with a white fringe however the bitmap is prepared. GNOME has no tray at all without an extension. The app runs on XWayland ([ADR 0035](0035-jdk-25-stay-on-xwayland.md)), so AWT cannot reach a Wayland-native tray either.

## Decision
- **Native item when the desktop has one.** At start the app asks the session bus whether `org.kde.StatusNotifierWatcher` has an owner. If so, hiding the window to the tray exports an `org.kde.StatusNotifierItem` (id, title "Tyba", status, an `IconPixmap` rendered from `tyba.svg` at 16, 22, 24, 32, 48 and 64 px as ARGB32 in network byte order with straight alpha, tooltip) and a `com.canonical.dbusmenu` menu with the same rows and texts as before (Open, Refresh, separator, Quit), and registers it with the watcher. A left click (`Activate`) shows the window.
- **One private connection per hidden spell.** The item registers by its connection's unique name, so it needs no well-known name and no `--own-name` in the Flatpak; showing the window closes the connection, and the watcher drops the item when the name vanishes. The connection is not dbus-java's shared one, which FileKit's portal dialogs use.
- **The first-close notice** goes to `org.freedesktop.Notifications` over that same connection.
- **Fallback.** With no watcher (or when registering fails) the AWT `Tray` stays as it was, notice included. With neither a watcher nor `SystemTray` support (GNOME without an extension), "minimize when closed" minimizes the window, as before.
- **Library: dbus-java 5.2.2** (`dbus-java-core` and `dbus-java-transport-native-unixsocket`), MIT licensed, so GPL-3-compatible. It is pure JVM: the unixsocket transport is the JDK's own `AF_UNIX` channel, no JNI or JNA. FileKit already brings this exact version for its Linux file dialogs, so it adds no new jar.
- **Flatpak** gains `--talk-name=org.kde.StatusNotifierWatcher`; `org.freedesktop.Notifications` was already allowed.

## Alternatives
- **dorkbox SystemTray.** Picks a backend per desktop (AppIndicator, GtkStatusIcon, Swing) through JNA into GTK and libappindicator. It is Apache 2.0, but it needs those native libraries at run time (not all in the Freedesktop runtime), brings its own update and logging stack, and on KDE still ends in an SNI item, which we can talk to directly with less.
- **Keep AWT and fix the bitmap.** Tried first (straight ARGB bitmap, issue #53): the fringe comes from xembedsniproxy's grab, not from the image, so no bitmap fixes it.
- **gdbus subprocesses** (as the upload notifications use): fine for one-shot calls, but an SNI item must answer calls (properties, menu layout, clicks) for as long as it shows, which needs an exported object on a live connection.

## Consequences
On KDE (and other SNI hosts: Xfce with its plugin, Cinnamon, GNOME with the AppIndicator extension) the icon is crisp at the panel's own size and the menu is the desktop's native one. The menu is static: changing the app language while the window is hidden updates it at the next hide. The AWT path stays and needs to keep working for desktops with only XEmbed.
