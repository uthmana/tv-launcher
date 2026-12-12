# CLAUDE.md

Guidance for Claude Code when working in this repository. See README.md for what the app does.

## Commands

- **JDK:** run `export JAVA_HOME=/opt/homebrew/opt/openjdk@17` before Gradle. The system has no default Java.
- **Build:** `./gradlew --no-daemon -q assembleDebug` or `assembleRelease`. Release builds are signed via the untracked `keystore.properties`.
- **There are no unit tests.** Verify on a device: install, press keys with `adb shell input keyevent KEYCODE_…`, and take screenshots.
- **Emulator:** AVD `tv_launcher_test` (Android TV 14, arm64). Its network is Ethernet, not Wi-Fi.

## Target device constraints

- **Hardware:** Android 9 (API 28), ~0.9 GB RAM (`ro.config.low_ram=true`), 1280×720 at 240 dpi, 32-bit ARM. Keep the launcher light:
  - no image-loading libraries
  - no animated backgrounds
  - no polling while in the background; gate loops with `repeatOnLifecycle(STARTED)`
  - no work on every `onResume`
- `minSdk 23`, `targetSdk 34`. The TV ignores the target SDK, and the Android 14 emulator's Play Protect blocks old targets.
- **Dependencies:** only Compose `ui` and `foundation` plus `activity-compose`. Don't add `tv-material`, `material3` or icon packs without good reason. Glyphs are drawn with `Canvas`.

## Behaviour rules (from real bugs; don't regress)

- **Never act on a KeyUp without this item's matching KeyDown.** Otherwise the OK that opened All apps also "clicks" the first grid item. See `KeyPress` and `tvKey()` in LauncherScreen.kt.
- **This TV's remote reports an OK tap as held for about one second.** Pin/unpin is therefore Menu, or an OK hold of at least 2 s (`PinHoldMillis`). Never bring back Compose's default ~500 ms long-press.
- **Back on the home screen must be consumed** (`BackHandler(enabled = true)`). A HOME activity must never finish.
- **Home arrives as `onNewIntent`** (`singleTask`). It closes All apps and refocuses the first favorite through `homeTick`.
- **The app list reloads only on `PACKAGE_*` broadcasts** (`appsTick`) or after a failed launch. Ignore `PACKAGE_REMOVED` with `EXTRA_REPLACING`, so an app update doesn't drop a favorite.
- **Dock:** filter `DockExcludedPackages` (and the app a source replaces) **before** taking `DockSlots`.
- **Favorites carousel:** uses a start-aligned `BringIntoViewSpec`, so cards are never cut in half. Keep the row at a fixed height so the focus grow animation doesn't shift the layout.

## Device workflow (Toptech TV)

- **Connect:** `adb connect <tv-ip>:5555`. ADB has no authorization prompt on this firmware. Remind the user to turn network debugging off afterwards.
- **Screenshots:** the vendor `screencap` prints a log line before the PNG. Strip everything before `\x89PNG` when saving `adb exec-out screencap -p`. Take two captures a few seconds apart, because the first is often a stale frame.
- **HDMI video** is drawn on a hardware layer, so screenshots of it come out black.
- **Signatures:** release and debug builds use different signing keys, so uninstall before switching between them. This resets favorites.
- **Input switching:** `Intent("com.toptech.tv.action.HDMI2").setClassName("com.toptech.tvmenu", "com.toptech.tvmenu.MainActivity")`.
- **Sideloaded apps "do not exist"?** Check `ro.sys.safemode` first. Safe Mode hides all user apps. It's prevented with `settings put global safe_boot_disallowed 1`, which is already applied on the user's TV.

## Never commit

`keystore.properties`, `signing/`, `local.properties`, `build/` and `.gradle/`. All are in `.gitignore`. Check `git diff --cached --name-only` before committing.
