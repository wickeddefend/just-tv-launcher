# Third-party notices

## Code

- CleanYourTV launcher, copyright 2026 Gathin and contributors: [original MIT text](home/LICENSE) and [upstream source](https://github.com/Gathin23/cleanyourtv/tree/f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b).
- Android TV AirPlay Receiver by billsweg, based on jqssun's Android AirPlay Server: [upstream GPL v3 text](LICENSE). Integration and other fork changes are marked in the Git history.
- UxPlay, libplist, FFmpeg and openssl-cmake sources are pinned in [.gitmodules](.gitmodules) and the Git submodule entries. Their own notices are in [UxPlay](https://github.com/FDH2/UxPlay/blob/df67c212a433cf6dda3676dd40c097900d24e645/LICENSE), [libplist](https://github.com/libimobiledevice/libplist/tree/f41b1ea67045e0c09339974d83e389972d84f166), [FFmpeg](https://github.com/FFmpeg/FFmpeg/blob/38b88335f99e76ed89ff3c93f877fdefce736c13/LICENSE.md) and [openssl-cmake](https://github.com/viaduck/openssl-cmake/blob/4edd36a8dab5f85a8f92650b5bdf6e0cab13aab8/LICENSE). The build uses [OpenSSL 3.4.4](https://github.com/openssl/openssl/tree/openssl-3.4.4), under Apache-2.0. The [FFmpeg build recipe](app/src/main/cpp/cmake/BuildFFmpeg.cmake) enables the ALAC/AAC decoders without enabling its optional GPL or nonfree components. The checked-in UxPlay patches are applied during the Gradle build.
- If distributing binaries, also provide or make available the complete Corresponding Source for the actual build, including the native dependency sources, modifications and build scripts, as required by the applicable licenses.

## Fonts, icons and photos

- Outfit: [SIL Open Font License 1.1](home/FONT-LICENSE-OFL.txt).
- Microsoft Fluent Emoji illustrations: [MIT notice](home/ICONS-LICENSE-FLUENT-EMOJI.txt).
- Ambient Glass photos: [original author credits and asset terms](home/src/main/assets/ambient-glass/CREDITS.md).
- Night photos: [U.S. National Park Service credits and public-domain source pages](home/src/main/assets/midnight-wallpaper/NIGHT-PHOTO-CREDITS.md).
- The GPL applies to the combined program, not to third-party assets independently licensed under the terms above, nor to the third-party trademarks and app artwork incidentally shown in screenshots.
