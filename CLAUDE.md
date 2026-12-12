# CLAUDE.md

Guidance for Claude Code when working in this repository. See README.md for what the app does.

## Commands

- **JDK:** Java 17 isn't installed by default; install it with `brew install openjdk@17`. Then run `export JAVA_HOME=/opt/homebrew/opt/openjdk@17` before Gradle.
- **Build:** `./gradlew --no-daemon -q assembleDebug` or `assembleRelease`. Release builds are signed via the untracked `keystore.properties`.
- **There are no unit tests.** Verify on a device: install, press keys with `adb shell input keyevent KEYCODE_…`, and take screenshots.
- **Emulator:** none is installed (it was removed after development). To recreate one, use the `system-images;android-34;android-tv;arm64-v8a` image with the `tv_1080p` device. Its network is Ethernet, not Wi-Fi.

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

## Current TV state (keep it this way)

- **Launcher:** v1.0 (versionCode 3) is installed as the default HOME. It's a **release-signed** build: the key is untracked, and a backup exists outside the repo. Updates must use the same key (`assembleRelease`). A debug build can't install over it without uninstalling first, which resets favorites.
- **ADB is OFF by default:** `adb_enabled=0`, and `persist.adb.tcp.port` is cleared, so network ADB doesn't come back after a restart.
  - **Why it matters:** this firmware is a `userdebug` build with `ro.adb.secure=0`. Open ADB means anyone on the Wi-Fi gets a shell without a prompt, plus root through `adb root`.
  - **Workflow:** ask the user to turn on **USB debugging** in Developer options. That alone opens port 5555. Do the work, then switch it off yourself and verify:
    ```bash
    adb shell settings put global adb_enabled 0
    nc -z <tv-ip> 5555    # must fail
    ```
- **Safe Mode at boot is blocked:** `settings put global safe_boot_disallowed 1`. A faulty panel key reports Volume-down held at boot, and Safe Mode hides every user-installed app, including this launcher. Don't remove this setting.
- **Casting receivers are disabled** to close their network ports. Don't re-enable them unless the user asks:

  | App | Package | Ports it opened |
  |---|---|---|
  | EShareServer | `com.ecloud.eshare.server` | 8000, 8121, 25123, 56789 (runs as uid 1000) |
  | iMirror | `com.ecloud.eairplay` | 7100, 51010–53000 range |
  | Wi-Fi Display Sink | `com.mediatek.androidbox` | Miracast |
  | EDLNA | `com.ecloud.emedia` | 1026 |

  To re-enable one: `pm enable <pkg>`, or Settings → Apps → *app* → Enable. With all four disabled, the TV listens on no TCP ports apart from ADB while it's on.
  - **Effect on the launcher:** EShare stays in the saved favorites but is hidden while disabled, because disabled apps have no launcher activity.
- **Unknown sources:** `install_non_market_apps=0`, and no app holds `REQUEST_INSTALL_PACKAGES`. `adb install` isn't affected.
- **Known remaining risk (user's choice):**
  - Chrome is v78 (2019) and left as is. Updating it needs a Google sign-in in Play Store, and there's no account on the TV.
  - The system WebView is AOSP `com.android.webview` v66 and **can't be updated**, because the firmware only allows that provider.
  - The security patch level is 2021-01-05, and no firmware update exists.

## Device workflow (Toptech TV)

- **Connect:** after the user turns on USB debugging, run `adb connect <tv-ip>:5555`. ADB has no authorization prompt on this firmware. Always turn ADB off again afterwards (see above).
- **Port audit:** read `/proc/net/tcp` and `/proc/net/tcp6`, take the state `0A` rows and map each listener's uid to a package with `pm list packages -U`. `netstat` here doesn't show owners.
- **Disabled apps:** `pm disable-user --user 0 <pkg>` works from the shell, even for system apps.
- **Screenshots:** the vendor `screencap` prints a log line before the PNG. Strip everything before `\x89PNG` when saving `adb exec-out screencap -p`. Take two captures a few seconds apart, because the first is often a stale frame.
- **HDMI video** is drawn on a hardware layer, so screenshots of it come out black.
- **Signatures:** release and debug builds use different signing keys, so uninstall before switching between them. This resets favorites.
- **Input switching:** `Intent("com.toptech.tv.action.HDMI2").setClassName("com.toptech.tvmenu", "com.toptech.tvmenu.MainActivity")`.
- **Sideloaded apps "do not exist"?** Check `ro.sys.safemode` first. Safe Mode hides all user apps. See "Safe Mode at boot is blocked" above.

## Never commit

`keystore.properties`, `signing/`, `local.properties`, `build/` and `.gradle/`. All are in `.gitignore`. Check `git diff --cached --name-only` before committing.
