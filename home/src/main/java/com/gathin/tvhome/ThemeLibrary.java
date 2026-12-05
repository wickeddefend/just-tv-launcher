package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Installed catalog themes. The ADB theme provider still owns the default theme directory. */
final class ThemeLibrary {
    private static final String TAG = "ThemeLibrary";
    private static final String PREFS = "theme_library";
    private static final String SELECTED = "selected";
    private static final String TITLE = ".title";
    private static final String PREFIX = "theme-";
    static final String PREVIEW = ".preview.jpg";
    private static final String CATALOG_ENTRY = ".catalog";
    private static final int MAX_THEMES = 12;
    private static final ExecutorService IMPORTS = Executors.newSingleThreadExecutor();

    private ThemeLibrary() {}

    static File selectedDirectory(Context context) {
        String id = choices(context).getString(SELECTED, "");
        if (!validId(id)) return null;
        File selected = new File(library(context), id);
        return new File(selected, Config.FILE_NAME).isFile() ? selected : null;
    }

    static String activeTitle(Context context) {
        File selected = selectedDirectory(context);
        return selected == null ? context.getString(R.string.settings_default_theme) : displayName(selected);
    }

    static File activeDirectory(Context context) {
        File selected = selectedDirectory(context);
        return selected != null ? selected : Config.dir(context);
    }

    static void install(Context context, ThemeCatalog.Entry entry, android.graphics.Bitmap preview,
                        java.util.function.Consumer<File> completion) {
        Context app = context.getApplicationContext();
        IMPORTS.execute(() -> {
            File result = null;
            try {
                result = catalogTheme(app, entry, preview);
            } catch (IOException | JSONException | RuntimeException e) {
                Log.w(TAG, "Could not install catalog theme", e);
            }
            File theme = result;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> completion.accept(theme));
        });
    }

    static boolean remove(Context context, File theme) {
        if (theme == null || theme.equals(selectedDirectory(context))) return false;
        try {
            Path discarded = theme.toPath().resolveSibling(".removed-" + UUID.randomUUID());
            Files.move(theme.toPath(), discarded, StandardCopyOption.ATOMIC_MOVE);
            IMPORTS.execute(() -> deleteTree(discarded.toFile()));
            return true;
        } catch (IOException e) {
            Log.w(TAG, "Could not remove local theme", e);
            return false;
        }
    }

    static String fingerprint(File theme) {
        Path metadata = theme.toPath().resolve(CATALOG_ENTRY);
        try {
            if (Files.size(metadata) == 64) {
                return new String(Files.readAllBytes(metadata), StandardCharsets.US_ASCII);
            }
        } catch (IOException ignored) {
            // An older local theme may not have catalog metadata.
        }
        return "";
    }

    private static File catalogTheme(Context context, ThemeCatalog.Entry entry, Bitmap preview) throws IOException, JSONException {
        Path directory = library(context).toPath();
        Files.createDirectories(directory);
        String key = entry.fingerprint();
        List<File> themes = installed(context);
        for (File theme : themes) {
            if (key.equals(fingerprint(theme))) return theme;
        }
        if (themes.size() >= MAX_THEMES) throw new IOException("Theme library is full");
        Path staging = Files.createTempDirectory(directory, ".import-");
        try {
            ThemeCatalog.download(entry, staging);
            String text = new String(Files.readAllBytes(staging.resolve(Config.FILE_NAME)), StandardCharsets.UTF_8);
            if (text.startsWith("\uFEFF")) text = text.substring(1);
            JSONTokener json = new JSONTokener(text);
            if (!(json.nextValue() instanceof JSONObject) || json.nextClean() != 0) {
                throw new IOException("Invalid config.json");
            }
            List<File> images = WallpaperRotation.images(staging.resolve(ThemeFiles.WALLPAPERS).toFile());
            File single = staging.resolve(Config.WALLPAPER_NAME).toFile();
            if (single.isFile()) images.add(single);
            for (File image : images) {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(image.getPath(), bounds);
                if (bounds.outWidth < 1 || bounds.outHeight < 1 || bounds.outWidth > 16384 || bounds.outHeight > 16384) {
                    throw new IOException("Invalid wallpaper dimensions");
                }
            }
            Files.write(staging.resolve(TITLE), entry.name.getBytes(StandardCharsets.UTF_8));
            Files.write(staging.resolve(CATALOG_ENTRY), key.getBytes(StandardCharsets.US_ASCII));
            if (preview != null) {
                Path screenshot = staging.resolve(PREVIEW);
                try (java.io.OutputStream target = Files.newOutputStream(screenshot)) {
                    preview.compress(Bitmap.CompressFormat.JPEG, 88, target);
                } catch (IOException | RuntimeException e) {
                    // A preview is optional; the verified theme files are what matter.
                    Log.w(TAG, "Could not save an offline preview", e);
                }
            }
            Path installed = directory.resolve(PREFIX + UUID.randomUUID());
            return Files.move(staging, installed, StandardCopyOption.ATOMIC_MOVE).toFile();
        } finally {
            deleteTree(staging.toFile());
        }
    }

    static String displayName(File theme) {
        File title = new File(theme, TITLE);
        try {
            return new String(Files.readAllBytes(title.toPath()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return theme.getName();
        }
    }

    static List<File> installed(Context context) {
        File[] entries = library(context).listFiles(file -> file.isDirectory() && validId(file.getName())
                && new File(file, Config.FILE_NAME).isFile());
        List<File> themes = entries == null ? new ArrayList<>() : new ArrayList<>(Arrays.asList(entries));
        themes.sort(Comparator.comparing(ThemeLibrary::displayName, String.CASE_INSENSITIVE_ORDER));
        return themes;
    }

    private static boolean validId(String id) {
        if (!id.startsWith(PREFIX)) return false;
        String suffix = id.substring(PREFIX.length());
        try {
            return UUID.fromString(suffix).toString().equals(suffix);
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private static File library(Context context) {
        return new File(context.getFilesDir(), "themes");
    }

    private static SharedPreferences choices(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean select(Context context, File theme) {
        if (java.util.Objects.equals(theme, selectedDirectory(context))) return false;
        SharedPreferences.Editor edit = choices(context).edit();
        if (theme == null) edit.remove(SELECTED);
        else edit.putString(SELECTED, theme.getName());
        edit.apply();
        SharedPreferences settings = context.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE);
        settings.edit().putLong(Config.SETTINGS_REVISION_KEY,
                settings.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1).apply();
        return true;
    }

    private static void deleteTree(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        if (file.exists() && !file.delete()) Log.w(TAG, "Could not clean theme staging files");
    }
}
