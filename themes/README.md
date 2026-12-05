# Launcher themes

| [Ambient Glass](ambient-glass/) | [Japanese Forest](japanese-forest/) | [Starlight Dock](starlight-dock/) |
| :---: | :---: | :---: |
| [![Ambient Glass home screen](ambient-glass/screenshot.png)](ambient-glass/screenshot.png) | [![Japanese Forest home screen at morning, evening and night](japanese-forest/screenshot.png)](japanese-forest/screenshot.png) | [![Starlight Dock home screen](starlight-dock/screenshot.png)](starlight-dock/screenshot.png) |

In **Launcher Settings → Appearance → Themes**, installed and downloadable themes share one list. Downloading a theme does not apply it; confirm separately to switch. Installed themes work offline. The built-in theme and existing ADB theme directory stay available.

The catalog is fetched only when opened. It reads `themes/index.json` from the upstream `wickeddefend/just-tv-launcher` **main** branch.

## Publish a theme

1. Create a folder with a lowercase slug (ASCII letters, digits, hyphens or underscores; start with a letter or digit). For example:

   ```text
   themes/my-theme/
     config.json
     wallpapers/
       morning.jpg
       captions.txt
     screenshot.png
     README.md
   ```

2. Add the configuration and either one `wallpaper.jpg` or a `wallpapers/` collection (JPG, JPEG, PNG or WebP images, plus optional `captions.txt`). Keep any licences or credits in the theme README. The screenshot and README are not part of the installed theme.
3. Compute each installable file's lowercase SHA-256, e.g. `shasum -a 256 themes/my-theme/config.json`. Add a catalog entry with its display name, folder slug, optional preview path, and the explicit file list:

   ```json
   {
     "name": "My Theme",
     "slug": "my-theme",
     "preview": "my-theme/screenshot.png",
     "files": [
       { "path": "config.json", "sha256": "<64 lowercase hexadecimal characters>" },
       { "path": "wallpapers/morning.jpg", "sha256": "<64 lowercase hexadecimal characters>" }
     ]
   }
   ```

Every theme needs `config.json`. A preview must be PNG, at most 3 MiB and 4096 × 2304. Catalog assets are not packaged into the APK.
