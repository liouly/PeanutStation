# PeanutStation

[简体中文](README.md) · **English** · [Projects and licenses](THIRD_PARTY.md) · [GPL-3.0-or-later](LICENSE)

PeanutStation is a game launcher for Android handhelds and tablets. Browse games, view details and start playing with a controller or touchscreen. Set it as your Android home app to launch pinned apps alongside your library.

This fork builds directly on [Peanuts Native 0.2.3](https://github.com/igawa6/peanuts-native/tree/075173975b2d06fda1cf72c465c8d3d70d5a3538). It retains upstream history, game import, NUP management, on-device translation, the Vulkan runtime and save handling. Peanuts Native descends from [Banana Native](https://git.eden-emu.dev/moceure/BananaNative) and [nxnative](https://github.com/seedds/nxnative). The companion runtime and package format come from [Eden Duo](https://github.com/igawa6/eden-duo).

## Theme previews

Choose a theme in Settings → App → Theme. Both screenshots show Chrome selected on the same Odin3 Portal. Select either image to view it at 1920 × 1080.

| NS · Basic White | PS5 |
| :---: | :---: |
| [![Square app tiles with a teal selection border in NS Basic White](peanuts-docs/screenshots/ns-white.png)](peanuts-docs/screenshots/ns-white.png) | [![PS5 media page with a particle background and app actions](peanuts-docs/screenshots/ps5.png)](peanuts-docs/screenshots/ps5.png) |

## Latest changes

### [PeanutStation v0.2.3](https://github.com/liouly/PeanutStation/releases/tag/v0.2.3)

- Updated to Peanuts Native 0.2.3. Check for signed `.pnk` updates in Settings → App → Build kits, or import a file. Some updates require a game rebuild or a newer app.
- Expanded Simplified Chinese coverage across the in-game menu, session reports, save timeline, controllers, touch controls, build kits and feedback. The scrolling game menu follows the selected theme.
- Fixed a return to the system launcher after resuming a game and choosing Stop the game. Games started in PeanutStation now return to the app.
- Kept Jianguoyun WebDAV cloud saves, default launcher mode and picture-in-picture. Picture-in-picture requires PeanutStation as the default Home app and Android's picture-in-picture permission.

### Earlier versions

- **0.2.2.4 adds experimental custom resolutions for The Legend of Zelda: Breath of the Wild.** Open Game settings → Graphics → Output resolution, match the window or enter a custom width and height, then stop and restart the game. Choose the inherited display settings to revert.
- Game version 1.9.0 adjusts the camera, scene and composite width while preserving handheld and docked base heights, dynamic resolution and the selected render scale. Includes fixes for loading, maps, quick selection and save slots. Version 1.6.0 only adjusts the camera and output. See [coverage and measurements](games/01007EF00011E000/README.md#render-scale).
- In 0.2.2.3, the descriptions, accessibility labels and second-screen hints for Import again, Import pack and Build anyway under More ways now follow the app language.
- PeanutStation 0.2.2.2 improves Chinese and English dialogs for imports, saves, builds and drivers. File names, paths and driver names stay intact. Tests check for untranslated dialog literals and mismatched format arguments.
- PeanutStation now includes the complete [TitleDB](https://github.com/blawar/titledb) Hong Kong Chinese and US English catalogs. The library matches names and details offline on first use and when you add games. Banners and screenshots need a connection on first load.
- The game and quick menus follow the NS or PS5 theme. Toggle sound effects in the menu settings. PS5 sounds require local audio files.
- Device controls adjust game window brightness and media volume. Restore system brightness or open Android settings for Wi-Fi, Bluetooth, battery saver, display and sound.
- With PeanutStation set as the default home app, press Home during play on the primary display to return home. The game requests picture-in-picture when the device supports it and permission is granted. Check access in the launcher mode settings.
- The right swipe area no longer takes controller focus or shows a translucent highlight. Swipe inward from the right edge to open the quick menu.
- The new launcher icon pairs red and blue grips with a dark green background. Round and monochrome Android icons are included.

## Changes in this fork

| Feature | Behavior |
| --- | --- |
| Language | Simplified Chinese by default, with English and system language options. The interface language is independent of the game language. |
| Game metadata | Matches by Title ID. Chinese prefers Hong Kong data (`HK.zh`) with ICU conversion to Simplified Chinese when available. Other languages prefer US English (`US.en`). Missing titles fall back to the other catalog. Use Settings → Library → Sync game info to update the preferred region or import a local catalog. |
| PS5-inspired home | Selected artwork fades in over a looping particle background. Particles pause during play and resume on return. Music and sound effects have separate controls. |
| NS-inspired home | Light and dark layouts, square covers, separate sound effects and a Joy-Con-style launch screen. A longer shader preparation step reveals the game banner when available. |
| Details and input | View available banners, descriptions, screenshots, publisher and play time. Tap the action prompts or press B on the controller to close details. |
| Android home | Switch between Games and Apps and pin installed apps. Request or leave the default Home role in Settings through Android's system chooser. |
| External displays | With independent output, an opt-in setting dims the internal app window and covers it in black. Disconnecting restores the window. Mirroring cannot blank only one display. Tested with simulated secondary output on OPD2511. Physical HDMI remains unverified. |

## Build and install

The application ID `nxnative.android.peanutstation` allows installation alongside Peanuts Native. Each app has its own private storage. Saves and translated caches do not migrate automatically. Supply your own legally obtained games and required runtime files.

On macOS, install JDK 17 or a compatible version, Android SDK 36, NDK 28.2.13676358, CMake, Ninja, Rust, Python 3.12 and .NET 10 SDK. Set `JAVA_HOME`, `ANDROID_HOME` and `ANDROID_NDK_HOME`. Run from the repository root for a local native build.

```sh
WORK="$(mktemp -d)"
rustup target add aarch64-linux-android
python3 scripts/tables.py get
zsh packer/android/build.sh "$WORK/packer"
sh engine/peanuts/pack_worker/build.sh "$WORK/packer/stage" "$WORK/packer/py/prefix/include/python3.14"
cd app
./gradlew -PnxApp=peanuts -PnxAppId=peanutstation -PnxLabel=PeanutStation \
  -PnxVersion=0.2.3 -PnxGenericHost=true -PnxPackEngine=native \
  -PnxKits=bundled -PnxPackStage="$WORK/packer/stage" assembleRelease
```

The `native` engine includes the translator. Use `fake` only for UI tests. Upstream signed release mode (`-PnxRelease=true`) also requires private signing configuration and matching `PN_PREWARM_SEEDS`. See [Gradle settings](app/build.gradle), [Android testing](peanuts-docs/development/android/TESTING.md) and [optional audio](app/src/themes/README.md).

The eight upstream [GitHub Actions workflows](.github/workflow-templates) are preserved as inactive templates in this fork.

## Credits and licensing

PeanutStation continues under **GPL-3.0-or-later**. When sharing a modified APK, provide its complete corresponding source, build scripts and notices as required by the GPL. Individual components retain their terms, including a noncommercial restriction on specific patch data. See [third-party notices](THIRD_PARTY.md), [NOTICE](NOTICE), [Android credits](app/NOTICE.md) and the [upstream compatibility list and contributors](README.md).

This project is independent of Nintendo and Sony. Games, artwork, trademarks and third-party recordings belong to their respective owners. The repository includes synthesized NS cues. The PS5 theme is silent without local audio.
