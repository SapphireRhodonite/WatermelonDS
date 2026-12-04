# WatermelonDS

<p align="center">
  <img src=".github/images/readme/readme-header.png" width="900" alt="WatermelonDS — Nintendo DS and DSi on Android" />
</p>

A controller-first Nintendo DS and DSi emulator for Android focused on faithful emulation, with a Vulkan renderer, local multiplayer, and layouts for foldables and dual-screen handhelds. Built on [melonDS](https://melonds.kuribo64.net/) and [melonDS Android](https://github.com/rafaelvcaetano/melonDS-android).

<p align="center">
  <a href="https://github.com/SapphireRhodonite/WatermelonDS/releases/latest"><img src=".github/images/readme/github-download-apk.png" width="147" alt="Download APK on GitHub" /></a>
  <a href="https://play.google.com/apps/testing/me.magnum.melondualds.playstore"><img src=".github/images/readme/play.png" width="147" alt="Play beta" /></a>
  <a href="#install-and-update"><img src=".github/images/readme/obtainium-official.png" width="147" alt="Get it on Obtainium" /></a>
  <a href="https://github.com/SapphireRhodonite/WatermelonDS/issues/new/choose"><img src=".github/images/readme/report.png" width="147" alt="Report a bug" /></a>
</p>

[Install and update](#install-and-update) · [Quick start](#quick-start) · [Release notes](https://github.com/SapphireRhodonite/WatermelonDS/releases) · [Build from source](#building)

<p align="center">
  <img src=".github/images/readme/library.jpg" width="255" alt="WatermelonDS game library showing Mario Kart DS and Phantom Hourglass" />
  <img src=".github/images/readme/mario-kart-ds.jpg" width="255" alt="Mario Kart DS title menu and touch controls in WatermelonDS" />
</p>

## Install and update

| Channel | How to get it |
| --- | --- |
| **GitHub APK** | Open the [latest stable release](https://github.com/SapphireRhodonite/WatermelonDS/releases/latest) and download the APK from **Assets**, not the source archive. |
| **Obtainium** | Install [Obtainium](https://github.com/ImranR98/Obtainium), choose **Add App**, and paste `https://github.com/SapphireRhodonite/WatermelonDS`. Use the GitHub APK and leave pre-releases off for stable updates. |
| **Google Play** | [Request access to the closed beta group](https://groups.google.com/g/sapphire-lair-play-beta/about), then [join the WatermelonDS test](https://play.google.com/apps/testing/me.magnum.melondualds.playstore) from the same Google account. |

GitHub and Google Play use different app IDs. Both can be installed, but Android treats them as separate apps, with separate settings and app-private storage. Back up your saves before switching channels. Only the GitHub build supports custom Vulkan drivers; the Play build uses the system driver.

## Quick start

1. Open the app and add the folder that contains your own DS games. No games are included.
2. Open a game. Use the pause menu to change the layout or adjust **Dual Screen Presets** on a compatible device.
3. For local play, start from **Multiplayer** in the library and host or join a room before using the game's own local multiplayer menu. Cross-play with [SeedlessDS](https://github.com/SapphireRhodonite/SeedlessDS) is available for compatible games; it does not mean all games or editions can play together.

### Which emulator should I use?

Both emulators are controller-first. Choose **WatermelonDS** for high-fidelity Nintendo DS emulation, especially with its Vulkan renderer. Choose [SeedlessDS](https://github.com/SapphireRhodonite/SeedlessDS) if you prefer better performance on lower-powered Android handhelds and are comfortable trading some emulation accuracy for speed.

## What WatermelonDS adds
Everything from the upstream Android port, plus:

### Local multiplayer
* Local DS multiplayer over Wi-Fi Direct, including Download Play, PictoChat, and cross-play with SeedlessDS.

### RetroAchievements
*  Achievements, leaderboards and Hardcore mode, with a shared card style for the in-game popups
*  Your profile and score are shown on load and in the settings screen
*  **Offline play**: unlocks earned without a connection are stored and submitted later. Two providers are available
   the one built into WatermelonDS, or [RAOfflineProxy](https://github.com/SapphireRhodonite) if you prefer to run it
   yourself. Note that RAOfflineProxy does not support Hardcore mode
*  Achievements can be disabled without logging out, and sessions start even for games that have no achievement set

### Renderers
*  Software, OpenGL, Vulkan and compute renderers, with internal resolution scaling
*  Vulkan includes a fast presentation profile and internal resolution scaling
*  **RetroArch shader presets** on every renderer, through [librashader](https://github.com/SnowflakePowered/librashader)
*  Adrenotools driver support on the `gitHub` flavor, for custom Adreno drivers

### External displays
*  Play on a second screen (TV, dock, devices such as the Odin 2), with the touch screen still usable on the handheld
*  Per-ROM external screen and layout settings, screen rotation, backgrounds, video filtering and aspect ratio control
*  Achievements are shown on the external display while you browse your ROM list

### Library and layouts
*  DSiWare titles in the ROM list, box art on the "continue" shelf, and custom ROM names
*  Layout editor with screen transparency, aspect ratio options and separate centering controls
*  Settings backup and restore (requires a restart to apply), with internal and external layouts backed up separately
*  Alternate input bindings and a hold-to-fast-forward button

The core is based on melonDS and incorporates changes from upstream.

## Missing Features
*  DSi SD card support
*  Customizable button skins

## Performance and compatibility

Performance varies by device, renderer, game and internal resolution. Start at native resolution when troubleshooting. On 32-bit devices, a lack of JIT support can limit performance.

## Integration with third-party frontends
It's possible to launch WatermelonDS from third party frontends. For that, you will need to have the ROMs you want to
launch already scanned by WatermelonDS. Then, you can configure your third-party frontend with the following
configuration:

| Build | Package name | Launch action |
|---|---|---|
| GitHub stable | `me.magnum.melondualds` | `me.magnum.melondualds.LAUNCH_ROM` |
| Google Play | `me.magnum.melondualds.playstore` | `me.magnum.melondualds.playstore.LAUNCH_ROM` |

*  Activity name: `me.magnum.melonds.ui.emulator.EmulatorActivity`
*  Parameters (choose one):
    * Intent data (preferred) - a URI of the NDS ROM (ZIP and 7z files are supported). Ensure [read permission is granted](https://developer.android.com/reference/android/content/Intent#FLAG_GRANT_READ_URI_PERMISSION)
    * `uri` (deprecated) - a string with the [SAF](https://developer.android.com/guide/topics/providers/create-document-provider) URI of the NDS ROM (ZIP and 7z files are supported)
    * `PATH` (deprecated) - a string with the absolute path to the NDS ROM (ZIP and 7z files are supported)


### Daijishō player setup

Use the arguments for the version you installed. Select that player manually if Detect does not list it, and first check that the game opens from the WatermelonDS library.

**GitHub**

```text
-a me.magnum.melondualds.LAUNCH_ROM
-n me.magnum.melondualds/me.magnum.melonds.ui.emulator.EmulatorActivity
-e uri {file.uri}
```

**Google Play**

```text
-a me.magnum.melondualds.playstore.LAUNCH_ROM
-n me.magnum.melondualds.playstore/me.magnum.melonds.ui.emulator.EmulatorActivity
-e uri {file.uri}
```

### Info regarding save files
When launching ROMs from third-party frontends, if WatermelonDS hasn't scanned that particular ROM previously, it won't
be able to create the save file next to the ROM file if the option "Save next to ROM file" is enabled in the settings or
the save file directory is not set. Instead, WatermelonDS will create a save file in
`Android/data/<package>/files/saves`

## Reporting issues

[Report a bug or suggest a feature](https://github.com/SapphireRhodonite/WatermelonDS/issues/new/choose). For a bug, include the exact app build, device model, Android version, steps, and what you expected versus what happened. Add a redacted log or screenshot when it helps. Do not upload game files, BIOS or firmware.

For setup and usage questions, use [Discussions](https://github.com/SapphireRhodonite/WatermelonDS/discussions).

Development updates and community posts are on [Sapphire Rhodonite’s Patreon](https://www.patreon.com/SapphireRhodonite).

## Building
To build the project you will need the Android SDK, NDK, CMake, a JDK 21 toolchain and a Rust toolchain
(`cargo` and `rustup`), which is used to build librashader for each ABI.

### Build steps
1.  Clone the project, including submodules with:
    
    `git clone --recurse-submodules https://github.com/SapphireRhodonite/WatermelonDS.git`
2.  Install the Android SDK, NDK (`30.0.16248370`) and CMake (3.22.1). Use the pinned Oboe 1.11.0 submodule; no local Oboe patch is needed.
3.  Install Rust with [rustup](https://rustup.rs/). If Android Studio does not inherit your shell `PATH`, set the
    `CARGO` and `RUSTUP` environment variables to the executable paths
4.  Build with:
    1.  Unix: `./gradlew :app:assembleGitHubProdDebug`
    2.  Windows: `gradlew.bat :app:assembleGitHubProdDebug`
5.  The generated APK can be found at `app/build/outputs/apk/gitHubProd/debug`

There are two flavor dimensions, so build tasks combine both: `gitHub` or `playStore` (the former enables adrenotools)
and `prod` or `nightly`. For example, `:app:assembleGitHubNightlyDebug` or `:app:assembleGitHubProdRelease`.

If you want to create a release build, you will need to modify your `local.properties` file to include the following fields:  
*  `MELONDS_KEYSTORE=<path_to_your_keystore>`
*  `MELONDS_KEYSTORE_PASSWORD=<keystore_password>`
*  `MELONDS_KEY_ALIAS=<name_of_your_key_alias>`
*  `MELONDS_KEY_PASSWORD=<key_alias_password>`

## Credits
*  [melonDS](https://github.com/melonDS-emu/melonDS) by Arisotura and contributors — the emulator core
*  [melonDS Android](https://github.com/rafaelvcaetano/melonDS-android) by rafaelvcaetano
*  [librashader](https://github.com/SnowflakePowered/librashader) — RetroArch shader preset support
*  [rcheevos](https://github.com/RetroAchievements/rcheevos) — RetroAchievements support
