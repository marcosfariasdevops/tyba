# Needs and the least permission

"My app needs to do X: what is the least permission that does it?" Find the need, take the first column of the answer (a portal needs no `finish-args` at all), and fall back to the narrowest permission only when no portal covers it. The Rules column points at the rules in `permissions.md` and `portals.md`.

| Need | Use (portal or narrowest permission) | Avoid | Rules |
| --- | --- | --- | --- |
| Open or save a file the user picks | FileChooser portal (the toolkit's native dialog); no permission | `--filesystem=home`, `host` | `PORTAL-10`, `PORTAL-06`, `PORTAL-07`, `FS-02` |
| Read a whole folder the user picks | FileChooser portal in folder mode; no permission | `--filesystem=home` | `PORTAL-12`, `PORTAL-11`, `FS-02` |
| Move files between apps (drag and drop, paste) | FileTransfer portal, through the toolkit | `--filesystem` for the other app's files | `PORTAL-13` |
| Always read or write Downloads, Music, Pictures, Videos, Documents | `--filesystem=xdg-download` (or `xdg-music`, `xdg-pictures`, `xdg-videos`, `xdg-documents`), `:ro` if only read | `home`, `host` | `FS-02` |
| Keep own config, cache and data | The XDG dirs (`$XDG_CONFIG_HOME`, `$XDG_CACHE_HOME`, `$XDG_DATA_HOME`), which live in `~/.var/app/<app-id>`; no permission | `xdg-config`, `xdg-data`, `~/.config` | `FS-02`, `FS-07` |
| App hardcodes `~/.foo` | `--persist=.foo` (kept inside `~/.var/app`, not shared with the host) | `--filesystem=~/.foo`, `home` | `FS-15` |
| Open a URL, or a file in another app | OpenURI portal (`g_app_info_launch_default_for_uri`, `QDesktopServices::openUrl`) | `org.freedesktop.Flatpak`, `xdg-open` through the host | `PORTAL-15`, `PORTAL-08`, `DBUS-03` |
| Send an email | Email portal | Talking to a mail client's D-Bus name | `PORTAL-16` |
| Show notifications | Notification portal (`g_application_send_notification`, `KNotification`, libnotify 0.8+) | `--talk-name=org.freedesktop.Notifications` | `PORTAL-19`, `PORTAL-09` |
| Run in the background or start at login | Background portal | `~/.config/autostart`, `~/.config/systemd` | `PORTAL-20`, `FS-09` |
| Tray icon (StatusNotifierItem) | `--talk-name=org.kde.StatusNotifierWatcher`; never the only way to reach a feature | `--own-name=org.kde.*`, `--talk-name=org.kde.*` | `PORTAL-21`, `PORTAL-22`, `DBUS-04` |
| Media player controls (MPRIS) | Nothing: `org.mpris.MediaPlayer2.<app-id>` is owned by default | `--own-name=org.mpris.MediaPlayer2.*` | `DBUS-02` |
| Install a launcher or web app | DynamicLauncher portal | Writing `.desktop` files to the host | `PORTAL-17` |
| Camera | Camera portal (PipeWire) | `--device=all` | `PORTAL-25`, `DEV-01` |
| Microphone and sound | `--socket=pulseaudio` (it covers capture, playback, MIDI) | `--device=all` for `/dev/snd` | `DEV-01` |
| Capture the screen or a window | ScreenCast portal (PipeWire stream) | X11 grabs, `--socket=x11` for that alone | `PORTAL-29`, `PORTAL-30`, `PORTAL-04` |
| Take a screenshot | Screenshot portal | Screen grabs through the compositor's D-Bus names | `PORTAL-31`, `DBUS-11` |
| Remote control (input injection, clipboard) | RemoteDesktop portal (Clipboard extends its session) | `--device=all`, `/dev/uinput` | `PORTAL-32`, `PORTAL-33` |
| Global shortcuts | GlobalShortcuts portal | `--talk-name` to the shell or compositor | `PORTAL-34`, `DBUS-11` |
| Inhibit sleep, idle or logout | Inhibit portal (`gtk_application_inhibit`) | `--talk-name=org.gnome.SessionManager`, `org.freedesktop.ScreenSaver` | `PORTAL-23`, `PORTAL-05` |
| Print | Print portal (`GtkPrintOperation`, Qt dialogs); `--socket=cups` only for a custom print pipeline | `--filesystem` to spool files | `PORTAL-24` |
| Store passwords and tokens | Secret portal as the key for the app's own data; libsecret inside the sandbox | `--talk-name=org.freedesktop.Secrets` (wrong case), a plain-text file | `PORTAL-39`, `DBUS-06` |
| Read dark mode, accent colour or contrast | Settings portal (`org.freedesktop.appearance`) | Reading dconf (`--filesystem=xdg-run/dconf`, `~/.config/dconf`) | `PORTAL-40`, `PORTAL-41`, `PORTAL-53` |
| Migrate old GSettings values | `--metadata=X-DConf=migrate-path=/org/example/foo/` | `--filesystem=xdg-run/dconf` | `PORTAL-42`, `PERM-01` |
| Network access | `--share=network` | Nothing narrower exists; omit it if the app works offline | `PORTAL-43` |
| Network status, proxy | NetworkMonitor and ProxyResolver portals through GIO; no permission | Reading `NetworkManager` over D-Bus | `PORTAL-43`, `PORTAL-44` |
| Location | Location portal | Talking to GeoClue directly | `PORTAL-35` |
| User name and avatar | Account portal | Reading `AccountsService` | `PORTAL-38` |
| Game controllers and joysticks | `--device=input` with `--device-if=all:!has-input-device` as fallback for older Flatpak | `--device=all` | `DEV-02`, `DEV-01` |
| One specific USB device | USB portal with `--usb=vnd:XXXX+dev:YYYY`; acquire each device through the portal | `--device=usb`, `--device=all` | `PORTAL-26`, `PORTAL-27`, `PORTAL-28`, `DEV-02` |
| GPU (OpenGL, Vulkan) | `--device=dri` | `--device=all` | `DEV-01` |
| A device with no portal (webcam, CD or DVD drive) | `--device=all` as last resort, with a `why:` comment | Anything wider, `--filesystem=/dev` | `DEV-01` |
| Removable drives | `--filesystem=/run/media` (and `/media`, `/mnt`) whole, `:ro` if only read | A device subpath such as `/run/media/user/DISK` | `FS-05`, `FS-02` |
| Run a host command | Avoid; an IDE or Flatpak client may use `--talk-name=org.freedesktop.Flatpak` with a stated reason | Using it for `xdg-open` or `notify-send` | `DBUS-03`, `PORTAL-15` |
| Talk to a host session D-Bus service | The exact `--talk-name=<name>` found with `flatpak run --log-session-bus` | `--socket=session-bus`, `org.freedesktop.*`, `org.gnome.*` | `SOCK-05`, `DBUS-04` |
| Talk to a system D-Bus service | The exact `--system-talk-name=<name>` | `--socket=system-bus`, `--system-own-name` | `SOCK-05`, `DBUS-08`, `DBUS-10` |
| SSH agent or GPG agent | `--socket=ssh-auth` or `--socket=gpg-agent`, only for a Git, SSH, mail or GPG front end | `--filesystem=~/.ssh`, `~/.gnupg` | `FS-02` |
| Browse network shares, trash, MTP (gvfs) | `--talk-name=org.gtk.vfs.*` plus `--filesystem=xdg-run/gvfsd` (GTK) or `xdg-run/gvfs` | `--talk-name=org.gtk.vfs` | `DBUS-07` |
| Show windows | `--socket=wayland` plus `--socket=fallback-x11` plus `--share=ipc` | `--socket=x11` for a Wayland app, both `x11` and `fallback-x11` | `SOCK-02`, `SOCK-03`, `SOCK-04`, `SOCK-01` |
| Send a file to the trash | Trash portal | `--filesystem=~/.local/share/Trash` | `PORTAL-14` |

Find what an app actually needs by running it and watching what it asks for. `flatpak run --log-session-bus <app-id>` and `flatpak run --log-system-bus <app-id>` print every D-Bus call the sandbox makes or is refused, which gives the exact names for `--talk-name` and `--system-talk-name`. During a build, `flatpak-builder --run <build-dir> <manifest> <command>` runs the app in the build sandbox. Start from no permissions and add them one by one, or take a wide set away with `flatpak override --user --nofilesystem=home` (and so on) to see what breaks; `flatpak override --user --reset <app-id>` undoes it. `flatpak run --command=sh <app-id>` opens a shell inside the same sandbox to look at the paths, devices and variables the app sees.
