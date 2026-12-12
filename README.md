# TV Launcher

A minimal home screen for Android TV, built with Jetpack Compose. It targets low-end Android 9+ TVs: it was made for a Toptech/MediaTek `mt5862` smart TV with about 0.9 GB of RAM and a 1280×720 screen.

![TV Launcher home screen: hero text on the left, Favorites carousel with the focused card enlarged, and the dock with app glyphs, HDMI 2, Settings and All apps](docs/screenshot.png)

*Running on the TV it was built for (1280×720).*

## Features

- **Hero panel:** large title and hint for whatever is focused: an app, an input, Settings or All apps. With nothing focused it shows a time-based greeting.
- **Favorites carousel:** icon-only cards. The focused card grows with a spring animation and gets a yellow ring. The row scrolls so the focused card always sits at its left edge, so no card is ever cut in half.
- **Dock:** recent apps drawn as white glyphs, an **HDMI 2** input button, **Settings** and **All apps**.
- **Status bar:** a clock, plus a Wi-Fi indicator with signal strength. It shows a wired icon on Ethernet and an "Offline" label with no network.
- **All apps** grid, with a ★ on pinned apps.
- **Pin and unpin:** press **Menu**, or hold **OK** for 2 seconds. A normal OK press always opens the app.
- **Light on memory:** the app list reloads only when apps are installed, removed or updated. The clock and Wi-Fi indicator only refresh while the launcher is visible.

## Requirements

- JDK 17. For example: `brew install openjdk@17`
- Android SDK with platform 35 and build-tools
- A device running Android 6.0 (API 23) or later with the `android.software.leanback` feature, meaning an Android TV

## Build

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17
./gradlew assembleDebug     # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease   # app/build/outputs/apk/release/app-release.apk (signed, minified)
```

### Release signing

Release builds are signed with a key that isn't in this repository. Create `keystore.properties` in the project root:

```properties
storeFile=signing/release.jks
storePassword=...
keyAlias=tvlauncher
keyPassword=...
```

Without this file, `assembleRelease` produces an unsigned APK. `keystore.properties` and `signing/` are listed in `.gitignore`. Keep the keystore backed up: without it you can't install updates over an existing release install.

## Install on a TV

1. On the TV, enable Developer options and turn on network or USB debugging.
2. Install the APK:
   ```bash
   adb connect <tv-ip>:5555
   adb install -r app/build/outputs/apk/release/app-release.apk
   adb shell cmd package set-home-activity dev.local.tvlauncher/.MainActivity
   ```
3. Turn debugging off again afterwards.

A release build and a debug build are signed with different keys, so you can't install one over the other. Uninstall first; this resets favorites.

## Remote controls

| Key | Action |
|---|---|
| D-pad | Move focus |
| OK | Open the app, switch input, or open Settings / All apps |
| Menu, or hold OK for 2 s | Pin or unpin the focused app |
| Back | Close All apps. Does nothing on the home screen. |
| Home | Close All apps and focus the first favorite |

## Device notes (Toptech/MediaTek TVs)

- **Input switching** starts the vendor TV app with an action-only intent: `com.toptech.tv.action.HDMI2` on `com.toptech.tvmenu/.MainActivity`. Other actions: `HDMI1`, `HDMI3`, `AV1`, `AV2`, `TV`, `ATV`, `DTV`, `VGA`, `YPBPR`, `USB`. The source button is hidden on devices without that app.
- **Safe Mode** hides every user-installed app, launchers included. If a sideloaded launcher "does not exist" on the TV, check `adb shell getprop ro.sys.safemode`. A faulty panel key held at boot can trigger Safe Mode; setting `settings put global safe_boot_disallowed 1` prevents that.
- **The OK button** on this TV's remote reports an ordinary tap as held for about one second. That's why pinning needs a 2-second hold.

## Project layout

```
app/src/main/java/dev/local/tvlauncher/
  MainActivity.kt   – HOME activity; package-change receiver; Home-key handling
  LauncherScreen.kt – UI: hero, favorites carousel, dock, All apps, key handling
  Apps.kt           – loads launchable apps; icons and white dock glyphs
  Prefs.kt          – pinned favorites and recent apps (SharedPreferences)
  InputSources.kt   – HDMI/input switching via the vendor TV app
  WifiStatus.kt     – Wi-Fi / Ethernet / offline indicator
```
