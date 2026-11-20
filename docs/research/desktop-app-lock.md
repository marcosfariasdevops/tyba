# Desktop app lock (issue #16)

Question: Android has BiometricPrompt. What can the JVM desktop app (Compose Desktop; Flatpak, portable Windows zip, macOS .app) use to lock the app behind OS authentication? Baseline assumed: an in-app PIN/password.

Date: 2026-11-19. Status: research only, no code changed. Items marked **[unverified]** could not be confirmed from the primary page during this pass.

## Recommendation

| Platform | Recommendation |
| --- | --- |
| All desktop | Ship the in-app PIN/password first. It is the only mechanism that works identically in Flatpak, the Windows zip and the macOS .app, with no new native code. |
| Windows | Optional follow-up: Windows Hello via `UserConsentVerifier`, behind a small helper process (not JNA directly). Gate it on `CheckAvailabilityAsync`; fall back to the PIN. |
| Linux (Flatpak) | PIN only. No portal exposes "verify the user" (see below); polkit and fprintd need system-bus access that Flatpak withholds by default, and widening it contradicts the sandbox goals. |
| macOS | PIN first. LocalAuthentication (`LAPolicy.deviceOwnerAuthentication`) is feasible but needs Objective-C blocks, so use a helper or defer; revisit only if there is demand. |

Threat model note: any of these only gates the UI. Library data and settings stay readable on disk by anyone with file access. If "lock" must protect data at rest, that needs encryption keyed from the PIN (or the Secret portal on Flatpak), which is a separate decision (new ADR if adopted).

## Android reference point

BiometricPrompt takes `BIOMETRIC_STRONG`, `BIOMETRIC_WEAK` and `DEVICE_CREDENTIAL` (screen-lock PIN/pattern/password) and can bind a keystore key to authentication via `CryptoObject` (source: https://developer.android.com/identity/sign-in/biometric-auth). Desktop has no equal: no common API yields "OS-verified user presence, optionally key-bound", so each OS needs its own route.

## How the repo does native today

- `desktop/build.gradle.kts`: `jvmMain` depends on `libs.jna` (version 5.19.1, `gradle/libs.versions.toml`), plus `mpv_kmp`. JVM args `-Djna.library.path=/app/lib` point JNA at the Flatpak-built libmpv.
- `desktop/src/jvmMain/kotlin/player/MpvPort.kt` already calls libc through JNA (`NativeLibrary.getInstance("c").getFunction("setlocale")`), and hides native calls behind a small internal interface (`MpvPort`) that tests replace.
- Fit: plain C-ABI calls (CredUI, libc) are cheap with JNA and match the existing style. Anything needing COM/WinRT objects with async completion handlers, or Objective-C blocks, is not a good JNA fit. A helper process behind a small `OsAuth` port (same shape as `MpvPort`) is the cleaner seam.
- Flatpak finish-args today (`packaging/flatpak/io.gitlab.marcosfariasdev.tyba.yml`): network, pulseaudio, dri, x11, ipc, two narrow filesystem grants. No D-Bus talk names. Adding any would be a visible permission change.

## Windows

### UserConsentVerifier (Windows Hello PIN, face, fingerprint)
- API: `Windows.Security.Credentials.UI.UserConsentVerifier` checks for and uses "a Microsoft Passport PIN, Windows Hello biometric, or fingerprint reader" (https://learn.microsoft.com/en-us/uwp/api/windows.security.credentials.ui.userconsentverifier). Introduced in Windows 10 (10.0.10240).
- Desktop (non-UWP) apps must not call `RequestVerificationAsync`; they pass an HWND to `IUserConsentVerifierInterop::RequestVerificationForWindowAsync` (same page). The Win32 interop page lists minimum client "Windows Build 22000" (Windows 11) and header `userconsentverifierinterop.h` (https://learn.microsoft.com/en-us/windows/win32/api/userconsentverifierinterop/nn-userconsentverifierinterop-iuserconsentverifierinterop). Behaviour of the interop interface on older Windows 10 is not stated there **[unverified]**; test before promising support.
- The result enum covers Verified, DeviceNotPresent, NotConfiguredForUser, DisabledByPolicy, RetriesExhausted, Canceled, DeviceBusy: enough to drive the fallback to the PIN.
- From the JVM: it is a WinRT class. JNA can do COM (jna-platform) but WinRT adds HSTRING, `RoGetActivationFactory`, `IAsyncOperation` and a completion-handler callback implemented in JVM code. Doable, fragile. Alternatives: a tiny native helper exe (C#/C++/WinRT) spawned with the window HWND that prints the result code; PowerShell is not recommended (WinRT async needs reflection hacks).
- Sandbox: the Windows build is a portable zip, not MSIX, so there is no sandbox constraint. The user needs a Hello PIN/biometric configured, otherwise `NotConfiguredForUser`.
- Dependencies/licensing: Windows system API, no redistributable. A helper exe adds a build target (and a .NET or C++ toolchain in CI), licensed by us.
- Fallback: in-app PIN.

### CredUIPromptForWindowsCredentials
- Win32 C API in `credui.dll`, Windows Vista+ desktop apps (https://learn.microsoft.com/en-us/windows/win32/api/wincred/nf-wincred-creduipromptforwindowscredentialsw). Plain C ABI, so natural for JNA.
- It shows the standard Windows credential dialog (password or any installed provider; a flag from Windows 10 1809 packs Hello PIN/face/fingerprint credentials into a smart-card auth buffer). It returns a credential blob and does not itself say "valid". For password credentials you unpack with `CredUnPackAuthenticationBuffer` and verify (e.g. `LogonUser`); the Hello-packed path is less documented **[unverified]**. The page says it "does not save credentials".
- Verdict: simpler binding than UserConsentVerifier, but clumsier UX, and we would handle the user's real Windows password in-process. Reasonable only if we refuse a helper exe.

## Linux

### xdg-desktop-portal
- Portal list (https://flatpak.github.io/xdg-desktop-portal/docs/): Account, Background, Camera, Clipboard, Documents, Email, File Chooser, Inhibit, Location, Notification, OpenURI, Print, Screenshot, Secret, Settings, and others, plus an experimental Credential portal. There is **no portal that asks the OS to authenticate the user** (no BiometricPrompt equivalent). The Credential portal's purpose could not be confirmed (its doc page 404ed) **[unverified]**.
- Secret portal (`org.freedesktop.portal.Secret.RetrieveSecret`): gives a sandboxed app "a per-application secret", stable while the app stays installed, delivered over a file descriptor, meant for encrypting confidential data inside the sandbox; needs the `org.freedesktop.portal.Secret` entitlement (https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Secret.html). Useful to encrypt data at rest, not to prompt the user, and it does not prove user presence.

### polkit
- The polkit D-Bus/pkcheck API checks authorization of a subject for an action, with the per-session authentication agent showing the prompt; the manual defers method details to the developer docs (https://www.freedesktop.org/software/polkit/docs/latest/polkit.8.html). It is designed for privileged actions by system services, not app locks: we would have to ship a polkit action definition into the host's `/usr/share/polkit-1/actions` (impossible from Flatpak or a portable build) or reuse an unrelated existing action.
- Sandbox: Flatpak denies "system D-Bus" by default; whole-bus access "is a security risk" (https://docs.flatpak.org/en/latest/sandbox-permissions.html). Rejected for Flatpak.
- From the JVM: needs a D-Bus client library (dbus-java; licence to be checked before adoption **[unverified]**) or shelling out to `pkcheck`.

### fprintd
- D-Bus service `net.reactivated.fprint`: `Claim`, then `VerifyStart`, with `VerifyStatus` signals (`verify-match`/`verify-no-match`); gated by polkit action `net.reactivated.fprint.device.verify` (https://fprint.freedesktop.org/fprintd-dev/Device.html). The page does not name the bus; it is the system bus in practice **[unverified from this page]**.
- Same sandbox blocker (system bus). Also only works with enrolled fingerprints and a supported reader, and has no PIN fallback of its own.
- Verdict: no for Flatpak; theoretically feasible for a non-Flatpak Linux build, which we do not ship.

### Secret Service (libsecret / GNOME Keyring / KWallet)
- The `org.freedesktop.secrets` D-Bus spec defines collections, items, sessions and prompts, with chapters on locking/unlocking and prompts (http://specifications.freedesktop.org/secret-service/latest/). Whether unlocking prompts for a password is in text the fetch omitted **[unverified]**.
- Idea: store a random app key in the keyring and treat "can unlock" as auth. Weak: keyrings are typically unlocked at login, so it proves nothing about who is at the keyboard. Not an app lock.

### Linux summary
No clean, sandbox-compatible OS-authentication API exists. PIN/password is the right and only portable answer. Using the Secret portal to derive an at-rest encryption key is an optional layer, not a lock.

## macOS (completeness)
- `LocalAuthentication`: `LAContext.evaluatePolicy(.deviceOwnerAuthentication, ...)` offers Touch ID with the login password as fallback; macOS 10.11.1+ (https://developer.apple.com/documentation/localauthentication/lapolicy/deviceownerauthentication). The page body was not retrievable (JS-rendered), so these details are **[unverified]** against the page.
- From the JVM: Objective-C only, async with a completion block. JNA can reach the Objective-C runtime (`objc_msgSend`) but blocks are painful; a small Swift/ObjC helper binary inside the .app bundle (signed and notarized with it) is cleaner. No extra licensing (system framework).
- Fallback: in-app PIN.

## Options table

| Route | Feasible from JVM | Flatpak | Extra dependency | Fallback |
| --- | --- | --- | --- | --- |
| In-app PIN/password | yes, pure Kotlin | yes | JDK PBKDF2 or a KDF library | n/a |
| Windows UserConsentVerifier | helper exe preferred; JNA hard | n/a (zip) | helper binary + toolchain | PIN |
| Windows CredUI | yes via JNA | n/a | none | PIN |
| Linux polkit | only unsandboxed | blocked (system bus) | D-Bus client | PIN |
| Linux fprintd | only unsandboxed | blocked (system bus) | D-Bus client | PIN |
| Linux Secret portal | yes (portal call) | allowed with entitlement | D-Bus client | PIN |
| macOS LocalAuthentication | helper/ObjC bridge | n/a | helper binary | PIN |

## Suggested design if pursued
- A lock state plus an `OsAuth` port (`available()`, `verify(reason)`), mirroring the `MpvPort` seam: PIN implementation first, per-OS adapters later.
- Store the PIN as a salted slow hash (PBKDF2/scrypt/Argon2id); rate-limit attempts.
- Any new Flatpak permission or bundled helper needs an ADR per `AGENTS.md`.

## Open questions
- Must the lock protect data at rest, or only the visible UI?
- Minimum supported Windows version (the interop doc says build 22000).
- Whether the experimental portal Credential API ever becomes a verification route.
