# TV Launcher

A minimal home screen for Android TV, built with Jetpack Compose. It targets low-end Android 9+ TVs: it was made for a Toptech/MediaTek `mt5862` smart TV with about 0.9 GB of RAM and a 1280×720 screen.

![TV Launcher home screen: hero text on the left, Favorites carousel with the focused card enlarged, and the dock with app glyphs, HDMI 2, Settings and All apps](docs/screenshot.png)

*Running on the TV it was built for (1280×720).*

## Download

**Latest release: [v1.0](https://github.com/uthmana/tv-launcher/releases/tag/v1.0)**. Download [`tv-launcher-1.0.apk`](https://github.com/uthmana/tv-launcher/releases/download/v1.0/tv-launcher-1.0.apk). It's 0.9 MB, needs Android 6.0+ on an Android TV, and is signed and minified.

The release notes include install steps and the TV security checklist. To check that a download is genuine, compare it with these values:

| | SHA-256 |
|---|---|
| APK | `5e1d7d4e1d7042bc80b5db5a5d22e93fd17b1d1ae287801940473a0bfd99e257` |
| Signing certificate | `b0c8a144f0a7b756aafec87f1285618719550741d588ad33c0c8e5a928aa64eb` |

```bash
shasum -a 256 tv-launcher-1.0.apk                      # must match the APK value
apksigner verify --print-certs tv-launcher-1.0.apk     # "certificate SHA-256 digest" must match
```

Every release is signed with the same key, so updates install over the previous version and keep your favorites.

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
2. Install the APK, either the [downloaded release](#download) or your own build:
   ```bash
   adb connect <tv-ip>:5555
   adb install -r tv-launcher-1.0.apk      # or: app/build/outputs/apk/release/app-release.apk
   adb shell cmd package set-home-activity dev.local.tvlauncher/.MainActivity
   ```
   You can also skip ADB: copy the APK to the TV, open it with a file manager, then press Home and choose **TV Launcher → Always**.
3. Turn debugging off again afterwards: switch off USB debugging in Developer options, or run `adb shell settings put global adb_enabled 0`. See [Securing the TV](#securing-the-tv-recommended): on these TVs, leaving ADB on is a serious risk.

A release build and a debug build are signed with different keys, so you can't install one over the other. Uninstall first; this resets favorites. The same applies to a release you build yourself with your own key: it can't update the official release.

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

## Securing the TV (recommended)

Toptech/MediaTek TVs like the one this launcher was built for ship with an Android 9 `userdebug` firmware, a January 2021 security patch and several network services open by default. The steps below were applied and verified on the target TV. Each one can be undone.

Run them over ADB, then switch ADB off last. Check what is listening first:

```bash
adb shell "cat /proc/net/tcp /proc/net/tcp6"   # state 0A rows are listening ports; map their uid with: pm list packages -U
```

| Risk | Fix | Undo |
|---|---|---|
| **Open ADB over Wi-Fi.** The firmware has `ro.adb.secure=0` (no authorization prompt) and is `userdebug`, so anyone on your network can get a root shell. Network ADB also turns itself back on after every restart. | `adb shell setprop persist.adb.tcp.port ""`, then **last of all** `adb shell settings put global adb_enabled 0` | Turn on USB debugging in Developer options |
| **Screen-mirroring receivers** accept connections from anyone on the network (about 15 open ports). | `adb shell pm disable-user --user 0 com.ecloud.eshare.server` (EShare), and the same for `com.ecloud.eairplay` (iMirror), `com.mediatek.androidbox` (Wi-Fi Display Sink) and `com.ecloud.emedia` (EDLNA) | `adb shell pm enable <package>`, or Settings → Apps → *app* → Enable |
| **Apps can install other apps** from outside the Play Store. | `adb shell settings put secure install_non_market_apps 0` | Set it back to `1` |
| **Boot-time Safe Mode** hides this launcher and every other user-installed app. Some panels report a key as held at boot. | `adb shell settings put global safe_boot_disallowed 1` | `adb shell settings delete global safe_boot_disallowed` |

With all of this applied, the target TV has **no listening TCP ports** while ADB is off. Disabling the casting apps means phones and PCs can no longer cast to the TV. EShare stays in the launcher's Favorites but is hidden until it's turned back on.

**What can't be fixed from the TV:**
- **Security patches:** the patch level (2021) only changes with a firmware update from the manufacturer.
- **Web engine:** the built-in WebView (AOSP `com.android.webview`) can't be replaced or updated, because the firmware accepts only that provider. Avoid unfamiliar websites on these TVs.
- **Chrome:** it can only be updated through Google Play, which needs a Google sign-in on the TV.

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
