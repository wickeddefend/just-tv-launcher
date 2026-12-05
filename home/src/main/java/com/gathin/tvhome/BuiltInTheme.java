package com.gathin.tvhome;

import android.content.Context;
import android.content.res.AssetManager;
import android.util.Log;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

final class BuiltInTheme {
    private static final String ASSET_PATH = "ambient-glass";

    private BuiltInTheme() {}

    static void installIfMissing(Context context) {
        File destination = Config.dir(context);
        if (destination == null) return;
        File config = new File(destination, "config.json");
        if (config.exists()) return;

        try {
            if (!destination.isDirectory() && !destination.mkdirs()) return;
            File wallpapers = new File(destination, "wallpapers");
            if (!wallpapers.isDirectory() && !wallpapers.mkdirs()) return;

            AssetManager assets = context.getAssets();
            String[] files = assets.list(ASSET_PATH + "/wallpapers");
            if (files == null) return;
            for (String file : files) {
                File output = new File(wallpapers, file);
                if (!output.exists()) copy(assets, ASSET_PATH + "/wallpapers/" + file, output);
            }
            copy(assets, ASSET_PATH + "/config.json", config);
        } catch (IOException e) {
            Log.w("BuiltInTheme", "Could not install Ambient Glass", e);
        }
    }

    private static void copy(AssetManager assets, String path, File output) throws IOException {
        File temporary = File.createTempFile("theme-", ".tmp", output.getParentFile());
        try (InputStream input = assets.open(path)) {
            Files.copy(input, temporary.toPath(), StandardCopyOption.REPLACE_EXISTING);
            if (!temporary.renameTo(output)) throw new IOException("Could not save " + output.getName());
        } finally {
            temporary.delete();
        }
    }
}
