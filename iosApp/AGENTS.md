# iosApp

Rules for work on the iOS shell; the root `AGENTS.md` still applies.

- A prototype (#1625): `settings.gradle.kts` includes the module only with `-Pios`, so the gate, Spotless and detekt never see it; only the Konsist rules in `:architecture` read its Kotlin. The shared modules' iOS code is in their `iosMain` and `skiaMain`.
- `src/iosMain` holds the entry point (`MainViewController`), the platform module (`IosModule.kt`) and what iOS binds for the player, downloads and secrets. What iOS cannot do yet is bound to an adapter that refuses it with a named error, never to one that pretends. `KeychainVault.kt` keeps only the vault key in the Keychain; the settings store seals each secret under it.
- `player/` is the player ([player.md](../docs/player.md#ios)): `LibMpv` is the one caller of libmpv and `VideoScreen` the one user of OpenGL ES, on its queue. The rules (what is refused, mpv's options, the proxy of each load) are common code in `sharedLogic` `player/mpv`, where JVM tests reach them. No connection of mpv may go out except through the proxy of its load.
- `PlayerProof.kt` and `ExtensionProof.kt` run in the simulator job in place of the app, by a launch argument that `TybaApp.swift` reads only in a debug build for the simulator; each checks again that the binary is a debug one. `scripts/ios` reads the lines they print.
- The simulator's app is signed ad hoc with `Tyba/Simulator.entitlements`, since the Keychain refuses an app with no access group (-34018); the `.ipa` stays unsigned and takes its group from the profile it is signed with. No Keychain query may name a group.
- Kotlin compiles on Linux (`tyba-gradle -Pios :iosApp:compileKotlinIosArm64`). Linking, Xcode and the simulator run only on macOS, in `.github/workflows/ios.yml`.
- `Tyba.xcodeproj` is written by hand, with no generator to install: a new Swift file needs its `PBXFileReference`, `PBXBuildFile`, group and `Sources` entries. Its first build phase fetches libmpv into `build/libmpv` (`scripts/ios/libmpv.sh`; `Tyba/libmpv.xcconfig` links them, so a library added to the script goes there too), and the second links `TybaKit` and copies the Compose resources through Gradle, so it needs the JDK in `JAVA_HOME`.
- The deployment target is iOS 17: NSURLSession takes a proxy that never fails over (`proxyConfigurations`) only from there, and the loopback proxy that filters an extension's addresses rests on it ([network.md](../docs/network.md)).
- `Tyba/Info.plist` says beside each key why it is there. A new App Transport Security exception needs its reason written there.
