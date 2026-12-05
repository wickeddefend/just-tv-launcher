# Launcher settings

Implementation and acceptance brief for the native Android TV settings UI. Existing behavior below is the baseline; the new visual treatment, adaptive preview and device checks are acceptance targets, not claims that they already work.

## Navigation

Launcher Settings is one Activity with five persistent category buttons across the top. The category name appears only in the top navigation. Activating a category swaps its panel in place; it does not push a second settings screen. Moving focus across the buttons does not activate them. A control may open a picker, a confirmation dialog, or Android system settings when needed.

| Panel | Controls and expected behavior |
| --- | --- |
| **Home screen** | Set dock columns, app rows below the dock, and dock opacity with compact segmented choices alongside their labels; stack the label above its choices if space or font scale demands it. Edit app order and Wi-Fi/Input button styles where available. Changes affect actual Home, not just the settings preview. Use the existing config and choices, including the theme defaults. |
| **Appearance** | Choose a theme through the existing library, choose a wallpaper, and configure display mode (including its optional quick-menu shortcut), animations and advanced effects. The main preview shows the actual active wallpaper, not a generated render or hardcoded mock. Show up to three real, labeled wallpaper samples when the theme defines them. Samples and card artwork are non-interactive; the wallpaper picker remains the only control for selecting a wallpaper. |
| **Clock and screensaver** | Clock format: follow system, 12-hour or 24-hour. Open the Android screensaver picker to select the launcher’s clock; fall back to TV settings when the firmware lacks a direct picker. Allow Now Playing on clock screens to be toggled independently of Home. |
| **AirPlay** | The first row enables AirPlay globally. Off stops the receiver, hides its Home button and hides the rest of the tab without resetting receiver preferences. Receiver name, PIN and playback behavior are in the tab; technical controls expand on demand. D-pad focus never opens an editor: press OK on a field, then confirm or cancel the edit. Home tap opens an active cast; holding OK toggles receiver power while keeping the Home button available. |
| **Startup and system** | Show startup app selection only when available; offer Home as the default/no-app choice. Provide actions to set the default Home app and open TV settings, with an honest unsupported state when firmware lacks the relevant intent. Label reset **Reset appearance and startup choice**: restore the settings inherited from the current theme and clear the chosen startup app. Keep the active theme, AirPlay and screensaver preferences. Describe the reset scope beside the action; retain the existing immediate reset behavior. |

## Themes page

- The Theme card opens a dedicated page: one list on the left and a rounded preview on the right, with the preview stacked on narrower displays. Installed themes remain available offline; the catalog appears below them when it loads.
- Directional focus changes the preview only. OK on **Download** installs without applying; OK on an installed theme asks before applying. Holding OK opens a removal menu on installed themes; the current and default themes cannot be removed.
- The catalog uses screenshots from the repository. When an installed theme has no saved screenshot, show its wallpaper and label that fallback. Back returns to Appearance; a confirmed change refreshes the settings preview and is picked up by Home.

## Look, focus and performance

- Bold, deliberately maximalist violet sci-fi style: layered panels, bright neon accents, strong typography, and a wallpaper illustration clipped to the rounded Theme card in all focus states. Reserve the highest contrast for focus and critical controls; default surfaces remain legible across wallpapers. Use native views, lightweight gradients and reusable assets, not a WebView or real-time background blur.
- Use native toggle rows for on/off choices and consistent minimum heights for standard rows; the illustrated Theme card can be taller.
- Make selected category/choice and remote focus distinct, concurrently visible states. D-pad reaches every available control in predictable order, skips hidden/disabled controls, and scrolls the focused control into view. Center activates it. Moving up from the top of a panel reaches the category row; moving down from that row reaches the active panel. Back dismisses a picker/dialog first, returning focus to its opener, then exits Launcher Settings without walking category history.
- Provide accessible names and state for controls and categories, including icon-only controls; don't communicate state by color alone. Decorative illustrations aren't focusable or announced. Check readable labels, enlarged text, safe margins and no clipping or overlap at TV viewing distance.
- Use measured available width in dp, not raw pixels. Appearance can switch from preview + settings in two columns to one on tall/narrow layouts; do not make other panels reflow into a separate responsive redesign. Verify 720p, 1080p and 4K in representative densities plus a narrow/tall viewport, with long/localized text. At narrow widths, place the preview below the controls. Test remote scrolling without moving focus into the preview.
- Animate a small deformation mesh on top of a static aurora backdrop. Respect the launcher animation setting and system motion preferences; avoid persistent background loops and stop visual work when the Activity isn’t visible. Decorative flourishes should not drive layout or delay D-pad input. Limit preview decode size and reuse assets; no repeated full-resolution wallpaper decoding on focus changes.

## Sign-off

- Existing features to preserve: native TV Home, installed-theme switching, Android DreamService clock, receiver lifecycle, and existing preference storage. Persist edits across returning Home, relaunch and reboot where applicable; prove the new preview and actual Home match after changing theme, wallpaper or grid.
- Emulator/layout checks: visit all five panels without Activity stacking, check D-pad/Back and focus restore, test the three TV sizes and narrow mode, verify long strings, animation-off behavior and reset scope.
- Real MiTV sign-off: use the actual remote and compare navigation/preview responsiveness; verify default Home and system settings routes, startup behavior after reboot, screensaver selection and exit, and AirPlay advertisement/playback before and after toggling. Emulator and build results alone do not verify firmware behavior or performance.
