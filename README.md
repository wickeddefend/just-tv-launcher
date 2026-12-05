# Just TV Launcher

An Android TV home screen with an AirPlay receiver in the same APK. It combines CleanYourTV's remote-friendly launcher with an Android AirPlay receiver: music stays on Home with a Now Playing card, while video and mirroring open in a separate fullscreen player.

| Home in Night mode | AirPlay clock screensaver |
| :---: | :---: |
| ![Android TV Home with a dark night-sky wallpaper and app tiles](docs/screenshots/home.jpg) | ![Black screensaver with a large clock, AirPlay status and a centred Now Playing card](docs/screenshots/screensaver.jpg) |

Screenshots from a Xiaomi MiTV-MSSP1. Home wallpaper: [Neal Herbert / U.S. National Park Service](https://npgallery.nps.gov/AssetDetail/2ef91b9f-ad6d-4c60-9a57-d2386724aeb7).

## Launcher features

- **AirPlay:** Connect from the same local network. Music stays on Home with Now Playing; video and mirroring open fullscreen. Press the toolbar icon to open a live cast, or hold OK to toggle the receiver. The AirPlay tab in Launcher Settings has the receiver name, playback behavior and advanced options. Disabling AirPlay there hides the Home button and the other AirPlay settings.
- **Clock screensaver:** Select **CleanYourTV · AirPlay Clock** in Android TV's screensaver settings. It shows the clock and AirPlay status; Now Playing can be hidden without changing Home.
- **Display and toolbar:** Cinema is the default. Night rotates four offline wallpapers; the display-mode shortcut is optional. Physical backlight control is available on the supported Xiaomi model with the optional permission. Wi-Fi and Inputs labels can be shown, hidden, or inherited from the theme.
## Themes

Open **Launcher Settings → Appearance → Themes** to preview and download themes. Applying a theme requires confirmation. Installed themes work offline. See the [theme catalog and contribution guide](themes/README.md).

## Build and try

Use JDK 17 or newer, Git, an Android SDK with platform 37, NDK `27.0.12077973` and CMake (verified with `3.22.1`). The native build also needs `make`, `patch` and Perl. Set `ANDROID_HOME` to your SDK location.

```sh
git clone --recurse-submodules https://github.com/wickeddefend/just-tv-launcher.git
cd just-tv-launcher
./gradlew :home:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The current debug build targets 32-bit ARM (`armeabi-v7a`), requires Android 8 (API 26) or newer, and was tested on a Xiaomi MiTV-MSSP1 running Android TV 9. On other CPU architectures, choose the applicable ABI in `app/build.gradle.kts` before building. To try the launcher without replacing your existing Home, open it first, then choose it as the default Home from your TV's settings if desired. Neither a release keystore nor the optional brightness permission is required for a debug build.

## Credits and licensing

- [Gathin and CleanYourTV contributors](https://github.com/Gathin23/cleanyourtv) built the original launcher and Ambient Glass theme. The launcher source was imported at [`f63a1eb`](https://github.com/Gathin23/cleanyourtv/commit/f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b). Its original [MIT notice](home/LICENSE) is retained.
- [billsweg's Android TV AirPlay Receiver](https://github.com/billsweg/android-tv-airplay-receiver/tree/v0.0.36-tv) provides the TV receiver, based on [jqssun's Android AirPlay Server](https://github.com/jqssun/android-airplay-server) and [UxPlay](https://github.com/FDH2/UxPlay). The receiver was imported at [`2ee311d`](https://github.com/billsweg/android-tv-airplay-receiver/commit/2ee311d1a343e62153ca4c603dcc37207753a8eb).
- The combined app and this fork's integration changes are distributed under **GPL-3.0-only**, retaining the receiver's GPL v3 licensing. See [LICENSE](LICENSE) and [third-party notices](THIRD_PARTY_NOTICES.md) for the separately licensed code, fonts, icons and photos.

Not affiliated with Apple or the upstream projects. AirPlay and the other marks visible in screenshots belong to their respective owners.

## Downloads and releases

[GitHub Releases](https://github.com/wickeddefend/just-tv-launcher/releases) publishes signed prerelease APKs for ARMv7, ARM64 and x86_64 with checksums and corresponding source. Older downloads marked debug were signed with a different key. Back up your settings and reinstall once when switching from a debug build; subsequent signed builds can be installed as updates.

PRs and pushes to `main` run tests and produce a debug artifact without using the release key. To publish, push a `v*` tag pointing to a commit on `main` after CI is green. The tagged build produces an unsigned release APK; a separate job signs it and verifies its certificate before publication. Repository Actions secrets `ANDROID_KEYSTORE_BASE64` and `ANDROID_KEYSTORE_PASSWORD` hold the Base64 PKCS#12 keystore and its password (alias `just-tv-launcher`). Keep a secure backup and restrict who can push release tags.
