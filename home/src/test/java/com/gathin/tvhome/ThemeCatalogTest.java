package com.gathin.tvhome;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

public final class ThemeCatalogTest {
    private static final String CHECKSUM = "0".repeat(64);

    @Test public void acceptsExistingThemeFilesAndDeterminesLimits() throws IOException {
        ThemeCatalog.Entry entry = entry(null, config(),
                new ThemeCatalog.Asset("wallpaper.jpg", CHECKSUM),
                new ThemeCatalog.Asset("wallpapers/01.jpg", CHECKSUM),
                new ThemeCatalog.Asset("wallpapers/captions.txt", CHECKSUM));
        assertEquals(4, entry.files.size());
        assertEquals(64 * 1024, entry.files.get(0).byteLimit);
        assertEquals(10 * 1024 * 1024, entry.files.get(1).byteLimit);
        assertEquals(256 * 1024, entry.files.get(3).byteLimit);
    }

    @Test public void rejectsPathsOutsideExistingThemeFileAllowlist() {
        for (String path : new String[] { "../config.json", "/config.json", "wallpapers/../x.jpg",
                "https://example.com/image.jpg", "wallpapers/image.jpg?raw=true", "wallpapers/x.jpg#main",
                "wallpapers/%2e%2e.jpg", "wallpapers\\image.jpg", "wallpapers/sub/image.jpg",
                "wallpapers/.hidden.jpg", "theme_revision", "screenshot.png", "README.md", "foreign.zip" }) {
            assertThrows(IOException.class, () -> new ThemeCatalog.Asset(path, CHECKSUM));
        }
    }

    @Test public void rejectsInvalidMetadata() throws IOException {
        assertThrows(IOException.class, () -> new ThemeCatalog.Asset("config.json", "f".repeat(63)));
        assertThrows(IOException.class, () -> new ThemeCatalog.Asset("config.json", "F".repeat(64)));
        List<ThemeCatalog.Asset> files = List.of(config());
        assertThrows(IOException.class, () -> new ThemeCatalog.Entry("", "forest", null, files));
        assertThrows(IOException.class, () -> new ThemeCatalog.Entry("Forest\u202e", "forest", null, files));
        assertThrows(IOException.class, () -> new ThemeCatalog.Entry("Forest", "other/forest", null, files));
    }

    @Test public void requiresConfigAndRejectsDuplicateAssetPathsAndExcessWallpapers() throws IOException {
        assertThrows(IOException.class, () -> entry(null, new ThemeCatalog.Asset("wallpaper.jpg", CHECKSUM)));
        assertThrows(IOException.class, () -> entry(null, config(), config()));
        assertThrows(IOException.class, () -> entry(null, config(),
                new ThemeCatalog.Asset("wallpapers/a.jpg", CHECKSUM),
                new ThemeCatalog.Asset("wallpapers/A.jpg", CHECKSUM)));
        List<ThemeCatalog.Asset> files = new ArrayList<>();
        files.add(config());
        for (int i = 0; i < 101; i++) files.add(new ThemeCatalog.Asset("wallpapers/w" + i + ".jpg", CHECKSUM));
        assertThrows(IOException.class, () -> new ThemeCatalog.Entry("Forest", "forest", null, files));
    }

    @Test public void previewIsOptionalAndRestrictedToSameThemeScreenshot() throws IOException {
        assertNull(entry(null, config()).preview);
        assertEquals("forest/screenshot.png", entry("forest/screenshot.png", config()).preview);
        for (String invalid : new String[] { "../screenshot.png", "https://example.com/screenshot.png",
                "forest/screenshot.webp", "forest/screenshot.png?raw=true", "other/screenshot.png",
                "forest/other.png", "forest/screenshot.png#x", "screenshot.png" }) {
            assertThrows(IOException.class, () -> entry(invalid, config()));
        }
    }

    @Test public void cacheFingerprintIsIndependentOfManifestOrderButNotAssetContent() throws IOException {
        ThemeCatalog.Asset image = new ThemeCatalog.Asset("wallpapers/01.png", CHECKSUM);
        String fingerprint = entry(null, config(), image).fingerprint();
        assertEquals(fingerprint, entry("forest/screenshot.png", image, config()).fingerprint());
        assertNotEquals(fingerprint, entry(null, config(),
                new ThemeCatalog.Asset("wallpapers/01.png", "a".repeat(64))).fingerprint());
    }

    @Test public void byteLimitAppliesWhenNoContentLengthIsKnown() throws IOException {
        byte[] source = { 1, 2, 3 };
        ByteArrayOutputStream destination = new ByteArrayOutputStream();
        assertEquals(3, ThemeCatalog.copyBounded(new ByteArrayInputStream(source), destination, 3));
        assertArrayEquals(source, destination.toByteArray());
        assertThrows(IOException.class, () ->
                ThemeCatalog.copyBounded(new ByteArrayInputStream(source), destination, 2));
    }

    private static ThemeCatalog.Entry entry(String preview, ThemeCatalog.Asset... assets) throws IOException {
        return new ThemeCatalog.Entry("Forest", "forest", preview, List.of(assets));
    }

    private static ThemeCatalog.Asset config() throws IOException {
        return new ThemeCatalog.Asset("config.json", CHECKSUM);
    }
}
