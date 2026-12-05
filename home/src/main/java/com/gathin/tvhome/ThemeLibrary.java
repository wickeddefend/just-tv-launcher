package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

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

    static void show(Activity activity, Runnable onThemeChanged) {
        List<File> themes = installed(activity);
        String[] labels = new String[themes.size() + 1];
        labels[0] = activity.getString(R.string.theme_library_default);
        int selected = 0;
        File active = selectedDirectory(activity);
        for (int i = 0; i < themes.size(); i++) {
            labels[i + 1] = displayName(themes.get(i));
            if (themes.get(i).equals(active)) selected = i + 1;
        }
        AlertDialog.Builder chooser = new AlertDialog.Builder(activity)
                .setTitle(R.string.theme_library)
                .setSingleChoiceItems(labels, selected, (dialog, index) -> {
                    dialog.dismiss();
                    File theme = index == 0 ? null : themes.get(index - 1);
                    if (theme == null ? active == null : theme.equals(active)) return;
                    select(activity, theme);
                    onThemeChanged.run();
                })
                .setPositiveButton(R.string.theme_catalog_browse, (dialog, which) -> showCatalog(activity, onThemeChanged))
                .setNegativeButton(android.R.string.cancel, null);
        if (!themes.isEmpty()) {
            chooser.setNeutralButton(R.string.theme_library_remove, (dialog, which) -> removeDialog(activity, themes));
        }
        chooser.show();
    }

    private static void removeDialog(Activity activity, List<File> themes) {
        File active = selectedDirectory(activity);
        List<File> unused = new ArrayList<>(themes);
        unused.remove(active);
        if (unused.isEmpty()) {
            Toast.makeText(activity, R.string.theme_library_remove_select_other, Toast.LENGTH_LONG).show();
            return;
        }
        String[] labels = new String[unused.size()];
        for (int index = 0; index < labels.length; index++) labels[index] = displayName(unused.get(index));
        new AlertDialog.Builder(activity)
                .setTitle(R.string.theme_library_remove)
                .setItems(labels, (dialog, index) -> new AlertDialog.Builder(activity)
                        .setMessage(activity.getString(R.string.theme_library_remove_confirm, labels[index]))
                        .setPositiveButton(R.string.theme_library_remove, (confirm, which) -> {
                            File theme = unused.get(index);
                            if (theme.equals(selectedDirectory(activity))) return;
                            try {
                                // Hide it atomically; cleanup need not block the remote.
                                Path discarded = theme.toPath().resolveSibling(".removed-" + UUID.randomUUID());
                                Files.move(theme.toPath(), discarded, StandardCopyOption.ATOMIC_MOVE);
                                IMPORTS.execute(() -> deleteTree(discarded.toFile()));
                            } catch (IOException e) {
                                Log.w(TAG, "Could not remove local theme", e);
                                Toast.makeText(activity, R.string.theme_library_remove_failed, Toast.LENGTH_LONG).show();
                            }
                        })
                        .setNegativeButton(android.R.string.cancel, null)
                        .show())
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void showCatalog(Activity activity, Runnable onThemeChanged) {
        Toast.makeText(activity, R.string.theme_catalog_loading, Toast.LENGTH_SHORT).show();
        IMPORTS.execute(() -> {
            try {
                List<ThemeCatalog.Entry> entries = ThemeCatalog.fetch();
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    if (entries.isEmpty()) {
                        Toast.makeText(activity, R.string.theme_catalog_empty, Toast.LENGTH_LONG).show();
                        return;
                    }
                    String[] labels = new String[entries.size()];
                    for (int i = 0; i < labels.length; i++) labels[i] = entries.get(i).name;
                    new AlertDialog.Builder(activity)
                            .setTitle(R.string.theme_catalog_browse)
                            .setItems(labels, (dialog, index) ->
                                    showPreview(activity, entries.get(index), onThemeChanged))
                            .setNegativeButton(android.R.string.cancel, null)
                            .show();
                });
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "Could not load theme catalog", e);
                showFailure(activity, R.string.theme_catalog_unavailable);
            }
        });
    }

    private static void showPreview(Activity activity, ThemeCatalog.Entry entry, Runnable onThemeChanged) {
        android.util.DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(metrics.density * 24);
        content.setPadding(padding, padding, padding, padding / 2);
        TextView status = new TextView(activity);
        status.setText(entry.preview == null ? R.string.theme_catalog_preview_unavailable
                : R.string.theme_catalog_preview_loading);
        content.addView(status);
        ImageView picture = new ImageView(activity);
        picture.setContentDescription(activity.getString(R.string.theme_catalog_preview_description, entry.name));
        picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
        picture.setVisibility(View.GONE);
        int height = Math.round(Math.min(metrics.heightPixels * 0.46f, metrics.density * 300));
        content.addView(picture, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, height));
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(entry.name)
                .setView(content)
                .setPositiveButton(R.string.theme_catalog_install,
                        (whichDialog, which) -> downloadTheme(activity, entry, onThemeChanged))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
        if (entry.preview == null) return;
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        dialog.setOnDismissListener(ignored -> picture.setImageDrawable(null));
        IMPORTS.execute(() -> {
            Bitmap result = null;
            try {
                result = ThemeCatalog.loadPreview(entry);
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "Could not load catalog preview", e);
            }
            Bitmap image = result;
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed() || !dialog.isShowing()) {
                    if (image != null) image.recycle();
                    return;
                }
                if (image == null) {
                    status.setText(R.string.theme_catalog_preview_unavailable);
                } else {
                    status.setVisibility(View.GONE);
                    picture.setImageBitmap(image);
                    picture.setVisibility(View.VISIBLE);
                }
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
            });
        });
    }

    private static void downloadTheme(Activity activity, ThemeCatalog.Entry entry, Runnable onThemeChanged) {
        Context context = activity.getApplicationContext();
        Toast.makeText(activity, R.string.theme_catalog_downloading, Toast.LENGTH_SHORT).show();
        IMPORTS.execute(() -> {
            try {
                File theme = catalogTheme(context, entry);
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed() || theme.equals(selectedDirectory(activity))) {
                        return;
                    }
                    select(activity, theme);
                    onThemeChanged.run();
                });
            } catch (IOException | JSONException | RuntimeException e) {
                Log.w(TAG, "Could not install catalog theme", e);
                showFailure(activity, R.string.theme_catalog_download_failed);
            }
        });
    }

    private static void showFailure(Activity activity, int message) {
        activity.runOnUiThread(() -> {
            if (!activity.isFinishing() && !activity.isDestroyed()) {
                Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private static File catalogTheme(Context context, ThemeCatalog.Entry entry) throws IOException, JSONException {
        Path directory = library(context).toPath();
        Files.createDirectories(directory);
        byte[] key = entry.fingerprint().getBytes(StandardCharsets.US_ASCII);
        List<File> themes = installed(context);
        for (File theme : themes) {
            Path metadata = theme.toPath().resolve(CATALOG_ENTRY);
            if (Files.isRegularFile(metadata) && Files.size(metadata) == key.length
                    && Arrays.equals(Files.readAllBytes(metadata), key)) {
                return theme;
            }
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
            Files.write(staging.resolve(CATALOG_ENTRY), key);
            Path installed = directory.resolve(PREFIX + UUID.randomUUID());
            return Files.move(staging, installed, StandardCopyOption.ATOMIC_MOVE).toFile();
        } finally {
            deleteTree(staging.toFile());
        }
    }

    private static String displayName(File theme) {
        File title = new File(theme, TITLE);
        try {
            return new String(Files.readAllBytes(title.toPath()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return theme.getName();
        }
    }

    private static List<File> installed(Context context) {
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

    private static void select(Context context, File theme) {
        SharedPreferences.Editor edit = choices(context).edit();
        if (theme == null) edit.remove(SELECTED);
        else edit.putString(SELECTED, theme.getName());
        edit.apply();
    }

    private static void deleteTree(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        if (file.exists() && !file.delete()) Log.w(TAG, "Could not clean theme staging files");
    }
}
